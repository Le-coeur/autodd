package com.example.autodd.simulation;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.autodd.config.CustomerConfig;
import com.example.autodd.mapper.CustomerMapper;
import com.example.autodd.test.Customer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 客户数据加载器：负责从数据库加载指定 batchId 的客户数据并转换为模拟可用的 CustomerData。
 */
@Slf4j
@Component
public class CustomerDataLoader {

    @Resource
    private CustomerMapper customerMapper;

    /**
     * 根据 batchId 加载客户数据。
     *
     * @param batchId 批次 ID
     * @return 排序后的 CustomerData 列表（按 beginTime 升序）
     */
    public List<CustomerData> loadBatchData(long batchId) {
        List<Customer> customers = customerMapper.selectList(
                new QueryWrapper<Customer>()
                        .eq("batch_id", batchId)
                        .orderByAsc("begin_time")
        );

        if (customers == null || customers.isEmpty()) {
            log.warn("[CustomerDataLoader] 批次无数据, batchId={}", batchId);
            return Collections.emptyList();
        }

        List<CustomerData> result = new ArrayList<>();
        for (Customer c : customers) {
            CustomerData cd = new CustomerData();
            cd.setBeginTime(c.getBeginTime());
            cd.setRingTime(c.getRingTime());
            cd.setRobotTime(c.getRobotTime());
            cd.setQueueTime(c.getQueueTime());
            cd.setTalkTime(c.getTalkTime());

            // 根据最终状态反推 connectFlag / transferFlag
            switch (c.getState()) {
                case ringHangup:
                    cd.setConnectFlag(false);
                    cd.setTransferFlag(false);
                    break;
                case robotHangup:
                    cd.setConnectFlag(true);
                    cd.setTransferFlag(false);
                    break;
                case talkHangup:
                    cd.setConnectFlag(true);
                    cd.setTransferFlag(true);
                    break;
                default:
                    // 跳过非结束状态
                    continue;
            }
            result.add(cd);
        }

        log.info("[CustomerDataLoader] 加载批次数据完成, batchId={}, 数量={}", batchId, result.size());
        return result;
    }
}
