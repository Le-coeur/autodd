package com.example.autodd.util;

import com.example.autodd.config.CustomerConfig;
import com.example.autodd.mapper.CustomerMapper;
import com.example.autodd.test.Customer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class CreateNewCustomer {
    @Resource
    private CustomerMapper customerMapper;

    /*
    * 外呼发起 → 振铃 → 接通并机器人对话 → 触发转人工 → 转人工等待 → 坐席接听 → 通话结束
    * 根据流程，客户可分为：振铃时挂断用户（未接通用户）、机器人通话挂断用户（接通但未转人工）、转人工排队挂断用户（排队中无坐席接起挂断）
    * 转人工挂断用户（人工顺利接起并正常挂断）
    * 振铃时挂断用户有振铃时间长度，其余时间无。机器人通话挂断用户有振铃时间、机器人对话时间长度，其余无。
    * 转人工排队挂断用户、转人工挂断用户有振铃时间、机器人通话时间、排队等待时间、与坐席通话时间长度
    * */
    public void createCu(CustomerConfig cc, int num, Date nowDate){
        if(num<=0){
            return ;
        }
        log.info("[CreateNewCustomer] 开始创建客户，批次={}, 数量={}, 时间={}", cc.batchId, num, nowDate);
        double value = num * RandomUtil.nextDouble(cc.connectRoteMin, cc.connectRoteMax);
        int connectNum = (int) Math.round(value);//>=0.5向上取整，已接通客户（机器人通话挂断用户、转人工排队挂断用户、转人工挂断用户）
        int ringHangupNum = num-connectNum;//振铃时挂断用户
        value = connectNum * RandomUtil.nextDouble(cc.transferRoteMin, cc.transferRoteMax);
        int transferNum = (int) Math.round(value);//>=0.5向上取整，转人工客户（包含转人工排队挂断用户、转人工挂断用户）
        int robotHangUpNum = connectNum - transferNum;//机器人通话挂断用户
        log.debug("[CreateNewCustomer] 客户拆分，振铃挂断={}, 机器人挂断={}, 转人工={}", ringHangupNum, robotHangUpNum, transferNum);
        List<Customer> customerList = new ArrayList<>();
        for(int i=0; i<ringHangupNum; ++i){//创建振铃时挂断用户
            Customer customer = new Customer();
            customer.setBatchId(cc.batchId);
            customer.setState(Customer.PhoneState.ringHangup);
            customer.setBeginTime(nowDate);//有拨打时间
            customer.setRingTime(RandomUtil.nextDouble(cc.ringTimeMin,cc.ringTimeMax));//有振铃时间
            long millisToAdd = Math.round(customer.ringTime * 1000.0);
            customer.setEndTime(new Date(nowDate.getTime() + millisToAdd));
            customerList.add(customer);
        }
        for(int i=0; i<robotHangUpNum; ++i){//机器人通话挂断用户
            Customer customer = new Customer();
            customer.setBatchId(cc.batchId);
            customer.setState(Customer.PhoneState.robotHangup);
            customer.setBeginTime(nowDate);//有拨打时间
            customer.setRingTime(RandomUtil.nextDouble(cc.ringTimeMin,cc.ringTimeMax));//有振铃时间
            customer.setRobotTime(RandomUtil.nextDouble(cc.robotTimeMin, cc.robotTimeMax));//有机器人通话时间
            double during = customer.ringTime+customer.robotTime;
            long millisToAdd = Math.round(during * 1000.0);
            customer.setEndTime(new Date(nowDate.getTime() + millisToAdd));
            customerList.add(customer);
        }

        for(int i=0; i<transferNum; ++i){//创建转人工客户
            Customer customer = new Customer();
            customer.setBatchId(cc.batchId);
            customer.setState(Customer.PhoneState.talkHangup);
            customer.setBeginTime(nowDate);//有拨打时间
            customer.setRingTime(RandomUtil.nextDouble(cc.ringTimeMin,cc.ringTimeMax));//有振铃时间
            customer.setRobotTime(RandomUtil.nextDouble(cc.robotTimeMin, cc.robotTimeMax));//有机器人通话时间
            customer.setQueueTime(RandomUtil.nextDouble(cc.queueTimeMin,cc.queueTimeMax));//有排队时间
            customer.setTalkTime(RandomUtil.nextDouble(cc.talkTimeMin, cc.talkTimeMax));//有坐席通话时间
            double during = customer.ringTime+customer.robotTime+customer.talkTime;
            long millisToAdd = Math.round(during * 1000.0);
            customer.setEndTime(new Date(nowDate.getTime() + millisToAdd));
            customerList.add(customer);
        }
        //customerList写入数据库
        if (!customerList.isEmpty()) {
            customerMapper.insertBatch(customerList);
            log.info("[CreateNewCustomer] 客户数据批量写入完成，批次={}, 写入数量={}", cc.batchId, customerList.size());
        } else {
            log.info("[CreateNewCustomer] 无客户数据需要写入，批次={}", cc.batchId);
        }
    }

    /**
     * 批量生成客户数据（用于独立批次生成）。
     * 与 createCu 的区别：
     * 1. 每个客户的 begin_time 按 1s 递增；
     * 2. 所有客户类型随机打乱后入库；
     * 3. 返回生成摘要。
     */
    public BatchResult createBatchCustomers(CustomerConfig cc, int num, Date baseDate) {
        if (num <= 0) {
            return new BatchResult(0, 0, 0, 0);
        }
        log.info("[CreateNewCustomer] 开始批量创建客户，批次={}, 数量={}, 起始时间={}", cc.batchId, num, baseDate);

        double value = num * RandomUtil.nextDouble(cc.connectRoteMin, cc.connectRoteMax);
        int connectNum = (int) Math.round(value);
        int ringHangupNum = num - connectNum;

        value = connectNum * RandomUtil.nextDouble(cc.transferRoteMin, cc.transferRoteMax);
        int transferNum = (int) Math.round(value);
        int robotHangUpNum = connectNum - transferNum;

        log.debug("[CreateNewCustomer] 批量客户拆分，振铃挂断={}, 机器人挂断={}, 转人工={}", ringHangupNum, robotHangUpNum, transferNum);

        List<Customer> customerList = new ArrayList<>();
        int idx = 0;

        for (int i = 0; i < ringHangupNum; ++i) {
            Date beginTime = new Date(baseDate.getTime() + idx * 1000L);
            Customer customer = new Customer();
            customer.setBatchId(cc.batchId);
            customer.setState(Customer.PhoneState.ringHangup);
            customer.setBeginTime(beginTime);
            customer.setRingTime(RandomUtil.nextDouble(cc.ringTimeMin, cc.ringTimeMax));
            long millisToAdd = Math.round(customer.ringTime * 1000.0);
            customer.setEndTime(new Date(beginTime.getTime() + millisToAdd));
            customerList.add(customer);
            idx++;
        }
        for (int i = 0; i < robotHangUpNum; ++i) {
            Date beginTime = new Date(baseDate.getTime() + idx * 1000L);
            Customer customer = new Customer();
            customer.setBatchId(cc.batchId);
            customer.setState(Customer.PhoneState.robotHangup);
            customer.setBeginTime(beginTime);
            customer.setRingTime(RandomUtil.nextDouble(cc.ringTimeMin, cc.ringTimeMax));
            customer.setRobotTime(RandomUtil.nextDouble(cc.robotTimeMin, cc.robotTimeMax));
            double during = customer.ringTime + customer.robotTime;
            long millisToAdd = Math.round(during * 1000.0);
            customer.setEndTime(new Date(beginTime.getTime() + millisToAdd));
            customerList.add(customer);
            idx++;
        }
        for (int i = 0; i < transferNum; ++i) {
            Date beginTime = new Date(baseDate.getTime() + idx * 1000L);
            Customer customer = new Customer();
            customer.setBatchId(cc.batchId);
            customer.setState(Customer.PhoneState.talkHangup);
            customer.setBeginTime(beginTime);
            customer.setRingTime(RandomUtil.nextDouble(cc.ringTimeMin, cc.ringTimeMax));
            customer.setRobotTime(RandomUtil.nextDouble(cc.robotTimeMin, cc.robotTimeMax));
            customer.setQueueTime(RandomUtil.nextDouble(cc.queueTimeMin, cc.queueTimeMax));
            customer.setTalkTime(RandomUtil.nextDouble(cc.talkTimeMin, cc.talkTimeMax));
            double during = customer.ringTime + customer.robotTime + customer.talkTime;
            long millisToAdd = Math.round(during * 1000.0);
            customer.setEndTime(new Date(beginTime.getTime() + millisToAdd));
            customerList.add(customer);
            idx++;
        }

        // 随机打乱客户顺序，使三种类型均匀混合
        Collections.shuffle(customerList);
        // 按打乱后的顺序重新分配 begin_time / end_time，将混合顺序固化到数据库
        for (int i = 0; i < customerList.size(); i++) {
            Customer c = customerList.get(i);
            Date newBeginTime = new Date(baseDate.getTime() + i * 1000L);
            long offset = newBeginTime.getTime() - c.getBeginTime().getTime();
            c.setBeginTime(newBeginTime);
            c.setEndTime(new Date(c.getEndTime().getTime() + offset));
        }

        if (!customerList.isEmpty()) {
            customerMapper.insertBatch(customerList);
            log.info("[CreateNewCustomer] 批量客户数据写入完成，批次={}, 写入数量={}", cc.batchId, customerList.size());
        } else {
            log.info("[CreateNewCustomer] 无批量客户数据需要写入，批次={}", cc.batchId);
        }

        return new BatchResult(num, ringHangupNum, robotHangUpNum, transferNum);
    }

    /**
     * 批量生成结果摘要。
     */
    public static class BatchResult {
        private final int totalCount;
        private final int ringHangupCount;
        private final int robotHangupCount;
        private final int talkHangupCount;

        public BatchResult(int totalCount, int ringHangupCount, int robotHangupCount, int talkHangupCount) {
            this.totalCount = totalCount;
            this.ringHangupCount = ringHangupCount;
            this.robotHangupCount = robotHangupCount;
            this.talkHangupCount = talkHangupCount;
        }

        public int getTotalCount() { return totalCount; }
        public int getRingHangupCount() { return ringHangupCount; }
        public int getRobotHangupCount() { return robotHangupCount; }
        public int getTalkHangupCount() { return talkHangupCount; }
    }
}
