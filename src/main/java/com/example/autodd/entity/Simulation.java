package com.example.autodd.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模拟记录表：记录每一次模拟的基本信息、参数配置和汇总结果。
 * <p>
 * 在整个系统中的作用：
 * 作为模拟的顶层聚合根，每次调用 /api/simulation/start 时创建一条记录，
 * 模拟过程中关联 {@link SimulationRound} 和 {@link AgentTimeline} 子表，
 * 模拟结束后更新状态和汇总指标。
 */
@Data
@TableName("simulation")
public class Simulation {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 客户批次ID */
    private Long batchId;

    /** 模拟名称（用户可自定义，如"测试1-10坐席"） */
    private String name;

    /**
     * 状态：0=运行中, 1=已完成, 2=异常终止
     */
    private Integer status;

    /** 任务参数快照（JSON），包含 minConcurrency、maxConcurrencyCap、agents、alpha 等 */
    private String paramJson;

    /** 结果快照（JSON），包含总轮数、每轮并发数组、每轮日志数组 */
    private String resultJson;

    /** 坐席整体繁忙率（0~1），模拟结束后计算 */
    private BigDecimal agentBusyRate;

    /** 模拟开始时间 */
    private LocalDateTime startedAt;

    /** 模拟结束时间 */
    private LocalDateTime endedAt;

    /** 记录创建时间 */
    private LocalDateTime createdAt;
}
