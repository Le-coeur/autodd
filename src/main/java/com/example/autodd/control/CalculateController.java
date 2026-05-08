package com.example.autodd.control;

import com.example.autodd.result.CaculateResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 外呼并发智能调度演示程序
 *
 * 核心逻辑：
 * 1. 根据实时和窗口统计，计算延迟补偿后的转人工需求比例
 * 2. 用可用坐席能力除以需求，得到理论并发
 * 3. 应用延迟折减、平滑限幅、保护机制，得到最终目标总并发
 */
public class CaculateController {

    // ==================== 可调整参数 ====================
    static int minConcurrency = 5; //最小并发数
    static int maxConcurrencyCap = 500; //最大并发数
    static int initConcurrency = 20;  //初始并发
    static int controlPeriodSec = 10;       // 控制周期（秒）
    static int statWindowSec = 60;          // 统计窗口（秒）
    static int reserveAgents = 10;          // 冗余坐席数
    static double alpha = 1.0;              // 外呼比例（人工旋钮）
    static double k = 0.7;                  // 延迟放大经验系数
    static int coldStartThreshold = 50;     // 冷启动样本阈值

    // ==================== 实时数据（外部传入） ====================
    public static class RealTimeData {
        int freeAgents;            // 空闲坐席数
        int transferQueue;         // 转人工排队数
        int currentConcurrency;    // 当前并发

        public RealTimeData(int freeAgents, int transferQueue, int currentConcurrency) {
            this.freeAgents = freeAgents;
            this.transferQueue = transferQueue;
            this.currentConcurrency = currentConcurrency;
        }
    }

    // ==================== 窗口统计数据（外部传入） ====================
    public static class WindowStats {
        int dialCount;             // 外呼发起数
        int connectCount;          // 接通数
        int transferCount;         // 转人工触发数
        int transferSuccessCount;  // 转人工成功数
        double avgRingTime;        // 平均振铃时间（秒）
        double avgRobotTime;       // 平均机器人通话时间（秒）

        public WindowStats(int dialCount, int connectCount, int transferCount,
                    int transferSuccessCount, double avgRingTime, double avgRobotTime) {
            this.dialCount = dialCount;
            this.connectCount = connectCount;
            this.transferCount = transferCount;
            this.transferSuccessCount = transferSuccessCount;
            this.avgRingTime = avgRingTime;
            this.avgRobotTime = avgRobotTime;
        }
    }

    public static class AdjustmentResult {
        public int result;
        public List<String> logs;

        public AdjustmentResult(int result, List<String> logs) {
            this.result = result;
            this.logs = logs;
        }
    }

    /**
     * 核心决策方法：根据实时数据和窗口统计，计算下一周期的目标总并发
     */
    public static CaculateResult adjustConcurrency(RealTimeData rt, WindowStats st) {
        int rouds = 5;//轮次
//        List<String> logs = new ArrayList<>();

        CaculateResult cr = new CaculateResult();
        for(int i=1; i<=rouds; ++i){
            StringBuffer logs = new StringBuffer();
            logs.append(String.format("\n========== 第 %d 轮决策开始 ==========", i));
            logs.append(String.format("当前并发=%d, 空闲坐席=%d, 转人工排队=%d",
                    rt.currentConcurrency, rt.freeAgents, rt.transferQueue));
            logs.append(String.format("窗口统计: 拨打量=%d, 接通数=%d, 转人工触发=%d, 转人工成功=%d",
                    st.dialCount, st.connectCount, st.transferCount, st.transferSuccessCount));
            logs.append(String.format("平均振铃=%.1fs, 平均机器人通话=%.1fs", st.avgRingTime, st.avgRobotTime));

            int currentConcurrency = rt.currentConcurrency;
            // ----- 冷启动判断 -----
            if (st.dialCount < coldStartThreshold) {
                logs.append(">>> 样本量不足(" + st.dialCount + "<" + coldStartThreshold + ")，进入冷启动模式");
                int result = coldStartDecision(currentConcurrency, logs);
                r
            }

            // ===== Step 1: 计算基础比例 =====
            double connectRate = (st.dialCount == 0) ? 0 : (double) st.connectCount / st.dialCount;
            double transferRate = (st.connectCount == 0) ? 0 : (double) st.transferCount / st.connectCount;
            // 转人工需求比例 D
            double demandRate = connectRate * transferRate;
            if (demandRate < 0.01) {
                logs.append(">>> demandRate过低(=" + String.format("%.4f", demandRate) + ")，强制设为0.01");
                demandRate = 0.01;
            }
            logs.append(String.format("\nStep1 基础比例: 接通率=%.2f%%, 转人工率=%.2f%%, 需求比例D=%.4f",
                    connectRate * 100, transferRate * 100, demandRate));

            // ===== Step 2 & 3: 延迟补偿（双重） =====
            double rawDelay = (st.avgRingTime + st.avgRobotTime) / controlPeriodSec;
            double delayFactor = rawDelay / (1 + rawDelay);          // 压缩到[0,1)
            double delayDiscount = 1 - delayFactor;                  // 折减系数 M
            double demandRateAdjusted = demandRate * (1 + k * rawDelay); // 需求放大 D'
            logs.append(String.format("\nStep2 延迟补偿参数:\n  原始延迟=%.1fs, 控制周期=%ds, 原始延迟因子=%.2f",
                    st.avgRingTime + st.avgRobotTime, controlPeriodSec, rawDelay));
            logs.append(String.format("  延迟压缩(delayFactor)=%.4f, 折减系数M=%.4f", delayFactor, delayDiscount));
            logs.append(String.format("  需求放大系数=1+%.1f*%.2f=%.4f, 调整后需求D'=%.4f",
                    k, rawDelay, 1 + k * rawDelay, demandRateAdjusted));

            // ===== Step 4: 可用坐席能力 S =====
            double effectiveAgents = Math.max(rt.freeAgents - reserveAgents, 1);
            logs.append(String.format("\nStep3 可用坐席能力 S = max(空闲%d - 冗余%d, 1) = %.1f",
                    rt.freeAgents, reserveAgents, effectiveAgents));

            // ===== Step 5: 目标并发（理论值） =====
            double targetConcurrency = effectiveAgents / demandRateAdjusted;
            logs.append(String.format("\nStep4 理论目标并发 = S / D' = %.1f / %.4f = %.2f",
                    effectiveAgents, demandRateAdjusted, targetConcurrency));
            // 应用延迟折减
            targetConcurrency = targetConcurrency * delayDiscount;
            logs.append(String.format("  应用延迟折减(×%.4f)后 = %.2f", delayDiscount, targetConcurrency));
            // 人工旋钮
            targetConcurrency = targetConcurrency * alpha;
            logs.append(String.format("  应用外呼比例(α=%.2f)后 = %.2f", alpha, targetConcurrency));

            // ===== Step 6: 限制范围（理论上下限） =====
            targetConcurrency = Math.max(minConcurrency, Math.min(targetConcurrency, maxConcurrencyCap));
            logs.append(String.format("Step5 理论目标范围限制[%d, %d]后 = %.2f",
                    minConcurrency, maxConcurrencyCap, targetConcurrency));

            // ===== Step 7: 平滑调整 =====
            double upStep = currentConcurrency * 0.1;
            double downStep = currentConcurrency * 0.2;
            double newConcurrency;
            if (targetConcurrency > currentConcurrency) {
                newConcurrency = currentConcurrency + Math.min(targetConcurrency - currentConcurrency, upStep);
                logs.append(String.format("\nStep6 平滑上升: 上限+10%%(=%.2f), 实际升至 %.2f", upStep, newConcurrency));
            } else {
                newConcurrency = currentConcurrency - Math.min(currentConcurrency - targetConcurrency, downStep);
                logs.append(String.format("\nStep6 平滑下降: 下限-20%%(=%.2f), 实际降至 %.2f", downStep, newConcurrency));
            }

            // ===== Step 8: 保护机制 =====
            logs.append("\nStep7 保护检查:");
            // 1) 排队保护
            if (rt.transferQueue > 0) {
                double before = newConcurrency;
                newConcurrency *= 0.7;
                logs.append(String.format("  [排队>0] 强制降速: %.2f -> %.2f (×0.7)", before, newConcurrency));
            } else {
                logs.append("  [排队=0] 无需降速");
            }
            // 2) 坐席不足保护
            if (rt.freeAgents <= reserveAgents) {
                double limit = currentConcurrency * 0.8;
                if (newConcurrency > limit) {
                    logs.append(String.format("  [空闲坐席(%d)≤冗余(%d)] 进一步限制并发: %.2f -> %.2f",
                            rt.freeAgents, reserveAgents, newConcurrency, limit));
                    newConcurrency = limit;
                } else {
                    logs.append(String.format("  [空闲坐席≤冗余] 无额外限制(%.2f ≤ %.2f)", newConcurrency, limit));
                }
            } else {
                logs.append("  [空闲坐席充足] 无需额外限制");
            }
            // 3) 转人工成功率保护
            double successRate = (st.transferCount == 0) ? 1 : (double) st.transferSuccessCount / st.transferCount;
            if (successRate < 0.6) {
                double before = newConcurrency;
                newConcurrency *= 0.8;
                logs.append(String.format("  [成功率过低(%.1f%%)] 强制降速: %.2f -> %.2f (×0.8)",
                        successRate * 100, before, newConcurrency));
            } else {
                logs.append(String.format("  [成功率正常(%.1f%%)] 无需降速", successRate * 100));
            }

            // ===== Step 9: 兜底 =====
            if (newConcurrency < 1) {
                logs.append("  并发<1，兜底为1");
                newConcurrency = 1;
            }
            int finalConcurrency = (int) Math.round(newConcurrency);
            logs.append(String.format("\n========== 第 %d 决策结果: 目标总并发 = %d ==========", i, finalConcurrency));
        }

        return new AdjustmentResult(finalConcurrency, logs);
    }

    /** 冷启动策略 */
    private static int coldStartDecision(int currentConcurrency, StringBuffer logs) {
        // 使用经验值
        double connectRate = 0.25;
        double transferRate = 0.40;
        double demandRate = connectRate * transferRate;  // =0.1
        logs.append(String.format("冷启动经验: 接通率=25%%, 转人工率=40%%, 需求比例=%.2f", demandRate));

        // 只允许缓慢上升
        double upStep = currentConcurrency * 0.1;
        double newConcurrency = currentConcurrency + upStep;
        // 不允许超过初始并发的2倍
        double cap = initConcurrency * 2.0;
        if (newConcurrency > cap) {
            newConcurrency = cap;
            logs.append(String.format("冷启动上限限制(2*初始=%d) = %.2f", initConcurrency, cap));
        }
        if (newConcurrency < 1) newConcurrency = 1;
        int finalConc = (int) Math.round(newConcurrency);
        logs.append(String.format("冷启动调整: 当前%d -> 目标%d (试探性放量)", currentConcurrency, finalConc));
        return finalConc;
    }

    // ==================== 配置读写（供页面控制） ====================
    public static Map<String, Object> getConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("minConcurrency", minConcurrency);
        config.put("maxConcurrencyCap", maxConcurrencyCap);
        config.put("initConcurrency", initConcurrency);
        config.put("controlPeriodSec", controlPeriodSec);
        config.put("statWindowSec", statWindowSec);
        config.put("reserveAgents", reserveAgents);
        config.put("alpha", alpha);
        config.put("k", k);
        config.put("coldStartThreshold", coldStartThreshold);
        return config;
    }

    public static void setConfig(Map<String, Object> config) {
        if (config.containsKey("minConcurrency")) minConcurrency = ((Number) config.get("minConcurrency")).intValue();
        if (config.containsKey("maxConcurrencyCap")) maxConcurrencyCap = ((Number) config.get("maxConcurrencyCap")).intValue();
        if (config.containsKey("initConcurrency")) initConcurrency = ((Number) config.get("initConcurrency")).intValue();
        if (config.containsKey("controlPeriodSec")) controlPeriodSec = ((Number) config.get("controlPeriodSec")).intValue();
        if (config.containsKey("statWindowSec")) statWindowSec = ((Number) config.get("statWindowSec")).intValue();
        if (config.containsKey("reserveAgents")) reserveAgents = ((Number) config.get("reserveAgents")).intValue();
        if (config.containsKey("alpha")) alpha = ((Number) config.get("alpha")).doubleValue();
        if (config.containsKey("k")) k = ((Number) config.get("k")).doubleValue();
        if (config.containsKey("coldStartThreshold")) coldStartThreshold = ((Number) config.get("coldStartThreshold")).intValue();
    }
}
