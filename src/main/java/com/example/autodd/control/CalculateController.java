package com.example.autodd.control;

import com.example.autodd.config.CustomerConfig;
import com.example.autodd.config.TaskConfig;
import com.example.autodd.result.CalculateResult;
import com.example.autodd.result.NodeState;
import com.example.autodd.util.CalculateWindows;
import com.example.autodd.util.CreateNewCustomer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 外呼并发智能调度演示程序
 *
 * 核心逻辑：
 * 1. 根据实时和窗口统计，计算延迟补偿后的转人工需求比例
 * 2. 用可用坐席能力除以需求，得到理论并发
 * 3. 应用延迟折减、平滑限幅、保护机制，得到最终目标总并发
 */
@Slf4j
@Component
public class CalculateController {

    @Resource
    private CreateNewCustomer createNewCustomer;

    @Resource
    private CalculateWindows calculateWindows;

    /**
     * 核心决策方法：根据实时数据和窗口统计，计算下一周期的目标总并发
     */
    public CalculateResult adjustConcurrency(TaskConfig tc, CustomerConfig cc) {
        CalculateResult cr = new CalculateResult();
        Date nowDate;
        if(cc.newBatchId){//是新数据，产生当前时间
            nowDate = new Date();//启动初始时间
        }else{
            //使用旧数据，数据库找到最早的时间
            nowDate = calculateWindows.getBatchDate(cc.batchId);
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        log.info("[adjustConcurrency] 任务开始，批次={}, 总轮数={}, 初始并发={}", cc.batchId, tc.rounds, tc.initConcurrency);

        for (int i = 0; i < tc.rounds; ++i) {
            long millisToAdd = Math.round(tc.controlPeriodSec * i * 1000.0);
            Date windowDate = new Date(nowDate.getTime() + millisToAdd);//当前窗口时间
            String formatted = sdf.format(windowDate);
            int finalConcurrency = 0;//计算的最终并发

            StringBuilder logs = new StringBuilder();
            log.info("[adjustConcurrency] 第 {} 轮开始，窗口时间={}", i, formatted);
            if(i==0){
                //第一轮启动，使用冷启动策略下，初始并发数外呼
                logs.append("========== 任务开始 ==========\n");
                logs.append(String.format("批次=%d\n", cc.batchId));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append(String.format("任务初始，冷启动策略执行中，使用初始并发=%d\n", tc.initConcurrency));
                finalConcurrency=tc.initConcurrency;
                if(cc.newBatchId){//新数据集
                    createNewCustomer.createCu(cc, tc.initConcurrency, windowDate);
                }
                log.info("[adjustConcurrency] 第 0 轮冷启动，使用初始并发={}, 批次={}", tc.initConcurrency, cc.batchId);
            }else if(tc.controlPeriodSec * i < tc.statWindowSec){
                //当前轮次属于冷启动策略下，任务执行时间小于统计窗口，继续使用初始并发外呼
                logs.append(String.format("========== 第 %d 轮决策开始 ==========\n", i));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append("冷启动策略中：\n");
                NodeState ns = calculateWindows.getNodeState(windowDate, tc.statWindowSec, cc.batchId);
                logs.append(String.format("任务配置并发=%d, 坐席总数=%d, 预留坐席数=%d \n", tc.beforeConcurrency,tc.agents,tc.reserveAgents));
                logs.append(String.format("窗口统计：窗口内外呼总数=%d\n", ns.total));
                int freeAgents = tc.agents-ns.busyAgents;//空闲坐席数
                if(freeAgents<0){//有客户转人工排队
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            ns.currentConcurrency, tc.agents, ns.busyAgents-tc.agents, 0));
                }else {
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            ns.currentConcurrency, ns.busyAgents, 0, freeAgents));
                }
                logs.append(String.format("拨打量=%d, 接通数=%d, 转人工触发=%d\n",
                        ns.total, ns.connectNum, ns.transferNum));
                logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs\n", ns.avgRingTime, ns.avgRobotTime));
                finalConcurrency = tc.initConcurrency;
                logs.append(String.format("使用冷启动策略配置的并发继续外呼=%d\n", finalConcurrency));
                int newCallNum = tc.initConcurrency-ns.currentConcurrency;
                logs.append(String.format("本轮新发起外呼数量=%d\n", newCallNum));
                //没有达到设置的并发，新增外呼
                if(cc.newBatchId){//新数据集
                    createNewCustomer.createCu(cc, newCallNum, windowDate);
                }
                log.info("[adjustConcurrency] 第 {} 轮冷启动延续，并发={}, 新外呼={}, 窗口客户总数={}",
                        i, finalConcurrency, newCallNum, ns.total);
            }else{
                logs.append(String.format("========== 第 %d 轮决策开始 ==========\n", i));
                logs.append("当前时间=").append(formatted).append("\n");
                logs.append("自动调度策略执行中：\n");
                NodeState ns = calculateWindows.getNodeState(windowDate, tc.statWindowSec, cc.batchId);
                logs.append(String.format("任务配置并发=%d, 坐席总数=%d, 预留坐席数=%d \n", tc.beforeConcurrency,tc.agents,tc.reserveAgents));
                logs.append(String.format("窗口统计：窗口内外呼总数=%d\n", ns.total));
                int freeAgents = tc.agents-ns.busyAgents;//空闲坐席数
                if(freeAgents<0){//有客户转人工排队
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            ns.currentConcurrency, tc.agents, ns.busyAgents-tc.agents, 0));
                }else {
                    logs.append(String.format("当前并发=%d, 人工中服务中=%d, 转人工排队=%d, 空闲坐席=%d\n",
                            ns.currentConcurrency, ns.busyAgents, 0, freeAgents));
                }
                logs.append(String.format("拨打量=%d, 接通数=%d, 转人工触发=%d\n",
                        ns.total, ns.connectNum, ns.transferNum));
                logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs\n", ns.avgRingTime, ns.avgRobotTime));

                // 转人工需求比例 D
                double demandRate = ns.avgConnectRote * ns.avgTransferRote;
                if (demandRate < 0.01) {
                    logs.append(String.format(">>> demandRate过低(=%.4f)，强制设为0.01\n", demandRate));
                    demandRate = 0.01;
                }
                logs.append(String.format("Step1 基础比例: 接通率=%.2f%%, 转人工率=%.2f%%, 需求比例D=%.4f\n",
                        ns.avgConnectRote * 100, ns.avgTransferRote * 100, demandRate));

                // ===== Step 2 & 3: 延迟补偿（双重） =====
                double rawDelay = (ns.avgRingTime + ns.avgRobotTime) / tc.controlPeriodSec;
                double delayFactor = rawDelay / (1 + rawDelay);          // 压缩到[0,1)
                double delayDiscount = 1 - delayFactor;                  // 折减系数 M
                double demandRateAdjusted = demandRate * (1 + tc.k * rawDelay); // 需求放大 D'
                logs.append(String.format("Step2 延迟补偿参数:\n  原始延迟=%.1fs, 控制周期=%ds, 原始延迟因子=%.2f\n",
                        ns.avgRingTime + ns.avgRobotTime, tc.controlPeriodSec, rawDelay));
                logs.append(String.format("  延迟压缩(delayFactor)=%.4f, 折减系数M=%.4f\n", delayFactor, delayDiscount));
                logs.append(String.format("  需求放大系数=1+%.1f*%.2f=%.4f, 调整后需求D'=%.4f\n",
                        tc.k, rawDelay, 1 + tc.k * rawDelay, demandRateAdjusted));

                // ===== Step 4: 可用坐席能力 S =====
                double effectiveAgents = Math.max(freeAgents, 0);
                logs.append(String.format("Step3 可用坐席能力 S = max(空闲, 0) = %d\n",
                        freeAgents, effectiveAgents));

                // ===== Step 5: 目标并发（理论值） =====
                double targetConcurrency = effectiveAgents / demandRateAdjusted;
                logs.append(String.format("Step4 理论目标并发 = S / D' = %.1f / %.4f = %.2f\n",
                        effectiveAgents, demandRateAdjusted, targetConcurrency));
                // 应用延迟折减
                targetConcurrency = targetConcurrency * delayDiscount;
                logs.append(String.format("  应用延迟折减(×%.4f)后 = %.2f\n", delayDiscount, targetConcurrency));
                // 人工旋钮
                targetConcurrency = targetConcurrency * tc.alpha;
                logs.append(String.format("  应用外呼比例(α=%.2f)后 = %.2f\n", tc.alpha, targetConcurrency));

                // ===== Step 6: 限制范围（理论上下限） =====
                targetConcurrency = Math.max(tc.minConcurrency, Math.min(targetConcurrency, tc.maxConcurrencyCap));
                logs.append(String.format("Step5 理论目标范围限制[%d, %d]后 = %.2f\n",
                        tc.minConcurrency, tc.maxConcurrencyCap, targetConcurrency));

                // ===== Step 7: application.properties平滑调整 =====
                double upStep = Math.max(tc.beforeConcurrency * 0.1, 1.0);
                double downStep = Math.max(tc.beforeConcurrency * 0.2, 1.0);
                double newConcurrency;
                if (targetConcurrency > tc.beforeConcurrency) {
                    newConcurrency = tc.beforeConcurrency + Math.min(targetConcurrency - tc.beforeConcurrency, upStep);
                    logs.append(String.format("Step6 平滑上升: 上限+10%%(=%.2f), 实际升至 %.2f\n", upStep, newConcurrency));
                } else {
                    newConcurrency = tc.beforeConcurrency - Math.min(tc.beforeConcurrency - targetConcurrency, downStep);
                    logs.append(String.format("Step6 平滑下降: 下限-20%%(=%.2f), 实际降至 %.2f\n", downStep, newConcurrency));
                }

                // ===== Step 8: 保护机制 =====
                logs.append("Step7 保护检查:\n");
                // 1) 排队保护
                if (freeAgents < 0) {
                    double before = newConcurrency;
                    newConcurrency *= 0.7;
                    logs.append(String.format("  [排队>0] 强制降速: %.2f -> %.2f (×0.7)\n", before, newConcurrency));
                } else {
                    logs.append("  [排队=0] 无需降速\n");
                }
                // 2) 坐席不足保护
                if (freeAgents <= tc.reserveAgents && freeAgents >= 0) {
                    double limit = tc.beforeConcurrency * 0.8;
                    if (newConcurrency > limit) {
                        logs.append(String.format("  [0<=空闲坐席(%d)≤冗余(%d)] 进一步限制并发: %.2f -> %.2f\n",
                                freeAgents, tc.reserveAgents, newConcurrency, limit));
                        newConcurrency = limit;
                    } else {
                        logs.append(String.format("  [空闲坐席≤冗余] 无额外限制(%.2f ≤ %.2f)\n", newConcurrency, limit));
                    }
                } else {
                    logs.append("  [空闲坐席充足] 无需额外限制\n");
                }
                // 3) 转人工成功率保护
//                double successRate = (ns.transferCount == 0) ? 1 : (double) ns.transferNum / st.transferCount;
//                if (successRate < 0.6) {
//                    double before = newConcurrency;
//                    newConcurrency *= 0.8;
//                    logs.append(String.format("  [成功率过低(%.1f%%)] 强制降速: %.2f -> %.2f (×0.8)\n",
//                            successRate * 100, before, newConcurrency));
//                } else {
//                    logs.append(String.format("  [成功率正常(%.1f%%)] 无需降速\n", successRate * 100));
//                }

                // ===== Step 9: 兜底 =====
                if (newConcurrency < 1) {
                    logs.append("  并发<1，兜底为1\n");
                    newConcurrency = 1;
                }
                newConcurrency = Math.max(tc.minConcurrency, newConcurrency);
                finalConcurrency = (int) Math.round(newConcurrency);
                int newCallNum = finalConcurrency-ns.currentConcurrency;
                if(newCallNum>0){
                    logs.append(String.format("本轮新发起外呼数量=%d\n", newCallNum));
                    //没有达到设置的并发，新增外呼
                    if(cc.newBatchId){//新数据集
                        createNewCustomer.createCu(cc, newCallNum, windowDate);
                    }
                }else {
                    logs.append("无新发起外呼\n");
                }
                logs.append(String.format("========== 第 %d 决策结果: 目标总并发 = %d ==========\n", i, finalConcurrency));
                tc.setBeforeConcurrency(finalConcurrency);
                log.info("[adjustConcurrency] 第 {} 轮自动调度完成，最终并发={}, 新外呼={}, demandRate={}, targetConcurrency={}",
                        i, finalConcurrency, Math.max(newCallNum, 0), String.format("%.4f", demandRate), String.format("%.2f", targetConcurrency));
            }
            cr.rounds++;
            cr.result.add(finalConcurrency);
            cr.logs.add(logs.toString());
            // 将本轮收集的 logs 也输出到日志系统
            String logContent = logs.toString();
            for (String line : logContent.split("\n")) {
                if (!line.trim().isEmpty()) {
                    log.info("[RoundLog] {}", line);
                }
            }
        }
        log.info("[adjustConcurrency] 任务结束，总轮数={}, 并发结果={}", cr.rounds, cr.result);
        return cr;
    }

}
