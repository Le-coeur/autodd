package com.example.autodd.api;

import com.example.autodd.common.ApiResult;
import com.example.autodd.config.TaskConfig;
import com.example.autodd.dto.RoundSnapshot;
import com.example.autodd.result.CalculateResult;
import com.example.autodd.simulation.SimulationScheduler;
import com.example.autodd.dto.AdjustConcurrencyRequest;
import com.example.autodd.service.SimulationDataCollector;
import com.example.autodd.service.SimulationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.validation.Valid;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 并发调度计算 API，采用 SSE 流式返回每轮模拟结果。
 * <p>
 * 升级后的 SSE 数据包含：
 * <ul>
 *   <li>目标并发、当前并发；</li>
 *   <li>实时状态（振铃中、机器人中、排队中、通话中、空闲坐席、繁忙坐席）；</li>
 *   <li>窗口统计指标（接通数、转人工数、成功率、平均时长）；</li>
 *   <li>决策日志。</li>
 * </ul>
 * 同时每次模拟会生成 simulation_id 并持久化到数据库，支持后续回溯分析。
 */
@Slf4j
@RestController
@RequestMapping("/api/calculate")
public class CalculateAPI {

    @Autowired
    private SimulationScheduler simulationScheduler;

    @Autowired
    private SimulationService simulationService;

    @Autowired
    private SimulationDataCollector simulationDataCollector;

    @PostMapping("/adjust")
    public SseEmitter adjustConcurrency(@Valid @RequestBody AdjustConcurrencyRequest request) {
        // 10 分钟超时，足够覆盖长周期模拟
        SseEmitter emitter = new SseEmitter(600_000L);

        TaskConfig tc = new TaskConfig();
        tc.setMinConcurrency(request.getMinConcurrency());
        tc.setMaxConcurrencyCap(request.getMaxConcurrencyCap());
        tc.setInitConcurrency(request.getInitConcurrency());
        tc.setControlPeriodSec(request.getControlPeriodSec());
        tc.setStatWindowSec(request.getStatWindowSec());
        tc.setAgents(request.getAgents());
        tc.setReserveAgents(request.getReserveAgents());
        tc.setAlpha(request.getAlpha());
        tc.setK(request.getK());
        tc.setRounds(request.getRounds());
        tc.setBeforeConcurrency(request.getInitConcurrency());
        tc.setBatchId(request.getBatchId());

        // 创建模拟记录
        Map<String, Object> paramMap = new LinkedHashMap<>();
        paramMap.put("minConcurrency", tc.getMinConcurrency());
        paramMap.put("maxConcurrencyCap", tc.getMaxConcurrencyCap());
        paramMap.put("initConcurrency", tc.getInitConcurrency());
        paramMap.put("controlPeriodSec", tc.getControlPeriodSec());
        paramMap.put("statWindowSec", tc.getStatWindowSec());
        paramMap.put("agents", tc.getAgents());
        paramMap.put("reserveAgents", tc.getReserveAgents());
        paramMap.put("alpha", tc.getAlpha());
        paramMap.put("k", tc.getK());
        paramMap.put("rounds", tc.getRounds());
        paramMap.put("batchId", tc.getBatchId());

        Long simulationId = simulationService.createSimulation(tc.getBatchId(), null, paramMap);

        log.info("[CalculateAPI] 收到 /adjust SSE 请求，batchId={}, simulationId={}", request.getBatchId(), simulationId);

        Long finalSimulationId = simulationId;
        CompletableFuture.runAsync(() -> {
            try {
                CalculateResult cr = simulationScheduler.adjustConcurrency(tc, (round, concurrency, roundLog, snapshot) -> {
                    try {
                        Map<String, Object> data = buildRoundData(round, concurrency, roundLog, snapshot, finalSimulationId);
                        emitter.send(SseEmitter.event().data(data));
                        return true;
                    } catch (IOException | IllegalStateException e) {
                        log.warn("[CalculateAPI] SSE 发送失败，客户端可能已断开", e);
                        return false;
                    }
                }, simulationDataCollector, finalSimulationId);

                // 更新模拟状态为完成（先于 SSE done 发送，确保前端刷新时数据已就绪）
                Map<String, Object> resultMap = new HashMap<>();
                resultMap.put("rounds", cr.getRounds());
                resultMap.put("result", cr.getResult());
                simulationService.finishSimulation(finalSimulationId, resultMap, 1);

                // 发送完成标记
                Map<String, Object> done = new HashMap<>();
                done.put("done", true);
                done.put("simulationId", finalSimulationId);
                done.put("result", cr.getResult());
                emitter.send(SseEmitter.event().data(done));
                emitter.complete();

                log.info("[CalculateAPI] /adjust SSE 完成，批次={}, simulationId={}, 总轮数={}",
                        tc.getBatchId(), finalSimulationId, cr.getRounds());
            } catch (Exception e) {
                log.error("[CalculateAPI] /adjust SSE 异常", e);
                simulationService.finishSimulation(finalSimulationId, new HashMap<>(), 2);
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    /**
     * 构建 SSE 推送的轮次数据，包含丰富的状态信息供前端图表使用。
     */
    private Map<String, Object> buildRoundData(int round, int concurrency, String roundLog,
                                                RoundSnapshot snapshot, Long simulationId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("simulationId", simulationId);
        data.put("round", round);
        data.put("concurrency", concurrency);
        data.put("simulatedTime", snapshot.getSimulatedTime() != null ? snapshot.getSimulatedTime().toString() : null);

        Map<String, Object> states = new LinkedHashMap<>();
        states.put("dialing", snapshot.getDialing());
        states.put("ringing", snapshot.getRinging());
        states.put("robot", snapshot.getRobot());
        states.put("queuing", snapshot.getQueuing());
        states.put("talking", snapshot.getTalking());
        data.put("states", states);

        Map<String, Object> agents = new LinkedHashMap<>();
        agents.put("free", snapshot.getFreeAgents());
        agents.put("busy", snapshot.getBusyAgents());
        data.put("agents", agents);

        Map<String, Object> window = new LinkedHashMap<>();
        window.put("ended", snapshot.getWindowEnded());
        window.put("connect", snapshot.getWindowConnect());
        window.put("transfer", snapshot.getWindowTransfer());
        window.put("success", snapshot.getWindowSuccess());
        window.put("avgRingTime", snapshot.getAvgRingTime());
        window.put("avgRobotTime", snapshot.getAvgRobotTime());
        data.put("window", window);

        data.put("log", roundLog);
        return data;
    }
}
