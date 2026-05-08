package com.example.autodd.api;

import com.example.autodd.config.CustomerConfig;
import com.example.autodd.config.TaskConfig;
import com.example.autodd.control.CalculateController;
import com.example.autodd.result.CalculateResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/calculate")
public class CalculateAPI {
    @Autowired
    private CalculateController calculateController;

    @PostMapping("/adjust")
    public Map<String, Object> adjustConcurrency(@RequestBody Map<String, Object> request) {

        TaskConfig tc = new TaskConfig();
        tc.setMinConcurrency(((Number) request.getOrDefault("minConcurrency", 0)).intValue());
        tc.setMaxConcurrencyCap(((Number) request.getOrDefault("maxConcurrencyCap", 0)).intValue());
        tc.setInitConcurrency(((Number) request.getOrDefault("initConcurrency", 0)).intValue());
        tc.setControlPeriodSec(((Number) request.getOrDefault("controlPeriodSec", 0)).intValue());
        tc.setStatWindowSec(((Number) request.getOrDefault("statWindowSec", 0)).intValue());
        tc.setAgents(((Number) request.getOrDefault("agents", 0)).intValue());
        tc.setReserveAgents(((Number) request.getOrDefault("reserveAgents", 0)).intValue());
        tc.setAlpha(((Number) request.getOrDefault("alpha", 0)).doubleValue());
        tc.setK(((Number) request.getOrDefault("K", 0)).doubleValue());
        tc.setColdStartThreshold(((Number) request.getOrDefault("coldStartThreshold", 0)).intValue());
        tc.setAlpha(((Number) request.getOrDefault("alpha", 0)).intValue());
        tc.setRounds(((Number) request.getOrDefault("rounds", 0)).intValue());
        tc.setBeforeConcurrency(((Number) request.getOrDefault("initConcurrency", 0)).intValue());

        long seconds = Instant.now().getEpochSecond();
        CustomerConfig cc = new CustomerConfig();
        cc.setBatchId(seconds);
        cc.setConnectRoteMin(((Number) request.getOrDefault("connectRoteMin", 0.0)).doubleValue());
        cc.setConnectRoteMax(((Number) request.getOrDefault("connectRoteMax", 0.0)).doubleValue());
        cc.setTransferRoteMin(((Number) request.getOrDefault("transferRoteMin", 0.0)).doubleValue());
        cc.setTransferRoteMax(((Number) request.getOrDefault("transferRoteMax", 0.0)).doubleValue());
        cc.setRingTimeMin(((Number) request.getOrDefault("ringTimeMin", 0.0)).doubleValue());
        cc.setRingTimeMax(((Number) request.getOrDefault("ringTimeMax", 0.0)).doubleValue());
        cc.setRobotTimeMin(((Number) request.getOrDefault("robotTimeMin", 0.0)).doubleValue());
        cc.setRobotTimeMax(((Number) request.getOrDefault("robotTimeMax", 0.0)).doubleValue());
        cc.setQueueTimeMin(((Number) request.getOrDefault("queueTimeMin", 0.0)).doubleValue());
        cc.setQueueTimeMax(((Number) request.getOrDefault("queueTimeMax", 0.0)).doubleValue());
        cc.setTalkTimeMin(((Number) request.getOrDefault("talkTimeMin", 0.0)).doubleValue());
        cc.setTalkTimeMax(((Number) request.getOrDefault("talkTimeMax", 0.0)).doubleValue());

        // 调用计算方法
        CalculateResult calculateResult = calculateController.adjustConcurrency(tc, cc);
        Map<String, Object> response = new HashMap<>();
        response.put("result", calculateResult.result);
        response.put("logs", calculateResult.logs);

        return response;
    }

//    @GetMapping("/taskConfig")
//    public TaskConfig getTaskConfig() {
//        return new TaskConfig();
//    }

//    @PostMapping("/config")
//    public TaskConfig setTaskConfig(@RequestBody TaskConfig tc) {
//        OutboundConcurrencyController.setConfig(tc);
//        Map<String, Object> response = new HashMap<>();
//        response.put("success", true);
//        return response;
//    }
}