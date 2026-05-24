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

    // 整体汇总指标
    private BigDecimal totalBusySec;
    private BigDecimal maxBusySec;
    private BigDecimal minBusySec;
    private BigDecimal avgBusySec;

    private BigDecimal totalFreeSec;
    private BigDecimal maxFreeSec;
    private BigDecimal minFreeSec;
    private BigDecimal avgFreeSec;

    private BigDecimal busyRate;       // 百分比

    private List<AgentStatVO> agents;

    @Data
    public static class AgentStatVO {
        private Integer agentId;

        private BigDecimal totalBusySec;
        private BigDecimal maxBusySec;
        private BigDecimal minBusySec;
        private BigDecimal avgBusySec;

        private BigDecimal totalFreeSec;
        private BigDecimal maxFreeSec;
        private BigDecimal minFreeSec;
        private BigDecimal avgFreeSec;

        private BigDecimal busyRate;   // 百分比
    }
}
