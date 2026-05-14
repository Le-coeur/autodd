package com.example.autodd.simulation;

import lombok.Data;

/**
 * 窗口指标：对滑动时间窗口内已结束通话的统计结果。
 */
@Data
public class WindowMetrics {
    /** 窗口内已结束通话总数 */
    private int endedTotal;
    /** 窗口内接通数 */
    private int connectNum;
    /** 窗口内转人工数 */
    private int transferNum;
    /** 平均振铃时间（秒） */
    private double avgRingTime;
    /** 平均机器人通话时间（秒） */
    private double avgRobotTime;
}
