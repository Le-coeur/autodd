package com.example.autodd.api;

import com.example.autodd.common.ApiResult;
import com.example.autodd.config.CustomerConfig;
import com.example.autodd.dto.GenerateBatchRequest;
import com.example.autodd.dto.GenerateBatchResponse;
import com.example.autodd.mapper.BatchMapper;
import com.example.autodd.test.Batch;
import com.example.autodd.util.CreateNewCustomer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.time.Instant;
import java.util.Date;
import java.util.List;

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
//        cc.setBatchId(batchId);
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

        Batch batch = new Batch();
        batch.setBatchId(batchId);
        batch.setBatchName(request.getBatchName());
        batch.setCount(request.getCount());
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
}
