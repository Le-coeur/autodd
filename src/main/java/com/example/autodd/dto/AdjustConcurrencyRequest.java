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

    @NotNull(message = "batchId cannot be null")
    private Long batchId;
}
