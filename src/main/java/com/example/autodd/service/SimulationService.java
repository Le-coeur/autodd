package com.example.autodd.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.autodd.dto.*;
import com.example.autodd.entity.AgentTimeline;
import com.example.autodd.entity.Simulation;
import com.example.autodd.entity.SimulationRound;
import com.example.autodd.entity.SimulationAgentSummary;
import com.example.autodd.mapper.AgentTimelineMapper;
import com.example.autodd.mapper.BatchMapper;
import com.example.autodd.mapper.SimulationAgentSummaryMapper;
import com.example.autodd.mapper.SimulationMapper;
import com.example.autodd.mapper.SimulationRoundMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 模拟服务：负责模拟记录的创建、状态更新和查询。
 */
@Slf4j
@Service
public class SimulationService {

    @Resource
    private SimulationMapper simulationMapper;

    @Resource
    private SimulationRoundMapper simulationRoundMapper;

    @Resource
    private AgentTimelineMapper agentTimelineMapper;

    @Resource
    private BatchMapper batchMapper;

    @Resource
    private SimulationAgentSummaryMapper simulationAgentSummaryMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 创建一条模拟记录。
     *
     * @param batchId    批次ID
     * @param name       模拟名称
     * @param paramMap   参数快照
     * @return 新生成的模拟ID
     */
    @Transactional
    public Long createSimulation(Long batchId, String name, Map<String, Object> paramMap) {
        Simulation sim = new Simulation();
        sim.setBatchId(batchId);
        sim.setName(name != null ? name : ("模拟-" + batchId + "-" + LocalDateTime.now()));
        sim.setStatus(0);

        // 将批次参数合并到 paramMap，使 param_json 包含完整参数快照
        if (batchId != null) {
            com.example.autodd.test.Batch batch = batchMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.example.autodd.test.Batch>()
                            .eq("batch_id", batchId)
            );
            if (batch != null) {
                Map<String, Object> batchMap = new LinkedHashMap<>();
                batchMap.put("batchName", batch.getBatchName());
                batchMap.put("count", batch.getCount());
                if (batch.getConfigJson() != null && !batch.getConfigJson().isEmpty()) {
                    try {
                        Map<String, Object> config = objectMapper.readValue(batch.getConfigJson(), Map.class);
                        batchMap.putAll(config);
                    } catch (Exception e) {
                        log.warn("[SimulationService] 解析批次配置JSON失败, batchId={}", batchId);
                    }
                }
                paramMap.put("batch", batchMap);
            }
        }

        try {
            sim.setParamJson(objectMapper.writeValueAsString(paramMap));
        } catch (JsonProcessingException e) {
            sim.setParamJson("{}");
        }
        sim.setStartedAt(LocalDateTime.now());
        simulationMapper.insert(sim);
        log.info("[SimulationService] 创建模拟记录, id={}, batchId={}", sim.getId(), batchId);
        return sim.getId();
    }

    /**
     * 模拟完成后更新状态和结果。
     *
     * @param simulationId 模拟ID
     * @param resultMap    结果快照
     * @param status       状态：1=完成, 2=异常
     */
    @Transactional
    public void finishSimulation(Long simulationId, Map<String, Object> resultMap, int status) {
        Simulation sim = simulationMapper.selectById(simulationId);
        if (sim == null) return;

        sim.setStatus(status);
        sim.setEndedAt(LocalDateTime.now());
        try {
            sim.setResultJson(objectMapper.writeValueAsString(resultMap));
        } catch (JsonProcessingException e) {
            sim.setResultJson("{}");
        }

        // 计算整体繁忙率
        BigDecimal busyRate = calculateOverallBusyRate(simulationId);
        sim.setAgentBusyRate(busyRate);

        simulationMapper.updateById(sim);

        // 预计算并存储坐席汇总统计
        buildAgentSummary(simulationId);

        log.info("[SimulationService] 模拟结束, id={}, status={}, busyRate={}", simulationId, status, busyRate);
    }

    /**
     * 根据ID查询模拟记录。
     */
    public Simulation getSimulationById(Long simulationId) {
        return simulationMapper.selectById(simulationId);
    }

    /**
     * 删除模拟记录及其关联数据（级联删除轮次、坐席时间线）。
     *
     * @param simulationId 模拟ID
     */
    @Transactional
    public void deleteSimulation(Long simulationId) {
        // 1. 删除坐席汇总统计
        simulationAgentSummaryMapper.delete(
                new QueryWrapper<SimulationAgentSummary>().eq("simulation_id", simulationId)
        );
        // 2. 删除坐席时间线
        agentTimelineMapper.delete(
                new QueryWrapper<AgentTimeline>().eq("simulation_id", simulationId)
        );
        // 3. 删除轮次快照
        simulationRoundMapper.delete(
                new QueryWrapper<SimulationRound>().eq("simulation_id", simulationId)
        );
        // 4. 删除模拟记录
        simulationMapper.deleteById(simulationId);
        log.info("[SimulationService] 删除模拟记录完成, id={}", simulationId);
    }

    /**
     * 查询模拟列表。
     */
    public List<SimulationVO> listSimulations() {
        List<Simulation> list = simulationMapper.selectList(
                new QueryWrapper<Simulation>().orderByDesc("started_at")
        );
        return list.stream().map(this::toVO).collect(Collectors.toList());
    }

    private SimulationVO toVO(Simulation sim) {
        SimulationVO vo = new SimulationVO();
        vo.setId(sim.getId());
        vo.setBatchId(sim.getBatchId());
        vo.setName(sim.getName());
        vo.setStatus(sim.getStatus());

        // 如果已完成，使用已计算的繁忙率；如果运行中，实时计算当前繁忙率
        if (sim.getAgentBusyRate() != null) {
            vo.setAgentBusyRate(sim.getAgentBusyRate());
        } else if (sim.getStatus() != null && sim.getStatus() == 0) {
            AgentSummaryVO summary = getAgentSummary(sim.getId());
            if (summary != null && summary.getBusyRate() != null) {
                vo.setAgentBusyRate(summary.getBusyRate().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
            }
        }

        vo.setStartedAt(sim.getStartedAt());
        vo.setEndedAt(sim.getEndedAt());
        // 总轮数从 result_json 中解析，或者查询 round 表
        Long totalRounds = simulationRoundMapper.selectCount(
                new QueryWrapper<SimulationRound>().eq("simulation_id", sim.getId())
        );
        vo.setTotalRounds(totalRounds.intValue());
        return vo;
    }

    /**
     * 查询某次模拟的全部轮次数据。
     */
    public List<RoundSnapshotVO> getRounds(Long simulationId) {
        List<SimulationRound> list = simulationRoundMapper.selectList(
                new QueryWrapper<SimulationRound>()
                        .eq("simulation_id", simulationId)
                        .orderByAsc("round_idx")
        );
        return list.stream().map(this::toRoundVO).collect(Collectors.toList());
    }

    private RoundSnapshotVO toRoundVO(SimulationRound r) {
        RoundSnapshotVO vo = new RoundSnapshotVO();
        vo.setRoundIdx(r.getRoundIdx());
        vo.setSimulatedTime(r.getSimulatedTime());
        vo.setTargetConcurrency(r.getTargetConcurrency());
        vo.setCurrentConcurrency(r.getCurrentConcurrency());
        vo.setDialing(r.getDialing());
        vo.setRinging(r.getRinging());
        vo.setRobot(r.getRobot());
        vo.setQueuing(r.getQueuing());
        vo.setTalking(r.getTalking());
        vo.setFreeAgents(r.getFreeAgents());
        vo.setBusyAgents(r.getBusyAgents());
        vo.setWindowEnded(r.getWindowEnded());
        vo.setWindowConnect(r.getWindowConnect());
        vo.setWindowTransfer(r.getWindowTransfer());
        vo.setWindowSuccess(r.getWindowSuccess());
        vo.setAvgRingTime(r.getAvgRingTime());
        vo.setAvgRobotTime(r.getAvgRobotTime());
        vo.setDecisionLog(r.getDecisionLog());
        return vo;
    }

    /**
     * 查询坐席时间线。
     */
    public List<AgentTimelineVO> getAgentTimeline(Long simulationId) {
        List<AgentTimeline> list = agentTimelineMapper.selectList(
                new QueryWrapper<AgentTimeline>()
                        .eq("simulation_id", simulationId)
                        .orderByAsc("agent_id")
                        .orderByAsc("start_time")
        );
        return list.stream().map(this::toTimelineVO).collect(Collectors.toList());
    }

    private AgentTimelineVO toTimelineVO(AgentTimeline t) {
        AgentTimelineVO vo = new AgentTimelineVO();
        vo.setAgentId(t.getAgentId());
        vo.setState(t.getState());
        vo.setStartTime(t.getStartTime());
        vo.setEndTime(t.getEndTime());
        vo.setCustomerBatchIndex(t.getCustomerBatchIndex());
        vo.setCustomerState(t.getCustomerState());
        return vo;
    }

    /**
     * 查询坐席汇总统计。优先读预计算表，无数据则 fallback 实时计算。
     */
    public AgentSummaryVO getAgentSummary(Long simulationId) {
        Simulation sim = simulationMapper.selectById(simulationId);
        if (sim == null) return null;

        // 解析 param_json 获取坐席总数
        int totalAgents = 0;
        long durationSec = 0;
        try {
            Map<String, Object> params = objectMapper.readValue(sim.getParamJson(), Map.class);
            Object agents = params.get("agents");
            if (agents instanceof Number) {
                totalAgents = ((Number) agents).intValue();
            }
        } catch (Exception ignored) {}

        // 查询模拟时长
        List<SimulationRound> rounds = simulationRoundMapper.selectList(
                new QueryWrapper<SimulationRound>()
                        .eq("simulation_id", simulationId)
                        .orderByAsc("round_idx")
                        .last("limit 1")
        );
        List<SimulationRound> lastRounds = simulationRoundMapper.selectList(
                new QueryWrapper<SimulationRound>()
                        .eq("simulation_id", simulationId)
                        .orderByDesc("round_idx")
                        .last("limit 1")
        );
        if (!rounds.isEmpty() && !lastRounds.isEmpty()) {
            durationSec = java.time.Duration.between(
                    rounds.get(0).getSimulatedTime(),
                    lastRounds.get(0).getSimulatedTime()
            ).getSeconds();
        }
        if (durationSec <= 0) {
            if (sim.getStartedAt() != null && sim.getEndedAt() != null) {
                durationSec = java.time.Duration.between(sim.getStartedAt(), sim.getEndedAt()).getSeconds();
            } else if (sim.getStartedAt() != null) {
                durationSec = java.time.Duration.between(sim.getStartedAt(), LocalDateTime.now()).getSeconds();
            }
        }

        // 尝试从预计算汇总表读取
        List<SimulationAgentSummary> summaries = simulationAgentSummaryMapper.selectBySimulationId(simulationId);
        if (!summaries.isEmpty()) {
            return buildSummaryFromPrecomputed(summaries, totalAgents, durationSec);
        }

        // Fallback：实时计算（兼容旧数据）
        return calculateSummaryRealtime(simulationId, totalAgents, durationSec);
    }

    private AgentSummaryVO buildSummaryFromPrecomputed(List<SimulationAgentSummary> summaries, int totalAgents, long durationSec) {
        AgentSummaryVO summary = new AgentSummaryVO();
        summary.setTotalAgents(totalAgents);
        summary.setSimulationDurationSec(durationSec);

        SimulationAgentSummary overall = null;
        List<AgentSummaryVO.AgentStatVO> agentList = new ArrayList<>();

        for (SimulationAgentSummary s : summaries) {
            if (s.getAgentId() == null) {
                overall = s;
                continue;
            }
            AgentSummaryVO.AgentStatVO vo = new AgentSummaryVO.AgentStatVO();
            vo.setAgentId(s.getAgentId());
            vo.setTotalBusySec(s.getTotalBusySec());
            vo.setMaxBusySec(s.getMaxBusySec());
            vo.setMinBusySec(s.getMinBusySec());
            vo.setAvgBusySec(s.getAvgBusySec());
            vo.setTotalFreeSec(s.getTotalFreeSec());
            vo.setMaxFreeSec(s.getMaxFreeSec());
            vo.setMinFreeSec(s.getMinFreeSec());
            vo.setAvgFreeSec(s.getAvgFreeSec());
            vo.setBusyRate(s.getBusyRate());
            agentList.add(vo);
        }

        summary.setAgents(agentList);

        if (overall != null) {
            summary.setTotalBusySec(overall.getTotalBusySec());
            summary.setMaxBusySec(overall.getMaxBusySec());
            summary.setMinBusySec(overall.getMinBusySec());
            summary.setAvgBusySec(overall.getAvgBusySec());
            summary.setTotalFreeSec(overall.getTotalFreeSec());
            summary.setMaxFreeSec(overall.getMaxFreeSec());
            summary.setMinFreeSec(overall.getMinFreeSec());
            summary.setAvgFreeSec(overall.getAvgFreeSec());
            summary.setBusyRate(overall.getBusyRate());
        }

        return summary;
    }

    private AgentSummaryVO calculateSummaryRealtime(Long simulationId, int totalAgents, long durationSec) {
        List<Map<String, Object>> stats = agentTimelineMapper.selectAgentBusyStats(simulationId);
        AgentSummaryVO summary = new AgentSummaryVO();
        summary.setTotalAgents(totalAgents);
        summary.setSimulationDurationSec(durationSec);

        List<AgentSummaryVO.AgentStatVO> agentList = new ArrayList<>();
        long totalBusySec = 0;
        for (Map<String, Object> stat : stats) {
            AgentSummaryVO.AgentStatVO vo = new AgentSummaryVO.AgentStatVO();
            vo.setAgentId(((Number) stat.get("agent_id")).intValue());
            Number busySec = (Number) stat.get("busy_seconds");
            long bs = busySec != null ? busySec.longValue() : 0L;
            vo.setTotalBusySec(BigDecimal.valueOf(bs));
            totalBusySec += bs;
            if (durationSec > 0) {
                vo.setBusyRate(BigDecimal.valueOf(bs)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(durationSec), 2, RoundingMode.HALF_UP));
            } else {
                vo.setBusyRate(BigDecimal.ZERO);
            }
            agentList.add(vo);
        }
        summary.setAgents(agentList);

        if (totalAgents > 0 && durationSec > 0) {
            BigDecimal overallRate = BigDecimal.valueOf(totalBusySec)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf((long) totalAgents * durationSec), 2, RoundingMode.HALF_UP);
            summary.setBusyRate(overallRate);
        } else {
            summary.setBusyRate(BigDecimal.ZERO);
        }

        return summary;
    }

    private BigDecimal calculateOverallBusyRate(Long simulationId) {
        AgentSummaryVO summary = getAgentSummary(simulationId);
        if (summary == null || summary.getBusyRate() == null) return null;
        // busyRate 是百分比，转回 0-1
        return summary.getBusyRate().divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }

    /**
     * 预计算坐席汇总统计并写入 simulation_agent_summary。
     */
    private void buildAgentSummary(Long simulationId) {
        Simulation sim = simulationMapper.selectById(simulationId);
        if (sim == null) return;

        // 获取模拟结束时间（用于补齐未结束的记录）
        LocalDateTime endTime = sim.getEndedAt() != null ? sim.getEndedAt() : LocalDateTime.now();

        // 查询该模拟的所有时间线记录
        List<AgentTimeline> timelines = agentTimelineMapper.selectList(
                new QueryWrapper<AgentTimeline>()
                        .eq("simulation_id", simulationId)
                        .orderByAsc("agent_id")
                        .orderByAsc("start_time")
        );

        // 按 agent_id 分组
        Map<Integer, List<AgentTimeline>> agentMap = timelines.stream()
                .collect(Collectors.groupingBy(AgentTimeline::getAgentId));

        // 解析参数获取 durationSec 和 totalAgents
        int totalAgents = 0;
        long durationSec = 0;
        try {
            Map<String, Object> params = objectMapper.readValue(sim.getParamJson(), Map.class);
            Object agents = params.get("agents");
            if (agents instanceof Number) {
                totalAgents = ((Number) agents).intValue();
            }
        } catch (Exception ignored) {}

        List<SimulationRound> rounds = simulationRoundMapper.selectList(
                new QueryWrapper<SimulationRound>()
                        .eq("simulation_id", simulationId)
                        .orderByAsc("round_idx")
                        .last("limit 1")
        );
        List<SimulationRound> lastRounds = simulationRoundMapper.selectList(
                new QueryWrapper<SimulationRound>()
                        .eq("simulation_id", simulationId)
                        .orderByDesc("round_idx")
                        .last("limit 1")
        );
        if (!rounds.isEmpty() && !lastRounds.isEmpty()) {
            durationSec = java.time.Duration.between(
                    rounds.get(0).getSimulatedTime(),
                    lastRounds.get(0).getSimulatedTime()
            ).getSeconds();
        }
        if (durationSec <= 0 && sim.getStartedAt() != null && sim.getEndedAt() != null) {
            durationSec = java.time.Duration.between(sim.getStartedAt(), sim.getEndedAt()).getSeconds();
        }

        // 先清空旧汇总数据（防止重复）
        simulationAgentSummaryMapper.delete(
                new QueryWrapper<SimulationAgentSummary>().eq("simulation_id", simulationId)
        );

        BigDecimal totalBusySecAll = BigDecimal.ZERO;
        BigDecimal totalFreeSecAll = BigDecimal.ZERO;
        BigDecimal maxBusySecAll = BigDecimal.ZERO;
        BigDecimal minBusySecAll = null;
        BigDecimal maxFreeSecAll = BigDecimal.ZERO;
        BigDecimal minFreeSecAll = null;
        int busyCountAll = 0;
        int freeCountAll = 0;

        for (Map.Entry<Integer, List<AgentTimeline>> entry : agentMap.entrySet()) {
            Integer agentId = entry.getKey();
            List<AgentTimeline> list = entry.getValue();

            BigDecimal totalBusy = BigDecimal.ZERO;
            BigDecimal maxBusy = BigDecimal.ZERO;
            BigDecimal minBusy = null;
            int busyCount = 0;

            BigDecimal totalFree = BigDecimal.ZERO;
            BigDecimal maxFree = BigDecimal.ZERO;
            BigDecimal minFree = null;
            int freeCount = 0;

            for (AgentTimeline t : list) {
                long sec = java.time.Duration.between(
                        t.getStartTime(),
                        t.getEndTime() != null ? t.getEndTime() : endTime
                ).getSeconds();
                if (sec < 0) sec = 0;
                BigDecimal secBd = BigDecimal.valueOf(sec);

                if (t.getState() != null && t.getState() == 1) {
                    totalBusy = totalBusy.add(secBd);
                    if (secBd.compareTo(maxBusy) > 0) maxBusy = secBd;
                    if (minBusy == null || secBd.compareTo(minBusy) < 0) minBusy = secBd;
                    busyCount++;
                } else {
                    totalFree = totalFree.add(secBd);
                    if (secBd.compareTo(maxFree) > 0) maxFree = secBd;
                    if (minFree == null || secBd.compareTo(minFree) < 0) minFree = secBd;
                    freeCount++;
                }
            }

            BigDecimal avgBusy = busyCount > 0
                    ? totalBusy.divide(BigDecimal.valueOf(busyCount), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            BigDecimal avgFree = freeCount > 0
                    ? totalFree.divide(BigDecimal.valueOf(freeCount), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            BigDecimal rate = BigDecimal.ZERO;
            if (durationSec > 0) {
                rate = totalBusy.multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(durationSec), 2, RoundingMode.HALF_UP);
            }

            SimulationAgentSummary sas = new SimulationAgentSummary();
            sas.setSimulationId(simulationId);
            sas.setAgentId(agentId);
            sas.setTotalBusySec(totalBusy.setScale(2, RoundingMode.HALF_UP));
            sas.setMaxBusySec(maxBusy.setScale(2, RoundingMode.HALF_UP));
            sas.setMinBusySec(minBusy != null ? minBusy.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO);
            sas.setAvgBusySec(avgBusy);
            sas.setTotalFreeSec(totalFree.setScale(2, RoundingMode.HALF_UP));
            sas.setMaxFreeSec(maxFree.setScale(2, RoundingMode.HALF_UP));
            sas.setMinFreeSec(minFree != null ? minFree.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO);
            sas.setAvgFreeSec(avgFree);
            sas.setBusyRate(rate);
            simulationAgentSummaryMapper.insert(sas);

            totalBusySecAll = totalBusySecAll.add(totalBusy);
            totalFreeSecAll = totalFreeSecAll.add(totalFree);
            if (maxBusy.compareTo(maxBusySecAll) > 0) maxBusySecAll = maxBusy;
            if (minBusySecAll == null || (minBusy != null && minBusy.compareTo(minBusySecAll) < 0)) minBusySecAll = minBusy;
            if (maxFree.compareTo(maxFreeSecAll) > 0) maxFreeSecAll = maxFree;
            if (minFreeSecAll == null || (minFree != null && minFree.compareTo(minFreeSecAll) < 0)) minFreeSecAll = minFree;
            busyCountAll += busyCount;
            freeCountAll += freeCount;
        }

        // 插入整体汇总
        SimulationAgentSummary overall = new SimulationAgentSummary();
        overall.setSimulationId(simulationId);
        overall.setAgentId(null);
        overall.setTotalBusySec(totalBusySecAll.setScale(2, RoundingMode.HALF_UP));
        overall.setMaxBusySec(maxBusySecAll.setScale(2, RoundingMode.HALF_UP));
        overall.setMinBusySec(minBusySecAll != null ? minBusySecAll.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO);
        overall.setAvgBusySec(busyCountAll > 0
                ? totalBusySecAll.divide(BigDecimal.valueOf(busyCountAll), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO);
        overall.setTotalFreeSec(totalFreeSecAll.setScale(2, RoundingMode.HALF_UP));
        overall.setMaxFreeSec(maxFreeSecAll.setScale(2, RoundingMode.HALF_UP));
        overall.setMinFreeSec(minFreeSecAll != null ? minFreeSecAll.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO);
        overall.setAvgFreeSec(freeCountAll > 0
                ? totalFreeSecAll.divide(BigDecimal.valueOf(freeCountAll), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO);

        BigDecimal overallRate = BigDecimal.ZERO;
        if (totalAgents > 0 && durationSec > 0) {
            overallRate = totalBusySecAll.multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf((long) totalAgents * durationSec), 2, RoundingMode.HALF_UP);
        }
        overall.setBusyRate(overallRate);
        simulationAgentSummaryMapper.insert(overall);
    }
}
