package com.example.autodd.api;

import com.example.autodd.common.ApiResult;
import com.example.autodd.config.CustomerConfig;
import com.example.autodd.dto.BatchDetailVO;
import com.example.autodd.dto.GenerateBatchRequest;
import com.example.autodd.dto.GenerateBatchResponse;
import com.example.autodd.mapper.BatchMapper;
import com.example.autodd.test.Batch;
import com.example.autodd.util.CreateNewCustomer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户批次管理 API。
 */
@Slf4j
@RestController
@RequestMapping("/api/customer")
public class CustomerAPI {

    @Autowired
    private CreateNewCustomer createNewCustomer;

    @Autowired
    private BatchMapper batchMapper;

    @PostMapping("/generateBatch")
    public ApiResult<GenerateBatchResponse> generateBatch(@Valid @RequestBody GenerateBatchRequest request) {
        log.info("[CustomerAPI] 收到 /generateBatch 请求，batchName={}，count={}", request.getBatchName(), request.getCount());

        long batchId = Instant.now().getEpochSecond();

        CustomerConfig cc = new CustomerConfig();
        cc.setBatchId(batchId);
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

        CreateNewCustomer.BatchResult result = createNewCustomer.createBatchCustomers(cc, request.getCount(), new Date());

        // 将生成参数保存为 JSON，便于后续查看批次详情
        Map<String, Object> configMap = new LinkedHashMap<>();
        configMap.put("connectRateMin", request.getConnectRoteMin());
        configMap.put("connectRateMax", request.getConnectRoteMax());
        configMap.put("transferRateMin", request.getTransferRoteMin());
        configMap.put("transferRateMax", request.getTransferRoteMax());
        configMap.put("ringTimeMin", request.getRingTimeMin());
        configMap.put("ringTimeMax", request.getRingTimeMax());
        configMap.put("robotTimeMin", request.getRobotTimeMin());
        configMap.put("robotTimeMax", request.getRobotTimeMax());
        configMap.put("queueTimeMin", request.getQueueTimeMin());
        configMap.put("queueTimeMax", request.getQueueTimeMax());
        configMap.put("talkTimeMin", request.getTalkTimeMin());
        configMap.put("talkTimeMax", request.getTalkTimeMax());

        Batch batch = new Batch();
        batch.setBatchId(batchId);
        batch.setBatchName(request.getBatchName());
        batch.setCount(request.getCount());
        batch.setRingHangupCount(result.getRingHangupCount());
        batch.setRobotHangupCount(result.getRobotHangupCount());
        batch.setTalkHangupCount(result.getTalkHangupCount());
        try {
            batch.setConfigJson(new ObjectMapper().writeValueAsString(configMap));
        } catch (JsonProcessingException e) {
            batch.setConfigJson("{}");
        }
        batch.setCreatedAt(new Date());
        batchMapper.insert(batch);

        GenerateBatchResponse response = new GenerateBatchResponse();
        response.setBatchId(batchId);
        response.setBatchName(request.getBatchName());
        response.setCount(request.getCount());
        response.setRingHangupCount(result.getRingHangupCount());
        response.setRobotHangupCount(result.getRobotHangupCount());
        response.setTalkHangupCount(result.getTalkHangupCount());

        log.info("[CustomerAPI] /generateBatch 完成，batchId={}，total={}，ringHangup={}，robotHangup={}，talkHangup={}",
                batchId, request.getCount(), result.getRingHangupCount(), result.getRobotHangupCount(), result.getTalkHangupCount());

        return ApiResult.success(response);
    }

    @GetMapping("/batches")
    public ApiResult<List<Batch>> listBatches() {
        log.info("[CustomerAPI] 收到 /batches 请求");
        List<Batch> list = batchMapper.selectList(null);
        log.info("[CustomerAPI] /batches 响应，共 {} 条", list.size());
        return ApiResult.success(list);
    }

    @GetMapping("/batch/{batchId}")
    public ApiResult<BatchDetailVO> getBatchDetail(@PathVariable Long batchId) {
        log.info("[CustomerAPI] 收到 /batch/{} 详情请求", batchId);
        Batch batch = batchMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Batch>()
                        .eq("batch_id", batchId)
        );
        if (batch == null) {
            return ApiResult.error(com.example.autodd.common.ResultCode.PARAM_ERROR, "批次不存在");
        }

        BatchDetailVO vo = new BatchDetailVO();
        vo.setBatchId(batch.getBatchId());
        vo.setBatchName(batch.getBatchName());
        vo.setCount(batch.getCount());
        vo.setRingHangupCount(batch.getRingHangupCount());
        vo.setRobotHangupCount(batch.getRobotHangupCount());
        vo.setTalkHangupCount(batch.getTalkHangupCount());

        if (batch.getConfigJson() != null && !batch.getConfigJson().isEmpty()) {
            try {
                Map<String, Object> config = new ObjectMapper().readValue(batch.getConfigJson(), Map.class);
                vo.setConnectRateMin(parseDouble(config.get("connectRateMin")));
                vo.setConnectRateMax(parseDouble(config.get("connectRateMax")));
                vo.setTransferRateMin(parseDouble(config.get("transferRateMin")));
                vo.setTransferRateMax(parseDouble(config.get("transferRateMax")));
                vo.setRingTimeMin(parseDouble(config.get("ringTimeMin")));
                vo.setRingTimeMax(parseDouble(config.get("ringTimeMax")));
                vo.setRobotTimeMin(parseDouble(config.get("robotTimeMin")));
                vo.setRobotTimeMax(parseDouble(config.get("robotTimeMax")));
                vo.setQueueTimeMin(parseDouble(config.get("queueTimeMin")));
                vo.setQueueTimeMax(parseDouble(config.get("queueTimeMax")));
                vo.setTalkTimeMin(parseDouble(config.get("talkTimeMin")));
                vo.setTalkTimeMax(parseDouble(config.get("talkTimeMax")));
            } catch (Exception e) {
                log.warn("[CustomerAPI] 解析批次配置JSON失败, batchId={}", batchId, e);
            }
        }

        return ApiResult.success(vo);
    }

    private Double parseDouble(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Number) return ((Number) obj).doubleValue();
        try {
            return Double.parseDouble(obj.toString());
        } catch (Exception e) {
            return null;
        }
    }
}
