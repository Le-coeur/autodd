package com.example.autodd.simulation;

import com.example.autodd.simulation.AgentPool.AgentUsage;
import com.example.autodd.test.Customer;
import com.example.autodd.service.SimulationDataCollector;
import lombok.extern.slf4j.Slf4j;

import java.util.Date;

/**
 * 客户模拟任务：每个客户作为一个独立线程运行，模拟完整的外呼状态机。
 * <p>
 * 在整个系统中的作用：
 * {@link SimulationScheduler} 根据每轮计算出的目标并发数，将客户数据包装为
 * CustomerSimulationTask 提交到线程池中并行执行。每个任务独立走完一条外呼
 * 生命周期的全部阶段，并实时更新 {@link RealtimeState} 中的各状态计数，
 * 最终生成 {@link CallRecord} 写入 {@link WindowStats} 滑动窗口。
 * <p>
 * 状态流转（单线程内顺序执行）：
 * <pre>
 *   拨号(dialing) → 振铃(ringing) →(接通?)→ 机器人(robot) →(转人工?)→
 *   排队(queuing，acquire坐席) → 人工通话(talking) → 结束(release坐席)
 * </pre>
 * 任一环节可能直接挂断并记录结果（ringHangup / robotHangup / queueHangup / talkHangup）。
 * <p>
 * 线程按 {@link TimeAccelerator} 缩放后的真实时间运行各阶段，保证在加速环境下
 * 仍能获得与真实时间一致的并发行为和统计结果。
 * <p>
 * <b>中断安全设计</b>：每个阻塞阶段（sleep / acquire）都被 try-catch 包裹，
 * 一旦收到中断信号，立即清理当前阶段已增加的状态计数，防止 RealtimeState 和
 * AgentPool 发生状态泄漏。
 */
@Slf4j
public class CustomerSimulationTask implements Runnable {

    /** 该客户的外呼行为参数（振铃时长、机器人时长、是否接通等） */
    private final CustomerData customerData;
    /** 坐席池，用于排队阶段申请坐席、通话结束后释放坐席 */
    private final AgentPool agentPool;
    /** 实时状态，任务在各阶段需原子地增加/减少对应状态计数 */
    private final RealtimeState realtimeState;
    /** 窗口统计，任务结束时将通话结果写入滑动窗口 */
    private final WindowStats windowStats;
    /** 时间加速器，将模拟秒数压缩为真实毫秒进行 sleep */
    private final TimeAccelerator timeAccelerator;
    /** 线程实际启动时间，用于写入 WindowStats 滑动窗口，作为窗口淘汰的时间锚点 */
    private final Date realBeginTime;
    /** 客户在批次数据中的索引，用于追踪哪个坐席服务了哪个客户 */
    private final int batchIndex;
    /** 当前模拟时间（由 SimulationScheduler 传入，用于记录坐席时间线） */
    private final Date simulatedTime;
    /** 模拟开始的真实时间，用于计算当前模拟时间 */
    private final Date simulationStartDate;
    /** 数据收集器，用于记录坐席时间线；允许为 null（不收集数据） */
    private final SimulationDataCollector dataCollector;

    /**
     * 构造一个客户模拟任务。
     *
     * @param customerData     客户外呼行为参数
     * @param agentPool        坐席池，控制人工通话阶段的并发
     * @param realtimeState    实时状态计数器，供各阶段更新
     * @param windowStats      窗口统计，任务结束时写入通话记录
     * @param timeAccelerator  时间加速器，控制各阶段的 sleep 时长
     * @param batchIndex       客户在批次数据中的索引
     * @param simulatedTime    当前轮次的模拟时间（用于坐席时间线记录）
     * @param simulationStartDate 整个模拟开始的真实时间（用于推算当前模拟时间）
     * @param dataCollector    数据收集器，允许为 null
     */
    public CustomerSimulationTask(CustomerData customerData, AgentPool agentPool,
                                   RealtimeState realtimeState, WindowStats windowStats,
                                   TimeAccelerator timeAccelerator, int batchIndex,
                                   Date simulatedTime, Date simulationStartDate,
                                   SimulationDataCollector dataCollector) {
        this.customerData = customerData;
        this.agentPool = agentPool;
        this.realtimeState = realtimeState;
        this.windowStats = windowStats;
        this.timeAccelerator = timeAccelerator;
        this.batchIndex = batchIndex;
        this.simulatedTime = simulatedTime;
        this.simulationStartDate = simulationStartDate;
        this.dataCollector = dataCollector;
        // 记录真实启动时间，作为该通话记录进入滑动窗口的时间标记
        this.realBeginTime = new Date();
    }

    /**
     * 计算当前模拟时间。
     * <p>
     * 模拟时间 = 模拟开始时间 + 真实经过时间 × 加速倍率
     *
     * @return 当前模拟时间
     */
    private Date getCurrentSimulatedTime() {
        long realElapsed = System.currentTimeMillis() - simulationStartDate.getTime();
        long simulatedElapsed = timeAccelerator.toSimulatedMillis(realElapsed);
        return new Date(simulationStartDate.getTime() + simulatedElapsed);
    }

    /**
     * 执行客户外呼模拟的生命周期。
     * <p>
     * 按顺序经历：拨号 → 振铃 → 机器人 → 排队(acquire坐席) → 人工通话 → 结束。
     * 每个阶段通过 {@link TimeAccelerator#simulatedSleep(double)} 模拟耗时，
     * 并通过原子操作实时更新 {@link RealtimeState} 的对应状态计数。
     * <p>
     * <b>中断安全</b>：每个 sleep / acquire 阶段都有独立的 try-catch 保护，
     * 被中断时会立即减少对应阶段的状态计数，并减少 dialingCount，确保不会泄漏。
     */
    @Override
    public void run() {
        // ========== 1. 拨号阶段 ==========
        // 进入 dialing 状态：表示该客户已被系统发起外呼，生命周期开始
        realtimeState.getDialingCount().incrementAndGet();

        // ========== 2. 振铃阶段 ==========
        // 进入 ringing 状态：电话正在振铃等待客户接听
        realtimeState.getRingingCount().incrementAndGet();
        try {
            // 模拟振铃耗时（按加速倍率压缩后的真实时间 sleep）
            timeAccelerator.simulatedSleep(customerData.getRingTime());
        } catch (InterruptedException e) {
            // 被中断：立即清理振铃状态和拨号状态，防止状态泄漏
            realtimeState.getRingingCount().decrementAndGet();
            realtimeState.getDialingCount().decrementAndGet();
            Thread.currentThread().interrupt();
            log.warn("CustomerSimulationTask 振铃阶段被中断，已清理状态");
            return;
        }
        // 振铃正常结束，退出 ringing 状态
        realtimeState.getRingingCount().decrementAndGet();

        // 振铃未接通：客户未接听，直接挂断
        if (!customerData.isConnectFlag()) {
            // 退出 dialing 状态，生命周期结束
            realtimeState.getDialingCount().decrementAndGet();
            // 记录为振铃挂断
            addRecord(Customer.PhoneState.ringHangup);
            return;
        }

        // ========== 3. 机器人对话阶段 ==========
        // 客户已接听，进入机器人自动语音交互阶段
        realtimeState.getRobotCount().incrementAndGet();
        try {
            // 模拟机器人对话耗时
            timeAccelerator.simulatedSleep(customerData.getRobotTime());
        } catch (InterruptedException e) {
            // 被中断：立即清理机器人状态和拨号状态
            realtimeState.getRobotCount().decrementAndGet();
            realtimeState.getDialingCount().decrementAndGet();
            Thread.currentThread().interrupt();
            log.warn("CustomerSimulationTask 机器人阶段被中断，已清理状态");
            return;
        }
        // 机器人阶段结束
        realtimeState.getRobotCount().decrementAndGet();

        // 未触发转人工：客户在机器人阶段挂断
        if (!customerData.isTransferFlag()) {
            realtimeState.getDialingCount().decrementAndGet();
            addRecord(Customer.PhoneState.robotHangup);
            return;
        }

        // ========== 4. 排队等待坐席阶段（带超时） ==========
        // 客户要求转人工，进入排队状态等待空闲坐席
        realtimeState.getQueuingCount().incrementAndGet();
        // 将模拟排队时间（秒）转换为真实毫秒，作为 acquire 的超时时间
        long queueTimeMs = timeAccelerator.toRealMillis((long) (customerData.getQueueTime() * 1000));
        AgentUsage usage;
        try {
            // 尝试在 queueTimeMs 内获取一个坐席；若超时则返回 null
            usage = agentPool.acquire(batchIndex, simulatedTime, queueTimeMs);
        } catch (InterruptedException e) {
            // 被中断：立即清理排队状态和拨号状态
            realtimeState.getQueuingCount().decrementAndGet();
            realtimeState.getDialingCount().decrementAndGet();
            Thread.currentThread().interrupt();
            log.warn("CustomerSimulationTask 排队阶段被中断，已清理状态");
            return;
        }
        // 无论是否获取成功，退出排队状态
        realtimeState.getQueuingCount().decrementAndGet();

        // 排队超时未获取坐席：客户因等待过久而挂断
        if (usage == null) {
            realtimeState.getDialingCount().decrementAndGet();
            addRecord(Customer.PhoneState.queueHangup);
            return;
        }

        // 记录坐席被占用
        if (dataCollector != null) {
            dataCollector.recordAgentBusy(usage.agentId, getCurrentSimulatedTime(), batchIndex);
        }

        // ========== 5. 人工通话阶段 ==========
        // 成功获取坐席，进入人工通话状态
        realtimeState.getTalkingCount().incrementAndGet();
        Customer.PhoneState finalState = Customer.PhoneState.talkHangup;
        try {
            // 模拟人工通话耗时
            timeAccelerator.simulatedSleep(customerData.getTalkTime());
        } catch (InterruptedException e) {
            // 被中断：必须释放坐席，防止 AgentPool 的状态泄漏
            realtimeState.getTalkingCount().decrementAndGet();
            agentPool.release(usage.agentId);
            realtimeState.getDialingCount().decrementAndGet();
            Thread.currentThread().interrupt();
            finalState = Customer.PhoneState.talkHangup; // 中断也视为 talkHangup（简化）
            if (dataCollector != null) {
                dataCollector.recordAgentFree(usage.agentId, getCurrentSimulatedTime(), finalState.name());
            }
            log.warn("CustomerSimulationTask 人工通话阶段被中断，已释放坐席并清理状态");
            return;
        }
        // 人工通话正常结束，退出 talking 状态
        realtimeState.getTalkingCount().decrementAndGet();
        // 释放坐席回坐席池，供其他排队客户使用（传入具体的坐席编号）
        agentPool.release(usage.agentId);

        // 正常结束：客户完成人工通话后挂断
        realtimeState.getDialingCount().decrementAndGet();
        addRecord(Customer.PhoneState.talkHangup);

        // 记录坐席释放
        if (dataCollector != null) {
            dataCollector.recordAgentFree(usage.agentId, getCurrentSimulatedTime(), Customer.PhoneState.talkHangup.name());
        }
    }

    /**
     * 将本次通话结果写入窗口统计队列。
     * <p>
     * 构造 {@link CallRecord} 并加入 {@link WindowStats} 的滑动窗口，
     * 供后续轮次的 {@link WindowStats#computeMetrics()} 计算接通率、平均时长等指标。
     *
     * @param finalState 本次通话的最终状态（ringHangup / robotHangup / queueHangup / talkHangup）
     */
    private void addRecord(Customer.PhoneState finalState) {
        CallRecord record = new CallRecord();
        // 使用线程启动时间作为通话开始时间，用于窗口淘汰判断
        record.setBeginTime(realBeginTime);
        // 使用当前时间作为通话结束时间
        record.setEndTime(new Date());
        record.setFinalState(finalState);
        record.setRingTime(customerData.getRingTime());
        record.setRobotTime(customerData.getRobotTime());
        record.setConnectFlag(customerData.isConnectFlag());
        record.setTransferFlag(customerData.isTransferFlag());
        windowStats.addRecord(record);
    }
}
