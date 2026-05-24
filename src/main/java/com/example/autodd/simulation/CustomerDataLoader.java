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
 * 客户数据加载器：负责从数据库加载指定 batchId 的客户数据并转换为模拟可用的 {@link CustomerData}。
 * <p>
 * 在整个系统中的作用：
 * 作为 {@link SimulationScheduler} 的数据源入口，在模拟开始前一次性加载某个批次的全部客户记录，
 * 并将数据库实体 {@link Customer} 转换为轻量级的模拟数据对象 {@link CustomerData}。
 * 转换过程中根据客户的最终状态（{@link Customer.PhoneState}）反推出接通标志和转人工标志，
 * 供 {@link CustomerSimulationTask} 在模拟过程中判断各阶段是否继续流转。
 * <p>
 * 数据转换规则：
 * <ul>
 *   <li>ringHangup → connectFlag=false, transferFlag=false（未接通）</li>
 *   <li>robotHangup → connectFlag=true, transferFlag=false（接通但未转人工）</li>
 *   <li>talkHangup → connectFlag=true, transferFlag=true（接通且转人工成功）</li>
 *   <li>其他非结束状态记录被跳过</li>
 * </ul>
 */
@Slf4j
@Component
public class CustomerDataLoader {

    @Resource
    private CustomerMapper customerMapper;

    /**
     * 根据 batchId 加载客户数据。
     * <p>
     * 从数据库中查询指定批次的客户记录，按 beginTime 升序排序，
     * 并将有效记录转换为 {@link CustomerData} 列表返回。
     * 若批次不存在或无数据，则返回空列表。
     *
     * @param batchId 批次 ID，对应数据库 customer 表中的 batch_id 字段
     * @return 排序后的 CustomerData 列表（按 beginTime 升序）；无数据时返回空列表，不会返回 null
     */
    public List<CustomerData> loadBatchData(long batchId) {
        // 使用 MyBatis-Plus 查询指定批次，并按拨打开始时间升序排列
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
            // 这两个标志决定了 CustomerSimulationTask 在振铃阶段和机器人阶段后是否继续流转
            switch (c.getState()) {
                case ringHangup:
                    // 振铃挂断：未接通，未转人工
                    cd.setConnectFlag(false);
                    cd.setTransferFlag(false);
                    break;
                case robotHangup:
                    // 机器人挂断：已接通，但未触发转人工
                    cd.setConnectFlag(true);
                    cd.setTransferFlag(false);
                    break;
                case talkHangup:
                    // 通话挂断：已接通，且触发转人工并成功通话
                    cd.setConnectFlag(true);
                    cd.setTransferFlag(true);
                    break;
                default:
                    // 跳过非结束状态（如 dialing、ringing 等中间状态不应出现在历史数据中）
                    continue;
            }
            result.add(cd);
        }

        log.info("[CustomerDataLoader] 加载批次数据完成, batchId={}, 数量={}", batchId, result.size());
        return result;
    }
}
