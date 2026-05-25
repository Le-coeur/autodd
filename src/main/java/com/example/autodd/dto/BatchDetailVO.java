package com.example.autodd.dto;

import lombok.Data;

/**
 * 批次详情视图对象：包含批次基本信息、生成参数及结果统计。
 */
@Data
public class BatchDetailVO {

    private Long batchId;
    private String batchName;
    private Integer count;

    // 生成结果统计
    private Integer ringHangupCount;
    private Integer robotHangupCount;
    private Integer talkHangupCount;

    // 接通率范围
    private Double connectRateMin;
    private Double connectRateMax;

    // 转人工率范围
    private Double transferRateMin;
    private Double transferRateMax;

    // 振铃时间范围(s)
    private Double ringTimeMin;
    private Double ringTimeMax;

    // 机器人通话时间范围(s)
    private Double robotTimeMin;
    private Double robotTimeMax;

    // 排队等待时间范围(s)
    private Double queueTimeMin;
    private Double queueTimeMax;

    // 坐席通话时间范围(s)
    private Double talkTimeMin;
    private Double talkTimeMax;
}
