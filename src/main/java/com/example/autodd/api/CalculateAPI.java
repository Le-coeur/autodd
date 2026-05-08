package com.example.autodd.api;

import com.example.autodd.common.ApiResult;
import com.example.autodd.config.CustomerConfig;
import com.example.autodd.config.TaskConfig;
import com.example.autodd.control.CalculateController;
import com.example.autodd.dto.AdjustConcurrencyRequest;
import com.example.autodd.result.CalculateResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.time.Instant;

@Slf4j
@RestController
@RequestMapping("/api/calculate")
public class CalculateAPI {

    @Autowired
    private CalculateController calculateController;

    @PostMapping("/adjust")
    public ApiResult<CalculateResult> adjustConcurrency(@Valid @RequestBody AdjustConcurrencyRequest request) {
        log.info("[CalculateAPI] 收到 /adjust 请求");

        // Map DTO to TaskConfig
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

        // Map DTO to CustomerConfig
        long seconds = Instant.now().getEpochSecond();
        CustomerConfig cc = new CustomerConfig();
        if (request.getBatchId() != null) {
            cc.setBatchId(request.getBatchId());
            cc.setNewBatchId(false);
        } else {
            cc.setBatchId(seconds);
            cc.setNewBatchId(true);
        }
        cc.setConnectRoteMin(request.getConnectRoteMin());
        cc.setConnectRoteMax(request.getConnectRoteMax());
        cc.setTransferRoteMin(request.getTransferRoteMin());
        cc.setTransferRoteMax(request.getTransferRoteMax());
        cc.setRingTimeMin(request.getRingTimeMin());
        cc.setRingTimeMax(request.getRingTimeMax());
        cc.setRobotTimeMin(request.getRobotTimeMin());
        cc.setRobotTimeMax(request.getRobotTimeMax());
        cc.setQueueTimeMin(request.getQueueTimeMin());
        cc.setQueueTimeMax(request.getQueueTimeMax());
        cc.setTalkTimeMin(request.getTalkTimeMin());
        cc.setTalkTimeMax(request.getTalkTimeMax());

        // 调用计算方法
        CalculateResult calculateResult = calculateController.adjustConcurrency(tc, cc);

        log.info("[CalculateAPI] /adjust 响应完成，批次={}, 总轮数={}, 并发结果={}",
                cc.getBatchId(), calculateResult.getRounds(), calculateResult.getResult());
        // 将返回的 logs 也打印到日志系统
        int idx = 0;
        for (String roundLog : calculateResult.getLogs()) {
            for (String line : roundLog.split("\n")) {
                if (!line.trim().isEmpty()) {
                    log.info("[ResponseLog][Round{}] {}", idx, line);
                }
            }
            idx++;
        }

        return ApiResult.success(calculateResult);
    }
}
