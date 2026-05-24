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
    private BigDecimal minBusySec;
    private BigDecimal avgBusySec;

    private BigDecimal totalFreeSec;
    private BigDecimal maxFreeSec;
    private BigDecimal minFreeSec;
    private BigDecimal avgFreeSec;

    private BigDecimal busyRate;       // 百分比 0-100

    private LocalDateTime createdAt;
}
