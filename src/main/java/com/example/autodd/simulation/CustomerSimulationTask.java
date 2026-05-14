package com.example.autodd.simulation;

import com.example.autodd.test.Customer;
import lombok.extern.slf4j.Slf4j;

import java.util.Date;

/**
 * 客户模拟任务：每个客户作为一个独立线程运行，模拟完整的外呼状态机。
 * <p>
 * 状态流转：拨号 -> 振铃 ->(接通?)-> 机器人 ->(转人工?)-> 排队(acquire坐席) -> 人工通话 -> 结束
 * 任一环节可能直接挂断并记录结果。
 */
@Slf4j
public class CustomerSimulationTask implements Runnable {

    private final CustomerData customerData;
    private final AgentPool agentPool;
    private final RealtimeState realtimeState;
    private final WindowStats windowStats;
    private final TimeAccelerator timeAccelerator;

    public CustomerSimulationTask(CustomerData customerData, AgentPool agentPool,
                                   RealtimeState realtimeState, WindowStats windowStats,
                                   TimeAccelerator timeAccelerator) {
        this.customerData = customerData;
        this.agentPool = agentPool;
        this.realtimeState = realtimeState;
        this.windowStats = windowStats;
        this.timeAccelerator = timeAccelerator;
    }

    @Override
    public void run() {
        try {
            // 1. 进入拨号状态
            realtimeState.dialingCount.incrementAndGet();

            // 2. 振铃阶段
            realtimeState.ringingCount.incrementAndGet();
            timeAccelerator.simulatedSleep(customerData.getRingTime());
            realtimeState.ringingCount.decrementAndGet();

            // 振铃未接通 -> ringHangup
            if (!customerData.isConnectFlag()) {
                realtimeState.dialingCount.decrementAndGet();
                addRecord(Customer.PhoneState.ringHangup);
                return;
            }

            // 3. 机器人对话阶段
            realtimeState.robotCount.incrementAndGet();
            timeAccelerator.simulatedSleep(customerData.getRobotTime());
            realtimeState.robotCount.decrementAndGet();

            // 未转人工 -> robotHangup
            if (!customerData.isTransferFlag()) {
                realtimeState.dialingCount.decrementAndGet();
                addRecord(Customer.PhoneState.robotHangup);
                return;
            }

            // 4. 排队等待坐席阶段（带超时）
            realtimeState.queuingCount.incrementAndGet();
            long queueTimeMs = timeAccelerator.toRealMillis((long) (customerData.getQueueTime() * 1000));
            boolean gotAgent = agentPool.acquire(queueTimeMs);
            realtimeState.queuingCount.decrementAndGet();

            // 排队超时未获取坐席 -> queueHangup
            if (!gotAgent) {
                realtimeState.dialingCount.decrementAndGet();
                addRecord(Customer.PhoneState.queueHangup);
                return;
            }

            // 5. 人工通话阶段
            realtimeState.talkingCount.incrementAndGet();
            timeAccelerator.simulatedSleep(customerData.getTalkTime());
            realtimeState.talkingCount.decrementAndGet();
            agentPool.release();

            // 正常结束 -> talkHangup
            realtimeState.dialingCount.decrementAndGet();
            addRecord(Customer.PhoneState.talkHangup);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("CustomerSimulationTask interrupted");
        }
    }

    /**
     * 将本次通话结果写入窗口统计队列
     */
    private void addRecord(Customer.PhoneState finalState) {
        CallRecord record = new CallRecord();
        record.setBeginTime(customerData.getBeginTime());
        record.setEndTime(new Date());
        record.setFinalState(finalState);
        record.setRingTime(customerData.getRingTime());
        record.setRobotTime(customerData.getRobotTime());
        record.setConnectFlag(customerData.isConnectFlag());
        record.setTransferFlag(customerData.isTransferFlag());
        windowStats.addRecord(record);
    }
}
