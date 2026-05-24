package com.example.autodd.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 轮次快照 DTO：SimulationScheduler 每轮收集后传递给数据收集器的内存对象。
 * <p>
 * 包含该轮的全部状态指标，用于异步写入 simulation_round 表。
 */
@Data
public class RoundSnapshot {

    private int roundIdx;
    private LocalDateTime simulatedTime;
    private int targetConcurrency;
    private int currentConcurrency;
    private int dialing;
    private int ringing;
    private int robot;
    private int queuing;
    private int talking;
    private int freeAgents;
    private int busyAgents;
    private int windowEnded;
    private int windowConnect;
    private int windowTransfer;
    private int windowSuccess;
    private double avgRingTime;
    private double avgRobotTime;
    private String decisionLog;
}
