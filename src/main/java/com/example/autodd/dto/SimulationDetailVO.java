package com.example.autodd.dto;

import lombok.Data;

/**
 * 模拟详情视图对象：包含任务参数和关联的批次参数。
 */
@Data
public class SimulationDetailVO {

    /** 模拟ID */
    private Long simulationId;

    // ==================== 任务参数 ====================
    private Integer minConcurrency;
    private Integer maxConcurrencyCap;
    private Integer initConcurrency;
    private Integer controlPeriodSec;
    private Integer statWindowSec;
    private Integer agents;
    private Integer reserveAgents;
    private Double alpha;
    private Double k;
    private Integer rounds;
    private Long batchId;

    // ==================== 批次参数 ====================
    private BatchDetailVO batch;
}
