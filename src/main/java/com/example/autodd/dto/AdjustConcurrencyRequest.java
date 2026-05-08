package com.example.autodd.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

@Data
public class AdjustConcurrencyRequest {

    // ==================== Task Config Fields ====================

    @NotNull(message = "minConcurrency cannot be null")
    @Min(value = 1, message = "minConcurrency must be at least 1")
    private Integer minConcurrency;

    @NotNull(message = "maxConcurrencyCap cannot be null")
    @Min(value = 1, message = "maxConcurrencyCap must be at least 1")
    private Integer maxConcurrencyCap;

    @NotNull(message = "initConcurrency cannot be null")
    @Min(value = 1, message = "initConcurrency must be at least 1")
    private Integer initConcurrency;

    @NotNull(message = "controlPeriodSec cannot be null")
    @Min(value = 1, message = "controlPeriodSec must be at least 1")
    private Integer controlPeriodSec;

    @NotNull(message = "statWindowSec cannot be null")
    @Min(value = 1, message = "statWindowSec must be at least 1")
    private Integer statWindowSec;

    @NotNull(message = "agents cannot be null")
    @Min(value = 1, message = "agents must be at least 1")
    private Integer agents;

    @NotNull(message = "reserveAgents cannot be null")
    @Min(value = 0, message = "reserveAgents cannot be negative")
    private Integer reserveAgents;

    @NotNull(message = "alpha cannot be null")
    private Double alpha;

    @NotNull(message = "k cannot be null")
    private Double k;

    @NotNull(message = "rounds cannot be null")
    @Min(value = 1, message = "rounds must be at least 1")
    private Integer rounds;

    // Optional - if null, backend generates new batch
    private Long batchId;

    // ==================== Customer Config Fields ====================

    @NotNull(message = "connectRoteMin cannot be null")
    private Double connectRoteMin;

    @NotNull(message = "connectRoteMax cannot be null")
    private Double connectRoteMax;

    @NotNull(message = "transferRoteMin cannot be null")
    private Double transferRoteMin;

    @NotNull(message = "transferRoteMax cannot be null")
    private Double transferRoteMax;

    @NotNull(message = "ringTimeMin cannot be null")
    private Double ringTimeMin;

    @NotNull(message = "ringTimeMax cannot be null")
    private Double ringTimeMax;

    @NotNull(message = "robotTimeMin cannot be null")
    private Double robotTimeMin;

    @NotNull(message = "robotTimeMax cannot be null")
    private Double robotTimeMax;

    @NotNull(message = "queueTimeMin cannot be null")
    private Double queueTimeMin;

    @NotNull(message = "queueTimeMax cannot be null")
    private Double queueTimeMax;

    @NotNull(message = "talkTimeMin cannot be null")
    private Double talkTimeMin;

    @NotNull(message = "talkTimeMax cannot be null")
    private Double talkTimeMax;
}
