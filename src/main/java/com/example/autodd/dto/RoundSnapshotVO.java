package com.example.autodd.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 轮次快照视图对象：返回给前端用于图表绘制的单轮数据。
 */
@Data
public class RoundSnapshotVO {

    private Integer roundIdx;
    private LocalDateTime simulatedTime;
    private Integer targetConcurrency;
    private Integer currentConcurrency;
    private Integer dialing;
    private Integer ringing;
    private Integer robot;
    private Integer queuing;
    private Integer talking;
    private Integer freeAgents;
    private Integer busyAgents;
    private Integer windowEnded;
    private Integer windowConnect;
    private Integer windowTransfer;
    private Integer windowSuccess;
    private Double avgRingTime;
    private Double avgRobotTime;
    /** 该轮完整决策日志 */
    private String decisionLog;
}
