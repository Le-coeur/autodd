package com.example.autodd.simulation;

import lombok.Data;

/**
 * 窗口指标：对滑动时间窗口内已结束通话的统计结果。
 * <p>
 * 在整个系统中的作用：
 * 作为 {@link WindowStats#computeMetrics()} 的计算结果载体，将原始通话记录
 * 聚合为 {@link SimulationScheduler} 每轮决策所需的量化指标。
 * 这些指标直接参与 Step 1~9 算法的比例估算、延迟补偿与保护机制判断。
 * <p>
 * 核心指标说明：
 * <ul>
 *   <li>{@code endedTotal}：窗口样本量，用于除法时的分母；</li>
 *   <li>{@code connectNum} / {@code transferNum}：计算接通率和转人工率的分子；</li>
 *   <li>{@code avgRingTime} / {@code avgRobotTime}：计算延迟补偿因子 rawDelay 的输入；</li>
 *   <li>{@code transferSuccessNum}：计算转人工成功率，触发保护机制。</li>
 * </ul>
 */
@Data
public class WindowMetrics {
    /** 窗口内已结束通话总数，即样本量 */
    private int endedTotal;
    /** 窗口内接通数（connectFlag = true 的记录数） */
    private int connectNum;
    /** 窗口内转人工触发数（transferFlag = true 的记录数） */
    private int transferNum;
    /** 平均振铃时间（秒），窗口内所有记录的 ringTime 算术平均值 */
    private double avgRingTime;
    /** 平均机器人通话时间（秒），窗口内所有记录的 robotTime 算术平均值 */
    private double avgRobotTime;
    /** 转人工成功数（最终状态为 talkHangup 的记录数） */
    private int transferSuccessNum;

    /**
     * 计算转人工成功率。
     * <p>
     * 公式：transferSuccessRate = transferSuccessNum / transferNum
     * <p>
     * 含义：在所有触发了转人工的外呼中，最终成功与坐席完成通话的比例。
     * 该指标用于 Step 7 保护机制判断：若成功率过低，则降低并发以保护客户体验。
     *
     * @return 转人工成功率，范围 [0.0, 1.0]；
     *         若 transferNum 为 0（无转人工样本），则保守返回 1.0，避免误触发降速
     */
    public double getTransferSuccessRate() {
        return transferNum == 0 ? 1.0 : (double) transferSuccessNum / transferNum;
    }
}
