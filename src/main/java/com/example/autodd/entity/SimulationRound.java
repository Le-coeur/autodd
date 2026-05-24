package com.example.autodd.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模拟轮次快照表：记录每轮决策后的完整系统状态。
 * <p>
 * 在整个系统中的作用：
 * 作为时间曲线图的基础数据源，每轮决策完成后写入一条记录，
 * 包含该轮的并发目标、实时状态计数、窗口统计指标等。
 * 前端通过查询此表绘制多指标时间曲线（折线图）。
 */
@Data
@TableName("simulation_round")
public class SimulationRound {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联模拟ID */
    private Long simulationId;

    /** 轮次索引（从0开始） */
    private Integer roundIdx;

    /** 该轮对应的模拟时间（用于横轴时间轴） */
    private LocalDateTime simulatedTime;

    /** 该轮目标并发 */
    private Integer targetConcurrency;

    /** 当前正在进行的通话总数（dialingCount） */
    private Integer currentConcurrency;

    /** 拨号中 */
    private Integer dialing;

    /** 振铃中 */
    private Integer ringing;

    /** 机器人对话中 */
    private Integer robot;

    /** 排队中 */
    private Integer queuing;

    /** 人工通话中 */
    private Integer talking;

    /** 空闲坐席数 */
    private Integer freeAgents;

    /** 繁忙坐席数 */
    private Integer busyAgents;

    /** 窗口内已结束通话数 */
    private Integer windowEnded;

    /** 窗口内接通数 */
    private Integer windowConnect;

    /** 窗口内转人工触发数 */
    private Integer windowTransfer;

    /** 窗口内转人工成功数 */
    private Integer windowSuccess;

    /** 平均振铃时间（秒） */
    private Double avgRingTime;

    /** 平均机器人时间（秒） */
    private Double avgRobotTime;

    /** 该轮完整决策日志（可选，用于回溯） */
    private String decisionLog;

    /** 记录创建时间 */
    private LocalDateTime createdAt;
}
