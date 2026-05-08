package com.example.autodd.api;

import com.example.autodd.control.OutboundConcurrencyController;
import com.example.autodd.control.OutboundConcurrencyController.RealTimeData;
import com.example.autodd.control.OutboundConcurrencyController.WindowStats;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/concurrency")
public class ConcurrencyControllerAPI {

    @PostMapping("/adjust")
    public Map<String, Object> adjustConcurrency(@RequestBody Map<String, Object> request) {
        // Parse RealTimeData
        RealTimeData rt = new RealTimeData(
                ((Number) request.getOrDefault("freeAgents", 0)).intValue(),
                ((Number) request.getOrDefault("transferQueue", 0)).intValue(),
                ((Number) request.getOrDefault("currentConcurrency", 0)).intValue()
        );

        // Parse WindowStats
        WindowStats st = new WindowStats(
                ((Number) request.getOrDefault("dialCount", 0)).intValue(),
                ((Number) request.getOrDefault("connectCount", 0)).intValue(),
                ((Number) request.getOrDefault("transferCount", 0)).intValue(),
                ((Number) request.getOrDefault("transferSuccessCount", 0)).intValue(),
                ((Number) request.getOrDefault("avgRingTime", 0.0)).doubleValue(),
                ((Number) request.getOrDefault("avgRobotTime", 0.0)).doubleValue()
        );

        // Call adjustConcurrency and capture logs
        OutboundConcurrencyController.AdjustmentResult ar = OutboundConcurrencyController.adjustConcurrency(rt, st);
        Map<String, Object> response = new HashMap<>();
        response.put("result", ar.result);
        response.put("logs", ar.logs);

        return response;
    }

    @GetMapping("/config")
    public Map<String, Object> getConfig() {
        return OutboundConcurrencyController.getConfig();
    }

    @PostMapping("/config")
    public Map<String, Object> setConfig(@RequestBody Map<String, Object> request) {
        OutboundConcurrencyController.setConfig(request);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        return response;
    }
}