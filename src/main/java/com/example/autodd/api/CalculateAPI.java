package com.example.autodd.api;

import com.example.autodd.config.CustomerConfig;
import com.example.autodd.config.TaskConfig;
import com.example.autodd.simulation.SimulationScheduler;
import com.example.autodd.dto.AdjustConcurrencyRequest;
import com.example.autodd.result.CalculateResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.validation.Valid;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 并发调度计算 API，采用 SSE 流式返回每轮模拟结果。
 */
@Slf4j
@RestController
@RequestMapping("/api/calculate")
public class CalculateAPI {

    @Autowired
    private SimulationScheduler simulationScheduler;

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

        log.info("[CalculateAPI] 收到 /adjust SSE 请求，batchId={}", request.getBatchId());

        CompletableFuture.runAsync(() -> {
            try {
                CalculateResult cr = simulationScheduler.adjustConcurrency(tc, (round, concurrency, roundLog) -> {
                    try {
                        Map<String, Object> data = new HashMap<>();
                        data.put("round", round);
                        data.put("concurrency", concurrency);
                        data.put("log", roundLog);
                        emitter.send(SseEmitter.event().data(data));
                        return true;
                    } catch (IOException | IllegalStateException e) {
                        log.warn("[CalculateAPI] SSE 发送失败，客户端可能已断开", e);
                        return false;
                    }
                });

                // 发送完成标记
                Map<String, Object> done = new HashMap<>();
                done.put("done", true);
                done.put("result", cr.getResult());
                emitter.send(SseEmitter.event().data(done));
                emitter.complete();

                log.info("[CalculateAPI] /adjust SSE 完成，批次={}, 总轮数={}", tc.getBatchId(), cr.getRounds());
            } catch (Exception e) {
                log.error("[CalculateAPI] /adjust SSE 异常", e);
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }
}
