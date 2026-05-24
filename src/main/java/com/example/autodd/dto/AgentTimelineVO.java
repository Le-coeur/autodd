package com.example.autodd.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 坐席时间线视图对象：返回给前端用于甘特图绘制的单条时间线段。
 */
@Data
public class AgentTimelineVO {

    private Integer agentId;
    private Integer state;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer customerBatchIndex;
    private String customerState;
}
