package com.example.autodd.simulation;

import com.example.autodd.config.TaskConfig;
import com.example.autodd.dto.RoundSnapshot;
import com.example.autodd.result.CalculateResult;
import com.example.autodd.service.SimulationDataCollector;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.concurrent.*;

/**
 * 模拟调度器：基于线程的真实时间模拟调度器，是整个外呼模拟系统的核心调度引擎。
 * <p>
 * 职责：
 * <ol>
 *   <li>按前端传入的 batchId 从数据库加载客户数据；</li>
 *   <li>按轮次循环执行调度决策，每轮包含：淘汰窗口外旧记录、计算当前窗口指标、
 *       读取实时并发状态、执行 Step 1~9 并发控制算法、提交新外呼任务、睡眠等待；</li>
 *   <li>通过 {@link TimeAccelerator} 将模拟时间压缩为真实时间，实现可控速度的仿真；</li>
 *   <li>支持逐轮回调（{@link RoundCallback}），便于前端实时推送模拟进度；</li>
 *   <li>支持数据收集（{@link SimulationDataCollector}），将每轮状态和坐席时间线持久化。</li>
 * </ol>
 * <p>
 * 每轮决策流程：
 * 1. 按前端传入的 batchId 从数据库加载客户数据；
 * 2. 淘汰窗口外旧记录，计算当前窗口指标；
 * 3. 从 RealtimeState 读取当前真实并发（dialingCount）；
 * 4. 根据实时状态执行 Step 1~9 算法，得出目标并发 finalConcurrency；
 * 5. 计算 newCallNum = finalConcurrency - currentConcurrency，若为正则从 batchData 顺序取客户提交线程池；
 * 6. 按真实时间睡眠一个 controlPeriod，进入下一轮。
 */
@Slf4j
@Component
public class SimulationScheduler {

    /**
     * 逐轮回调接口，每轮模拟完成后触发。
     * 返回 false 表示请求中断后续轮次。
     */
    @FunctionalInterface
    public interface RoundCallback {
        /**
         * 每轮决策完成后的回调方法。
         *
         * @param roundIndex   当前轮次索引（从 0 开始）
         * @param concurrency  本轮计算得出的目标并发数
         * @param logs         本轮决策的详细日志文本
         * @param snapshot     本轮的系统状态快照（用于前端图表）
         * @return 返回 true 继续下一轮，返回 false 中断后续轮次
         */
        boolean onRound(int roundIndex, int concurrency, String logs, RoundSnapshot snapshot);
    }

    @Resource
    private CustomerDataLoader customerDataLoader;

    @Resource
    private TimeAccelerator timeAccelerator;

    /**
     * 核心调度方法，与原有 CalculateController.adjustConcurrency 接口保持一致。
     * <p>
     * 按 {@link TaskConfig} 中配置的轮数、控制周期、统计窗口等参数，
     * 逐轮执行并发调度模拟，并返回每轮的目标并发结果与决策日志。
     *
     * @param tc 任务配置，包含批次 ID、轮数、坐席数、控制周期、初始并发等参数
     * @return 每轮的目标并发结果与日志；若批次数据为空则返回空结果
     */
    public CalculateResult adjustConcurrency(TaskConfig tc) {
        return adjustConcurrency(tc, null, null, null);
    }

    /**
     * 支持逐轮回调的调度方法（旧版兼容）。
     *
     * @param tc       任务配置
     * @param callback 每轮计算完成后的回调；允许为 null
     * @return 每轮的目标并发结果与日志
     */
    public CalculateResult adjustConcurrency(TaskConfig tc, RoundCallback callback) {
        return adjustConcurrency(tc, callback, null, null);
    }

    /**
     * 完整版调度方法：支持逐轮回调、数据收集和坐席时间线记录。
     * <p>
     * 按 {@link TaskConfig} 中配置的参数逐轮执行并发调度模拟。
     * 每轮完成后调用 {@code callback}，若回调返回 false 则中断后续轮次。
     * 同时通过 {@code dataCollector} 将每轮快照和坐席时间线异步写入数据库。
     *
     * @param tc             任务配置
     * @param callback       每轮计算完成后的回调；允许为 null
     * @param dataCollector  数据收集器；允许为 null（不收集数据）
     * @param simulationId   模拟ID；允许为 null（不收集数据）
     * @return 每轮的目标并发结果与日志；若批次数据为空则返回空结果
     */
    public CalculateResult adjustConcurrency(TaskConfig tc, RoundCallback callback,
                                              SimulationDataCollector dataCollector, Long simulationId) {
        CalculateResult cr = new CalculateResult();
        // 1. 从数据库加载指定批次的客户数据，作为模拟外呼的数据源
        List<CustomerData> batchData = customerDataLoader.loadBatchData(tc.getBatchId());

        if (batchData == null || batchData.isEmpty()) {
            log.error("[adjustConcurrency] 批次数据为空，无法启动模拟，batchId={}", tc.getBatchId());
            return cr;
        }

        // batchIndex：已提交的客户数据指针，顺序消费
        int batchIndex = 0;

        // 初始化系统核心组件：坐席池、实时状态、窗口统计
        AgentPool agentPool = new AgentPool(tc.getAgents());
        RealtimeState realtimeState = new RealtimeState();
        WindowStats windowStats = new WindowStats();

        // 创建固定大小的线程池用于运行 CustomerSimulationTask；大小取最大并发上限的 2 倍（保证 I/O 等待时不阻塞新任务提交）
        ExecutorService executor = Executors.newFixedThreadPool(Math.max(tc.getMaxConcurrencyCap() * 2, 4));

        // 模拟开始的真实时间锚点（仅用于底层淘汰逻辑，与 record.beginTime 同基准）
        Date nowDate = new Date();
        // 将模拟的控制周期和统计窗口按加速倍率转换为真实毫秒数
        long controlPeriodMs = timeAccelerator.toRealMillis(tc.getControlPeriodSec() * 1000L);
        long statWindowMs = timeAccelerator.toRealMillis(tc.getStatWindowSec() * 1000L);
        // 日志格式化器：显示模拟时间（从 00:00:00 开始累加控制周期，便于阅读）
        SimpleDateFormat logSdf = new SimpleDateFormat("HH:mm:ss");
        log.info("[adjustConcurrency] 任务开始，批次={}, 总轮数={}, 初始并发={}, 加速倍率={}",
                tc.getBatchId(), tc.getRounds(), tc.getInitConcurrency(), timeAccelerator.getSpeedFactor());

        // 启动数据收集器
        if (dataCollector != null && simulationId != null) {
            dataCollector.start(simulationId);
        }

        Date lastSimulatedDate = nowDate;

        // 主循环：逐轮执行调度决策
        for (int i = 0; i < tc.getRounds(); ++i) {
            // 当前轮次对应的真实时间点 = 真实开始时间 + i * 真实控制周期（用于 evictBefore 淘汰逻辑）
            long realMillisToAdd = Math.round(controlPeriodMs * i);
            Date windowDate = new Date(nowDate.getTime() + realMillisToAdd);
            // 统计窗口的真实起始时间 = 当前真实时间点 - 真实统计窗口长度
            Date windowBegin = new Date(windowDate.getTime() - statWindowMs);
            // 日志显示的模拟时间：以当前真实时间为起点，每轮累加 controlPeriodSec（模拟秒数）
            Date simulatedDate = new Date(nowDate.getTime() + tc.getControlPeriodSec() * 1000L * i);
            lastSimulatedDate = simulatedDate;
            String formatted = logSdf.format(simulatedDate);
            int finalConcurrency = 0;
            StringBuilder logs = new StringBuilder();

            log.info("[adjustConcurrency] 第 {} 轮开始，窗口时间={}", i, formatted);

            // --- 1. 淘汰窗口统计中已过期的通话记录 ---
            // 移除 beginTime <= windowBegin 的旧记录，保证窗口统计只包含最近 statWindowSec 内的数据
            windowStats.evictBefore(windowBegin);

            // --- 2. 计算当前实时状态 ---
            // currentConcurrency：正在拨号中的客户总数（包含振铃、机器人、排队、通话全阶段）
            int currentConcurrency = realtimeState.getDialingCount().get();
            // busyAgents：当前正在人工通话中的客户数，即已占用的坐席数
            int busyAgents = realtimeState.getTalkingCount().get();
            // freeAgents：空闲坐席数 = 总坐席数 - 忙碌坐席数
            int freeAgents = tc.getAgents() - busyAgents;

            // 计算当前滑动窗口内的各项指标（接通率、转人工率、平均时长等）
            WindowMetrics metrics = windowStats.computeMetrics();

            // --- 3. 决策逻辑（与原有 CalculateController 完全对齐） ---
            if (i == 0) {
                // 第 0 轮：纯冷启动，直接使用配置的初始并发
                logs.append("========== 任务开始 ==========\n");
                logs.append(String.format("批次=%d\n", tc.getBatchId()));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append(String.format("任务初始，冷启动策略执行中，使用初始并发=%d\n", tc.getInitConcurrency()));
                finalConcurrency = tc.getInitConcurrency();
                log.info("[adjustConcurrency] 第 0 轮冷启动，使用初始并发={}, 批次={}", tc.getInitConcurrency(), tc.getBatchId());
            } else if (tc.getControlPeriodSec() * i < tc.getStatWindowSec()) {
                // 冷启动延续：累计时长仍小于统计窗口，继续使用 initConcurrency
                // 此时窗口内数据不足以支撑可靠的比例估计，故不启用自动调度算法
                logs.append(String.format("========== 第 %d 轮决策开始 ==========\n", i));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append("冷启动策略中：\n");
                logs.append(String.format("任务配置并发=%d, 坐席总数=%d, 预留坐席数=%d \n", tc.getBeforeConcurrency(), tc.getAgents(), tc.getReserveAgents()));
                logs.append(String.format("实时状态：当前并发=%d, 振铃中=%d, 机器人中=%d, 排队中=%d, 人工通话中=%d, 空闲坐席=%d\n",
                        currentConcurrency, realtimeState.getRingingCount().get(), realtimeState.getRobotCount().get(),
                        realtimeState.getQueuingCount().get(), realtimeState.getTalkingCount().get(), freeAgents));
                logs.append(String.format("窗口统计：已结束=%d, 接通数=%d, 转人工触发=%d, 转人工成功=%d\n",
                        metrics.getEndedTotal(), metrics.getConnectNum(), metrics.getTransferNum(), metrics.getTransferSuccessNum()));
                logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs, 成功率=%.1f%%\n",
                        metrics.getAvgRingTime(), metrics.getAvgRobotTime(), metrics.getTransferSuccessRate() * 100));
                finalConcurrency = tc.getInitConcurrency();
                logs.append(String.format("使用冷启动策略配置的并发继续外呼=%d\n", finalConcurrency));
            } else {
                // 正常调度轮：执行 Step 1~9 自动调度算法
                logs.append(String.format("========== 第 %d 轮决策开始 ==========\n", i));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append("自动调度策略执行中：\n");
                logs.append(String.format("任务配置并发=%d, 坐席总数=%d, 预留坐席数=%d \n", tc.getBeforeConcurrency(), tc.getAgents(), tc.getReserveAgents()));
                logs.append(String.format("实时状态：当前并发=%d, 振铃中=%d, 机器人中=%d, 排队中=%d, 人工通话中=%d, 空闲坐席=%d\n",
                        currentConcurrency, realtimeState.getRingingCount().get(), realtimeState.getRobotCount().get(),
                        realtimeState.getQueuingCount().get(), realtimeState.getTalkingCount().get(), freeAgents));
                logs.append(String.format("窗口统计：已结束=%d, 接通数=%d, 转人工触发=%d, 转人工成功=%d\n",
                        metrics.getEndedTotal(), metrics.getConnectNum(), metrics.getTransferNum(), metrics.getTransferSuccessNum()));
                logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs, 成功率=%.1f%%\n",
                        metrics.getAvgRingTime(), metrics.getAvgRobotTime(), metrics.getTransferSuccessRate() * 100));

                // Step 1: 基础比例 —— 从历史数据估算接通率和转人工率
                int endedTotal = metrics.getEndedTotal();
                // 接通率 = 接通数 / 已结束总数（防止除零）
                double avgConnectRate = endedTotal == 0 ? 0 : (double) metrics.getConnectNum() / endedTotal;
                // 转人工率 = 转人工触发数 / 接通数（防止除零）
                double avgTransferRate = metrics.getConnectNum() == 0 ? 0 : (double) metrics.getTransferNum() / metrics.getConnectNum();
                // 保留两位小数，避免浮点精度影响后续判断
                avgConnectRate = Math.round(avgConnectRate * 100.0) / 100.0;
                avgTransferRate = Math.round(avgTransferRate * 100.0) / 100.0;

                // 需求比例 D = 接通率 × 转人工率
                // 含义：每通外呼最终需要占用一个人工坐席的概率
                double demandRate = avgConnectRate * avgTransferRate;
                boolean demandRateForced = false;
                // 若需求比例过低，强制保底为 0.01，防止后续除法产生过大并发
                if (demandRate < 0.01) {
                    logs.append(String.format(">>> demandRate过低(=%.4f)，强制设为0.01（跳过延迟补偿）\n", demandRate));
                    demandRate = 0.01;
                    demandRateForced = true;
                }
                logs.append(String.format("Step1 基础比例: 接通率=%.2f%%, 转人工率=%.2f%%, 需求比例D=%.4f\n",
                        avgConnectRate * 100, avgTransferRate * 100, demandRate));

                // Step 2 & 3: 延迟补偿（简化版）
                // 原始设计中 delayFactor 和 M 会过度压缩并发，导致坐席大量空闲。
                // 核心诉求是"尽可能外呼、坐席不留空"，因此去掉对并发的折减惩罚，
                // 仅保留需求比例的保底值，让系统积极放量。
                double delayDiscount = 1.0;
                double demandRateAdjusted = demandRate;
                logs.append(String.format("Step2 延迟补偿: 模拟场景简化处理 (M=1.00, D'=%.4f)\n", demandRateAdjusted));

                // Step 4: 可用坐席能力 —— 扣除冗余坐席后的总坐席能力
                // 关键改动：不再使用"当前空闲坐席"，因为空闲坐席是并发低的结果而非原因。
                // 用总坐席数计算可避免恶性循环：并发低 -> 空闲多 -> S大 -> 但被M压死 -> 并发仍低。
                // 核心诉求：坐席不留空，允许排队缓冲，因此基于总容量计算。
                double effectiveAgents = Math.max(tc.getAgents() - tc.getReserveAgents(), 1);
                logs.append(String.format("Step3 可用坐席能力 S = 总坐席%d - 冗余%d = %.1f\n",
                        tc.getAgents(), tc.getReserveAgents(), effectiveAgents));

                // Step 5: 目标并发（理论值）
                // 理论目标并发 = 有效坐席能力 / 调整后需求比例
                // 含义：基于总坐席容量，每通外呼产生转人工需求的概率为 D'，
                //       为了充分利用坐席，需要维持多少路外呼。
                // 由于去掉了过度保守的 M 折减，并发会更积极，坐席利用率更高。
                double targetConcurrency = effectiveAgents / demandRateAdjusted;
                logs.append(String.format("Step4 理论目标并发 = S / D' = %.1f / %.4f = %.2f\n",
                        effectiveAgents, demandRateAdjusted, targetConcurrency));
                // 应用外呼比例 α：人工调节旋钮，>1 加速，<1 减速，默认 1.0
                targetConcurrency = targetConcurrency * tc.getAlpha();
                logs.append(String.format("  应用外呼比例(α=%.2f)后 = %.2f\n", tc.getAlpha(), targetConcurrency));

                // 限制在 [minConcurrency, maxConcurrencyCap] 范围内
                targetConcurrency = Math.max(tc.getMinConcurrency(), Math.min(targetConcurrency, tc.getMaxConcurrencyCap()));
                logs.append(String.format("Step5 理论目标范围限制[%d, %d]后 = %.2f\n",
                        tc.getMinConcurrency(), tc.getMaxConcurrencyCap(), targetConcurrency));

                // Step 6: 平滑调整 —— 防止并发剧烈波动对系统和客户体验造成冲击
                // 上升步长 = max(前一轮并发 × 10%, 1)，下降步长 = max(前一轮并发 × 20%, 1)
                // 下降允许更快，上升限制更保守，体现稳健策略
                double upStep = Math.max(tc.getBeforeConcurrency() * 0.1, 1.0);
                double downStep = Math.max(tc.getBeforeConcurrency() * 0.2, 1.0);
                double newConcurrency;
                if (targetConcurrency > tc.getBeforeConcurrency()) {
                    // 目标高于当前：最多上升 upStep
                    newConcurrency = tc.getBeforeConcurrency() + Math.min(targetConcurrency - tc.getBeforeConcurrency(), upStep);
                    logs.append(String.format("Step6 平滑上升: 上限+10%%(=%.2f), 实际升至 %.2f\n", upStep, newConcurrency));
                } else {
                    // 目标低于当前：最多下降 downStep
                    newConcurrency = tc.getBeforeConcurrency() - Math.min(tc.getBeforeConcurrency() - targetConcurrency, downStep);
                    logs.append(String.format("Step6 平滑下降: 下限-20%%(=%.2f), 实际降至 %.2f\n", downStep, newConcurrency));
                }

                // Step 7: 保护机制 —— 在异常状态下进一步降低并发，保护坐席和客户体验
                logs.append("Step7 保护检查:\n");
                // 1) 排队保护：若当前有客户正在排队等待坐席，说明坐席不足，强制降速 30%
                if (realtimeState.getQueuingCount().get() > 0) {
                    double before = newConcurrency;
                    newConcurrency *= 0.7;
                    logs.append(String.format("  [排队>0] 强制降速: %.2f -> %.2f (×0.7)\n", before, newConcurrency));
                } else {
                    logs.append("  [排队=0] 无需降速\n");
                }
                // 2) 空闲坐席保护：若空闲坐席已低于冗余阈值，进一步限制并发不超过前一轮的 80%
                if (freeAgents <= tc.getReserveAgents()) {
                    double limit = tc.getBeforeConcurrency() * 0.8;
                    if (newConcurrency > limit) {
                        logs.append(String.format("  [空闲坐席(%d)≤冗余(%d)] 进一步限制并发: %.2f -> %.2f\n",
                                freeAgents, tc.getReserveAgents(), newConcurrency, limit));
                        newConcurrency = limit;
                    } else {
                        logs.append(String.format("  [空闲坐席≤冗余] 无额外限制(%.2f ≤ %.2f)\n", newConcurrency, limit));
                    }
                } else {
                    logs.append("  [空闲坐席充足] 无需额外限制\n");
                }

                // 3) 转人工成功率保护：若成功率低于 60%，说明当前外呼质量不佳，降速 20%
                double successRate = metrics.getTransferSuccessRate();
                if (successRate < 0.6) {
                    double before = newConcurrency;
                    newConcurrency *= 0.8;
                    logs.append(String.format("  [成功率过低(%.1f%%)] 强制降速: %.2f -> %.2f (×0.8)\n",
                            successRate * 100, before, newConcurrency));
                } else {
                    logs.append(String.format("  [成功率正常(%.1f%%)] 无需降速\n", successRate * 100));
                }

                // Step 8 & 9: 兜底与输出 —— 确保并发至少为 1，并四舍五入为整数
                if (newConcurrency < 1) {
                    logs.append("  并发<1，兜底为1\n");
                    newConcurrency = 1;
                }
                // 再次限制最小并发边界
                newConcurrency = Math.max(tc.getMinConcurrency(), newConcurrency);
                finalConcurrency = (int) Math.round(newConcurrency);
                logs.append(String.format("========== 第 %d 决策结果: 目标总并发 = %d ==========\n", i, finalConcurrency));
            }

            // --- 4. 根据目标并发与当前并发差额，提交新客户线程 ---
            // newCallNum > 0 表示需要补充外呼；newCallNum <= 0 表示当前并发已足够或过多
            int newCallNum = finalConcurrency - currentConcurrency;
            int submittedThisRound = 0;
            if (newCallNum > 0) {
                // 顺序从 batchData 中取出客户，构造 CustomerSimulationTask 提交到线程池
                for (int j = 0; j < newCallNum && batchIndex < batchData.size(); j++) {
                    executor.submit(new CustomerSimulationTask(
                            batchData.get(batchIndex), agentPool, realtimeState, windowStats, timeAccelerator,
                            batchIndex, simulatedDate, nowDate, dataCollector));
                    batchIndex++;
                    submittedThisRound++;
                }
            }
            if (submittedThisRound > 0) {
                logs.append(String.format("本轮实际提交新客户=%d (目标新增=%d, 剩余客户=%d)\n",
                        submittedThisRound, newCallNum, batchData.size() - batchIndex + submittedThisRound));
            } else if (newCallNum > 0 && batchIndex >= batchData.size()) {
                logs.append("目标新增外呼但客户数据已耗尽，本轮无新提交\n");
            } else {
                logs.append(String.format("无需新增外呼 (当前并发=%d >= 目标并发=%d)\n", currentConcurrency, finalConcurrency));
            }

            // 数据耗尽后的持续提示
            if (batchIndex >= batchData.size()) {
                if (currentConcurrency > 0) {
                    logs.append(String.format(">>> 客户数据已耗尽，当前仍有 %d 个通话进行中（振铃%d/机器人%d/排队%d/通话%d）\n",
                            currentConcurrency,
                            realtimeState.getRingingCount().get(),
                            realtimeState.getRobotCount().get(),
                            realtimeState.getQueuingCount().get(),
                            realtimeState.getTalkingCount().get()));
                } else {
                    logs.append(">>> 客户数据已耗尽，所有通话已结束\n");
                    // 数据耗尽且无进行中的通话，提前终止后续空轮次
                    logs.append(">>> 模拟提前终止\n");
                    cr.rounds++;
                    cr.getResult().add(finalConcurrency);
                    cr.getLogs().add(logs.toString());

                    // 收集最后一轮快照并回调
                    RoundSnapshot snapshot = buildSnapshot(i, simulatedDate, finalConcurrency, currentConcurrency,
                            realtimeState, metrics, freeAgents, busyAgents, logs.toString());
                    if (dataCollector != null) {
                        dataCollector.collectRound(snapshot);
                    }
                    if (callback != null) {
                        callback.onRound(i, finalConcurrency, logs.toString(), snapshot);
                    }
                    break;
                }
            }

            // --- 5. 更新 beforeConcurrency 并记录日志 ---
            // 冷启动阶段不更新 beforeConcurrency，保持使用初始并发作为平滑基准
            if (i == 0 || tc.getControlPeriodSec() * i < tc.getStatWindowSec()) {
                log.info("[adjustConcurrency] 第 {} 轮冷启动延续，并发={}, 批次={}", i, finalConcurrency, tc.getBatchId());
            } else {
                // 正常调度轮：将本轮结果作为下一轮平滑调整的基准
                tc.setBeforeConcurrency(finalConcurrency);
                log.info("[adjustConcurrency] 第 {} 轮自动调度完成，最终并发={}, 新提交={}, 批次={}",
                        i, finalConcurrency, submittedThisRound, tc.getBatchId());
            }

            // 累计结果
            cr.rounds++;
            cr.getResult().add(finalConcurrency);
            cr.getLogs().add(logs.toString());

            // 构建轮次快照
            RoundSnapshot snapshot = buildSnapshot(i, simulatedDate, finalConcurrency, currentConcurrency,
                    realtimeState, metrics, freeAgents, busyAgents, logs.toString());

            // 异步收集轮次数据
            if (dataCollector != null) {
                dataCollector.collectRound(snapshot);
            }

            // 触发逐轮回调（实时推送）
            if (callback != null && !callback.onRound(i, finalConcurrency, logs.toString(), snapshot)) {
                log.warn("[adjustConcurrency] 回调请求中断，在第 {} 轮停止", i);
                break;
            }

            // --- 6. 按加速后的真实时间睡眠一个控制周期 ---
            // 模拟真实系统中的定时触发机制，控制轮次间隔
            try {
                Thread.sleep(controlPeriodMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("[adjustConcurrency] 睡眠被中断");
                break;
            }

            // 将本轮日志逐行输出到系统日志，便于后端排查
            String logContent = logs.toString();
            for (String line : logContent.split("\n")) {
                if (!line.trim().isEmpty()) {
                    log.info("[RoundLog] {}", line);
                }
            }
        }

        // --- 7. 关闭线程池，等待未完成任务 ---
        executor.shutdown();
        try {
            // 等待足够长时间让所有通话自然结束。
            // 最长通话时间 ≈ 振铃(50s) + 机器人(100s) + 排队(15s) + 通话(120s) = 285s
            // 加速 100 倍后 ≈ 2.85s，留 10 倍余量约 30s。
            // 尽量避免使用 shutdownNow() 中断正在运行的线程，防止状态泄漏。
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                // 极少情况：有线程异常卡住，才强制中断
                log.warn("[adjustConcurrency] 等待 30s 后仍有线程未结束，强制中断");
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }

        // 停止数据收集器，强制 flush 剩余数据
        if (dataCollector != null) {
            dataCollector.stop(lastSimulatedDate.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime());
        }

        log.info("[adjustConcurrency] 任务结束，总轮数={}, 并发结果={}", cr.rounds, cr.getResult());
        return cr;
    }

    /**
     * 构建轮次快照。
     */
    private RoundSnapshot buildSnapshot(int roundIdx, Date simulatedTime, int targetConcurrency, int currentConcurrency,
                                        RealtimeState realtimeState, WindowMetrics metrics,
                                        int freeAgents, int busyAgents, String decisionLog) {
        RoundSnapshot snapshot = new RoundSnapshot();
        snapshot.setRoundIdx(roundIdx);
        snapshot.setSimulatedTime(toLocalDateTime(simulatedTime));
        snapshot.setTargetConcurrency(targetConcurrency);
        snapshot.setCurrentConcurrency(currentConcurrency);
        snapshot.setDialing(realtimeState.getDialingCount().get());
        snapshot.setRinging(realtimeState.getRingingCount().get());
        snapshot.setRobot(realtimeState.getRobotCount().get());
        snapshot.setQueuing(realtimeState.getQueuingCount().get());
        snapshot.setTalking(realtimeState.getTalkingCount().get());
        snapshot.setFreeAgents(freeAgents);
        snapshot.setBusyAgents(busyAgents);
        snapshot.setWindowEnded(metrics.getEndedTotal());
        snapshot.setWindowConnect(metrics.getConnectNum());
        snapshot.setWindowTransfer(metrics.getTransferNum());
        snapshot.setWindowSuccess(metrics.getTransferSuccessNum());
        snapshot.setAvgRingTime(metrics.getAvgRingTime());
        snapshot.setAvgRobotTime(metrics.getAvgRobotTime());
        snapshot.setDecisionLog(decisionLog);
        return snapshot;
    }

    private LocalDateTime toLocalDateTime(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
    }
}
