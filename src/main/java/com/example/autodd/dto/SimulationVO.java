package com.example.autodd.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模拟记录视图对象：返回给前端的模拟列表项。
 */
@Data
public class SimulationVO {

    private Long id;
    private Long batchId;
    private String name;
    private Integer status;
    private BigDecimal agentBusyRate;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Integer totalRounds;
}
