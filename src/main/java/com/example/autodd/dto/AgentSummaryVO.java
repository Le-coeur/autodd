package com.example.autodd.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 坐席汇总统计视图对象。
 */
@Data
public class AgentSummaryVO {

    private Integer totalAgents;
    private Long simulationDurationSec;

    // 整体汇总指标（原始秒数，用于计算）
    private BigDecimal totalBusySec;
    private BigDecimal maxBusySec;
    private BigDecimal avgBusySec;         // 段加权：总繁忙时长 / 总繁忙段数
    private BigDecimal avgBusySecByAgent;  // 坐席平均：各坐席 avgBusySec 的算术平均

    private BigDecimal totalFreeSec;
    private BigDecimal maxFreeSec;
    private BigDecimal avgFreeSec;         // 段加权：总空闲时长 / 总空闲段数
    private BigDecimal avgFreeSecByAgent;  // 坐席平均：各坐席 avgFreeSec 的算术平均

    private BigDecimal busyRate;           // 百分比

    // 整体汇总指标（格式化展示：如 1h30m2.31s / 20m1.00s / 39.98s）
    private String totalBusyTime;
    private String maxBusyTime;
    private String avgBusyTime;
    private String avgBusyTimeByAgent;
    private String totalFreeTime;
    private String maxFreeTime;
    private String avgFreeTime;
    private String avgFreeTimeByAgent;

    private List<AgentStatVO> agents;

    @Data
    public static class AgentStatVO {
        private Integer agentId;

        // 原始秒数
        private BigDecimal totalBusySec;
        private BigDecimal maxBusySec;
        private BigDecimal avgBusySec;

        private BigDecimal totalFreeSec;
        private BigDecimal maxFreeSec;
        private BigDecimal avgFreeSec;

        private BigDecimal busyRate;       // 百分比

        // 运营指标（原始秒数）
        private Integer callsHandled;              // 服务客户数（繁忙段数）
        private BigDecimal firstResponseSec;       // 首次响应等待时间（秒）
        private BigDecimal maxConsecutiveFreeSec;  // 最大连续空闲时长（秒）
        private BigDecimal transferSuccessRate;    // 转人工成功率（百分比）

        // 格式化展示（如 1h30m2.31s / 20m1.00s / 39.98s）
        private String totalBusyTime;
        private String maxBusyTime;
        private String avgBusyTime;
        private String totalFreeTime;
        private String maxFreeTime;
        private String avgFreeTime;
        private String firstResponseTime;
        private String maxConsecutiveFreeTime;
    }
}
