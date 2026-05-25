package com.example.autodd.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 坐席汇总统计表（模拟结束时预计算）。
 */
@Data
@TableName("simulation_agent_summary")
public class SimulationAgentSummary {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long simulationId;
    private Integer agentId;           // NULL 表示整体汇总

    private BigDecimal totalBusySec;
    private BigDecimal maxBusySec;
    private BigDecimal avgBusySec;

    private BigDecimal totalFreeSec;
    private BigDecimal maxFreeSec;
    private BigDecimal avgFreeSec;

    private BigDecimal busyRate;       // 百分比 0-100

    // 运营指标（agentId != null 时有效；整体汇总时部分字段复用为平均值）
    private Integer callsHandled;
    private BigDecimal firstResponseSec;
    private BigDecimal maxConsecutiveFreeSec;
    private BigDecimal transferSuccessRate;

    // 整体汇总特有：各坐席平均通话/空闲时长的算术平均
    private BigDecimal avgBusySecByAgent;
    private BigDecimal avgFreeSecByAgent;

    private LocalDateTime createdAt;
}
