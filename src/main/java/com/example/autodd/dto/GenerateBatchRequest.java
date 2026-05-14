package com.example.autodd.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 生成批次请求 DTO。
 */
@Data
public class GenerateBatchRequest {

    /** 批次名字 */
    @NotBlank(message = "batchName cannot be blank")
    private String batchName;

    /** 生成数量 */
    @NotNull(message = "count cannot be null")
    @Min(value = 1, message = "count must be at least 1")
    private Integer count;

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
