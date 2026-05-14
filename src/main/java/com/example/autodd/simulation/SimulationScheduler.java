package com.example.autodd.simulation;

import com.example.autodd.config.CustomerConfig;
import com.example.autodd.config.TaskConfig;
import com.example.autodd.result.CalculateResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.concurrent.*;
/**
 * 模拟调度器：替代原有的 CalculateController，采用纯内存线程模拟。
 * <p>
 * 每轮决策流程：
 * 1. 按前端传入的 batchId 从数据库加载客户数据；
 * 2. 淘汰窗口外旧记录，计算当前窗口指标；
 * 3. 根据实时状态（currentConcurrency、busyAgents）执行 Step 1~9 算法；
 * 4. 按 beginTime 重放加载的客户数据到线程池；
 * 5. 按加速后的真实时间睡眠一个 controlPeriod，进入下一轮。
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
        boolean onRound(int roundIndex, int concurrency, String logs);
    }

    @Resource
    private CustomerDataLoader customerDataLoader;

    @Resource
    private TimeAccelerator timeAccelerator;

    /** 每轮提交的客户批次（用于精确计算窗口内 totalInWindow） */
    private static class RoundSubmission {
        Date beginTime;
        int count;

        RoundSubmission(Date beginTime, int count) {
            this.beginTime = beginTime;
            this.count = count;
        }
    }

    /**
     * 核心调度方法，与原有 CalculateController.adjustConcurrency 接口保持一致。
     *
     * @param tc 任务配置
     * @return 每轮的目标并发结果与日志
     */
    public CalculateResult adjustConcurrency(TaskConfig tc) {
        return adjustConcurrency(tc, null);
    }

    /**
     * 支持逐轮回调的调度方法。
     *
     * @param tc       任务配置
     * @param callback 每轮计算完成后的回调；返回 false 可中断后续轮次
     * @return 每轮的目标并发结果与日志
     */
    public CalculateResult adjustConcurrency(TaskConfig tc, RoundCallback callback) {
        CalculateResult cr = new CalculateResult();
        List<CustomerData> batchData = customerDataLoader.loadBatchData(tc.getBatchId());

        if (batchData == null || batchData.isEmpty()) {
            log.error("[adjustConcurrency] 批次数据为空，无法启动模拟，batchId={}", tc.getBatchId());
            return cr;
        }

        Date nowDate = batchData.get(0).getBeginTime();
        int batchIndex = 0;

        AgentPool agentPool = new AgentPool(tc.getAgents());
        RealtimeState realtimeState = new RealtimeState();
        WindowStats windowStats = new WindowStats();

        ExecutorService executor = Executors.newFixedThreadPool(Math.max(tc.getMaxConcurrencyCap() * 2, 4));

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        log.info("[adjustConcurrency] 任务开始，批次={}, 总轮数={}, 初始并发={}", tc.getBatchId(), tc.getRounds(), tc.getInitConcurrency());

        ConcurrentLinkedDeque<RoundSubmission> submissionDeque = new ConcurrentLinkedDeque<>();
        int totalInWindow = 0;

        for (int i = 0; i < tc.getRounds(); ++i) {
            long millisToAdd = Math.round(tc.getControlPeriodSec() * i * 1000.0);
            Date windowDate = new Date(nowDate.getTime() + millisToAdd);
            Date windowBegin = new Date(windowDate.getTime() - TimeUnit.SECONDS.toMillis(tc.getStatWindowSec()));
            String formatted = sdf.format(windowDate);
            int finalConcurrency = 0;
            StringBuilder logs = new StringBuilder();

            log.info("[adjustConcurrency] 第 {} 轮开始，窗口时间={}", i, formatted);

            // --- 1. 淘汰超出滑动窗口的旧提交记录 ---
            while (!submissionDeque.isEmpty()) {
                RoundSubmission rs = submissionDeque.peekFirst();
                if (rs != null && rs.beginTime.getTime() <= windowBegin.getTime()) {
                    totalInWindow -= rs.count;
                    submissionDeque.pollFirst();
                } else {
                    break;
                }
            }

            // --- 2. 淘汰窗口统计中已过期的通话记录 ---
            windowStats.evictBefore(windowBegin);

            // --- 3. 计算当前实时状态 ---
            int endedInWindow = windowStats.endedTotal();
            int currentConcurrency = totalInWindow - endedInWindow; // 窗口内尚未结束的通话数
            int busyAgents = realtimeState.getTalkingCount().get();
            int freeAgents = tc.getAgents() - busyAgents;

            WindowMetrics metrics = windowStats.computeMetrics();

            // --- 4. 决策逻辑（与原有 CalculateController 完全对齐） ---
            if (i == 0) {
                // 第 0 轮：纯冷启动
                logs.append("========== 任务开始 ==========\n");
                logs.append(String.format("批次=%d\n", tc.getBatchId()));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append(String.format("任务初始，冷启动策略执行中，使用初始并发=%d\n", tc.getInitConcurrency()));
                finalConcurrency = tc.getInitConcurrency();
                log.info("[adjustConcurrency] 第 0 轮冷启动，使用初始并发={}, 批次={}", tc.getInitConcurrency(), tc.getBatchId());
            } else if (tc.getControlPeriodSec() * i < tc.getStatWindowSec()) {
                // 冷启动延续：累计时长仍小于统计窗口，继续使用 initConcurrency
                logs.append(String.format("========== 第 %d 轮决策开始 ==========\n", i));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append("冷启动策略中：\n");
                logs.append(String.format("任务配置并发=%d, 坐席总数=%d, 预留坐席数=%d \n", tc.getBeforeConcurrency(), tc.getAgents(), tc.getReserveAgents()));
                logs.append(String.format("窗口统计：窗口内外呼总数=%d\n", totalInWindow));
                if (freeAgents < 0) {
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            currentConcurrency, tc.getAgents(), busyAgents - tc.getAgents(), 0));
                } else {
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            currentConcurrency, busyAgents, 0, freeAgents));
                }
                logs.append(String.format("拨打量=%d, 接通数=%d, 转人工触发=%d\n",
                        totalInWindow, metrics.getConnectNum(), metrics.getTransferNum()));
                logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs\n", metrics.getAvgRingTime(), metrics.getAvgRobotTime()));
                finalConcurrency = tc.getInitConcurrency();
                logs.append(String.format("使用冷启动策略配置的并发继续外呼=%d\n", finalConcurrency));
            } else {
                // 正常调度轮：Step 1~9
                logs.append(String.format("========== 第 %d 轮决策开始 ==========\n", i));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append("自动调度策略执行中：\n");
                logs.append(String.format("任务配置并发=%d, 坐席总数=%d, 预留坐席数=%d \n", tc.getBeforeConcurrency(), tc.getAgents(), tc.getReserveAgents()));
                logs.append(String.format("窗口统计：窗口内外呼总数=%d\n", totalInWindow));
                if (freeAgents < 0) {
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            currentConcurrency, tc.getAgents(), busyAgents - tc.getAgents(), 0));
                } else {
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            currentConcurrency, busyAgents, 0, freeAgents));
                }
                logs.append(String.format("拨打量=%d, 接通数=%d, 转人工触发=%d\n",
                        totalInWindow, metrics.getConnectNum(), metrics.getTransferNum()));
                logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs\n", metrics.getAvgRingTime(), metrics.getAvgRobotTime()));

                // Step 1: 基础比例
                double avgConnectRate = totalInWindow == 0 ? 0 : (double) metrics.getConnectNum() / totalInWindow;
                double avgTransferRate = metrics.getConnectNum() == 0 ? 0 : (double) metrics.getTransferNum() / metrics.getConnectNum();
                avgConnectRate = Math.round(avgConnectRate * 100.0) / 100.0;
                avgTransferRate = Math.round(avgTransferRate * 100.0) / 100.0;

                double demandRate = avgConnectRate * avgTransferRate;
                if (demandRate < 0.01) {
                    logs.append(String.format(">>> demandRate过低(=%.4f)，强制设为0.01\n", demandRate));
                    demandRate = 0.01;
                }
                logs.append(String.format("Step1 基础比例: 接通率=%.2f%%, 转人工率=%.2f%%, 需求比例D=%.4f\n",
                        avgConnectRate * 100, avgTransferRate * 100, demandRate));

                // Step 2 & 3: 延迟补偿
                double rawDelay = (metrics.getAvgRingTime() + metrics.getAvgRobotTime()) / tc.getControlPeriodSec();
                double delayFactor = rawDelay / (1 + rawDelay);
                double delayDiscount = 1 - delayFactor;
                double demandRateAdjusted = demandRate * (1 + tc.getK() * rawDelay);
                logs.append(String.format("Step2 延迟补偿参数:\n  原始延迟=%.1fs, 控制周期=%ds, 原始延迟因子=%.2f\n",
                        metrics.getAvgRingTime() + metrics.getAvgRobotTime(), tc.getControlPeriodSec(), rawDelay));
                logs.append(String.format("  延迟压缩(delayFactor)=%.4f, 折减系数M=%.4f\n", delayFactor, delayDiscount));
                logs.append(String.format("  需求放大系数=1+%.1f*%.2f=%.4f, 调整后需求D'=%.4f\n",
                        tc.getK(), rawDelay, 1 + tc.getK() * rawDelay, demandRateAdjusted));

                // Step 4: 可用坐席能力
                double effectiveAgents = Math.max(freeAgents, 0);
                logs.append(String.format("Step3 可用坐席能力 S = max(空闲, 0) = %d\n", (int) effectiveAgents));

                // Step 5: 目标并发（理论值）
                double targetConcurrency = effectiveAgents / demandRateAdjusted;
                logs.append(String.format("Step4 理论目标并发 = S / D' = %.1f / %.4f = %.2f\n",
                        effectiveAgents, demandRateAdjusted, targetConcurrency));
                targetConcurrency = targetConcurrency * delayDiscount;
                logs.append(String.format("  应用延迟折减(×%.4f)后 = %.2f\n", delayDiscount, targetConcurrency));
                targetConcurrency = targetConcurrency * tc.getAlpha();
                logs.append(String.format("  应用外呼比例(α=%.2f)后 = %.2f\n", tc.getAlpha(), targetConcurrency));

                targetConcurrency = Math.max(tc.getMinConcurrency(), Math.min(targetConcurrency, tc.getMaxConcurrencyCap()));
                logs.append(String.format("Step5 理论目标范围限制[%d, %d]后 = %.2f\n",
                        tc.getMinConcurrency(), tc.getMaxConcurrencyCap(), targetConcurrency));

                // Step 6: 平滑调整
                double upStep = Math.max(tc.getBeforeConcurrency() * 0.1, 1.0);
                double downStep = Math.max(tc.getBeforeConcurrency() * 0.2, 1.0);
                double newConcurrency;
                if (targetConcurrency > tc.getBeforeConcurrency()) {
                    newConcurrency = tc.getBeforeConcurrency() + Math.min(targetConcurrency - tc.getBeforeConcurrency(), upStep);
                    logs.append(String.format("Step6 平滑上升: 上限+10%%(=%.2f), 实际升至 %.2f\n", upStep, newConcurrency));
                } else {
                    newConcurrency = tc.getBeforeConcurrency() - Math.min(tc.getBeforeConcurrency() - targetConcurrency, downStep);
                    logs.append(String.format("Step6 平滑下降: 下限-20%%(=%.2f), 实际降至 %.2f\n", downStep, newConcurrency));
                }

                // Step 7: 保护机制
                logs.append("Step7 保护检查:\n");
                if (freeAgents < 0) {
                    double before = newConcurrency;
                    newConcurrency *= 0.7;
                    logs.append(String.format("  [排队>0] 强制降速: %.2f -> %.2f (×0.7)\n", before, newConcurrency));
                } else {
                    logs.append("  [排队=0] 无需降速\n");
                }
                if (freeAgents <= tc.getReserveAgents() && freeAgents >= 0) {
                    double limit = tc.getBeforeConcurrency() * 0.8;
                    if (newConcurrency > limit) {
                        logs.append(String.format("  [0<=空闲坐席(%d)≤冗余(%d)] 进一步限制并发: %.2f -> %.2f\n",
                                freeAgents, tc.getReserveAgents(), newConcurrency, limit));
                        newConcurrency = limit;
                    } else {
                        logs.append(String.format("  [空闲坐席≤冗余] 无额外限制(%.2f ≤ %.2f)\n", newConcurrency, limit));
                    }
                } else {
                    logs.append("  [空闲坐席充足] 无需额外限制\n");
                }

                // Step 8 & 9: 兜底与输出
                if (newConcurrency < 1) {
                    logs.append("  并发<1，兜底为1\n");
                    newConcurrency = 1;
                }
                newConcurrency = Math.max(tc.getMinConcurrency(), newConcurrency);
                finalConcurrency = (int) Math.round(newConcurrency);
                logs.append(String.format("========== 第 %d 决策结果: 目标总并发 = %d ==========\n", i, finalConcurrency));
            }

            // --- 5. 按 beginTime 重放加载的客户数据 ---
            int submittedThisRound = 0;
            while (batchIndex < batchData.size()) {
                CustomerData cd = batchData.get(batchIndex);
                if (cd.getBeginTime().getTime() <= windowDate.getTime()) {
                    executor.submit(new CustomerSimulationTask(cd, agentPool, realtimeState, windowStats, timeAccelerator));
                    batchIndex++;
                    submittedThisRound++;
                } else {
                    break;
                }
            }
            if (submittedThisRound > 0) {
                logs.append(String.format("本轮重放批次外呼数量=%d\n", submittedThisRound));
                submissionDeque.addLast(new RoundSubmission(windowDate, submittedThisRound));
                totalInWindow += submittedThisRound;
            }

            int newCallNum = finalConcurrency - currentConcurrency;
            if (i > 0) {
                logs.append(String.format("理论新发起外呼数量=%d\n", newCallNum));
            }

            // --- 6. 更新 beforeConcurrency 并记录日志 ---
            if (i == 0 || tc.getControlPeriodSec() * i < tc.getStatWindowSec()) {
                log.info("[adjustConcurrency] 第 {} 轮冷启动延续，并发={}, 批次={}", i, finalConcurrency, tc.getBatchId());
            } else {
                tc.setBeforeConcurrency(finalConcurrency);
                log.info("[adjustConcurrency] 第 {} 轮自动调度完成，最终并发={}, 新外呼={}, 批次={}",
                        i, finalConcurrency, Math.max(newCallNum, 0), tc.getBatchId());
            }

            cr.rounds++;
            cr.getResult().add(finalConcurrency);
            cr.getLogs().add(logs.toString());

            // 触发逐轮回调（实时推送）
            if (callback != null && !callback.onRound(i, finalConcurrency, logs.toString())) {
                log.warn("[adjustConcurrency] 回调请求中断，在第 {} 轮停止", i);
                break;
            }

            // --- 7. 按加速后的真实时间睡眠一个控制周期 ---
            try {
                long sleepMillis = timeAccelerator.toRealMillis(tc.getControlPeriodSec() * 1000L);
                Thread.sleep(Math.max(sleepMillis, 1));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("[adjustConcurrency] 睡眠被中断");
                break;
            }

            String logContent = logs.toString();
            for (String line : logContent.split("\n")) {
                if (!line.trim().isEmpty()) {
                    log.info("[RoundLog] {}", line);
                }
            }
        }

        // --- 8. 关闭线程池，等待未完成任务 ---
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }

        log.info("[adjustConcurrency] 任务结束，总轮数={}, 并发结果={}", cr.rounds, cr.getResult());
        return cr;
    }
}
