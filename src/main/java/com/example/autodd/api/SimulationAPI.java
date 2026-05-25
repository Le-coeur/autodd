package com.example.autodd.api;

import com.example.autodd.common.ApiResult;
import com.example.autodd.dto.*;
import com.example.autodd.entity.Simulation;
import com.example.autodd.service.SimulationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * 模拟结果查询 API：提供模拟列表、轮次数据、坐席时间线、繁忙率汇总、模拟详情等查询接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/simulation")
public class SimulationAPI {

    @Resource
    private SimulationService simulationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 查询模拟列表。
     */
    @GetMapping("/list")
    public ApiResult<List<SimulationVO>> list() {
        List<SimulationVO> list = simulationService.listSimulations();
        return ApiResult.success(list);
    }

    /**
     * 获取某次模拟的全部轮次数据（用于图表）。
     */
    @GetMapping("/{id}/rounds")
    public ApiResult<List<RoundSnapshotVO>> getRounds(@PathVariable Long id) {
        List<RoundSnapshotVO> rounds = simulationService.getRounds(id);
        return ApiResult.success(rounds);
    }

    /**
     * 获取坐席时间线（用于甘特图）。
     */
    @GetMapping("/{id}/agents/timeline")
    public ApiResult<List<AgentTimelineVO>> getAgentTimeline(@PathVariable Long id) {
        List<AgentTimelineVO> timeline = simulationService.getAgentTimeline(id);
        return ApiResult.success(timeline);
    }

    /**
     * 获取坐席繁忙率汇总。
     */
    @GetMapping("/{id}/agents/summary")
    public ApiResult<AgentSummaryVO> getAgentSummary(@PathVariable Long id) {
        AgentSummaryVO summary = simulationService.getAgentSummary(id);
        return ApiResult.success(summary);
    }

    /**
     * 删除模拟记录及其关联数据。
     */
    @PostMapping("/{id}/delete")
    public ApiResult<Void> deleteSimulation(@PathVariable Long id) {
        log.info("[SimulationAPI] 收到删除模拟请求, id={}", id);
        simulationService.deleteSimulation(id);
        return ApiResult.success("删除成功", null);
    }

    /**
     * 获取模拟详情（任务参数 + 批次参数）。
     */
    @GetMapping("/{id}/detail")
    public ApiResult<SimulationDetailVO> getSimulationDetail(@PathVariable Long id) {
        Simulation sim = simulationService.getSimulationById(id);
        if (sim == null) {
            return ApiResult.error(com.example.autodd.common.ResultCode.PARAM_ERROR, "模拟不存在");
        }

        SimulationDetailVO vo = new SimulationDetailVO();
        vo.setSimulationId(sim.getId());

        // 解析任务参数
        try {
            if (sim.getParamJson() != null && !sim.getParamJson().isEmpty()) {
                Map<String, Object> params = objectMapper.readValue(sim.getParamJson(), Map.class);
                vo.setMinConcurrency(parseInt(params.get("minConcurrency")));
                vo.setMaxConcurrencyCap(parseInt(params.get("maxConcurrencyCap")));
                vo.setInitConcurrency(parseInt(params.get("initConcurrency")));
                vo.setControlPeriodSec(parseInt(params.get("controlPeriodSec")));
                vo.setStatWindowSec(parseInt(params.get("statWindowSec")));
                vo.setAgents(parseInt(params.get("agents")));
                vo.setReserveAgents(parseInt(params.get("reserveAgents")));
                vo.setAlpha(parseDouble(params.get("alpha")));
                vo.setK(parseDouble(params.get("k")));
                vo.setRounds(parseInt(params.get("rounds")));
                vo.setBatchId(parseLong(params.get("batchId")));
            }
        } catch (Exception e) {
            log.warn("[SimulationAPI] 解析模拟参数JSON失败, id={}", id, e);
        }

        // 批次参数已从 param_json 中解析（createSimulation 时已合并写入）
        if (vo.getBatchId() != null) {
            BatchDetailVO batchVo = new BatchDetailVO();
            batchVo.setBatchId(vo.getBatchId());
            try {
                Map<String, Object> params = objectMapper.readValue(sim.getParamJson(), Map.class);
                @SuppressWarnings("unchecked")
                Map<String, Object> batchMap = (Map<String, Object>) params.get("batch");
                if (batchMap != null) {
                    batchVo.setBatchName(parseString(batchMap.get("batchName")));
                    batchVo.setCount(parseInt(batchMap.get("count")));
                    batchVo.setRingHangupCount(parseInt(batchMap.get("ringHangupCount")));
                    batchVo.setRobotHangupCount(parseInt(batchMap.get("robotHangupCount")));
                    batchVo.setTalkHangupCount(parseInt(batchMap.get("talkHangupCount")));
                    batchVo.setConnectRateMin(parseDouble(batchMap.get("connectRateMin")));
                    batchVo.setConnectRateMax(parseDouble(batchMap.get("connectRateMax")));
                    batchVo.setTransferRateMin(parseDouble(batchMap.get("transferRateMin")));
                    batchVo.setTransferRateMax(parseDouble(batchMap.get("transferRateMax")));
                    batchVo.setRingTimeMin(parseDouble(batchMap.get("ringTimeMin")));
                    batchVo.setRingTimeMax(parseDouble(batchMap.get("ringTimeMax")));
                    batchVo.setRobotTimeMin(parseDouble(batchMap.get("robotTimeMin")));
                    batchVo.setRobotTimeMax(parseDouble(batchMap.get("robotTimeMax")));
                    batchVo.setQueueTimeMin(parseDouble(batchMap.get("queueTimeMin")));
                    batchVo.setQueueTimeMax(parseDouble(batchMap.get("queueTimeMax")));
                    batchVo.setTalkTimeMin(parseDouble(batchMap.get("talkTimeMin")));
                    batchVo.setTalkTimeMax(parseDouble(batchMap.get("talkTimeMax")));
                }
            } catch (Exception e) {
                log.warn("[SimulationAPI] 从 param_json 解析批次参数失败, id={}", id, e);
            }
            vo.setBatch(batchVo);
        }

        return ApiResult.success(vo);
    }

    private Integer parseInt(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Number) return ((Number) obj).intValue();
        try { return Integer.parseInt(obj.toString()); } catch (Exception e) { return null; }
    }

    private Long parseLong(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Number) return ((Number) obj).longValue();
        try { return Long.parseLong(obj.toString()); } catch (Exception e) { return null; }
    }

    private Double parseDouble(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Number) return ((Number) obj).doubleValue();
        try { return Double.parseDouble(obj.toString()); } catch (Exception e) { return null; }
    }

    private String parseString(Object obj) {
        if (obj == null) return null;
        return obj.toString();
    }
}
