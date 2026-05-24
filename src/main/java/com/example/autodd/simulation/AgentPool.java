package com.example.autodd.simulation;

import lombok.extern.slf4j.Slf4j;

import java.util.Date;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 坐席池：显式管理每个坐席的状态，支持追踪具体哪个坐席被占用。
 * <p>
 * 在整个系统中的作用：
 * 为 {@link CustomerSimulationTask} 提供坐席资源的申请与释放机制，
 * 同时精确记录每个坐席（编号 0~agents-1）的占用情况。
 * 相比旧版的 {@link Semaphore} 方案，本版本可以：
 * <ol>
 *   <li>知道具体哪个坐席被哪个客户占用；</li>
 *   <li>追踪每个坐席的状态变化时间线；</li>
 *   <li>计算每个坐席的繁忙率。</li>
 * </ol>
 * <p>
 * 线程安全性：使用 {@link ReentrantLock} + {@link Condition} 实现公平排队，
 * {@link AtomicBoolean[]} 记录每个坐席的占用状态，{@link AtomicInteger} 维护繁忙计数。
 */
@Slf4j
public class AgentPool {

    /** 坐席总数 */
    private final int totalAgents;
    /** 每个坐席的占用状态：true=空闲, false=繁忙 */
    private final AtomicBoolean[] agentFree;
    /** 当前正在通话的坐席数量 */
    private final AtomicInteger busyAgents = new AtomicInteger(0);
    /** 公平锁，保证排队顺序 */
    private final ReentrantLock lock = new ReentrantLock(true);
    /** 条件变量，用于唤醒等待坐席的线程 */
    private final Condition available = lock.newCondition();

    /**
     * 构造指定坐席数量的坐席池。
     *
     * @param agents 坐席总数，必须大于 0
     */
    public AgentPool(int agents) {
        if (agents <= 0) {
            throw new IllegalArgumentException("坐席数必须大于0");
        }
        this.totalAgents = agents;
        this.agentFree = new AtomicBoolean[agents];
        for (int i = 0; i < agents; i++) {
            this.agentFree[i] = new AtomicBoolean(true);
        }
    }

    /**
     * 尝试在指定超时内获取一个空闲坐席。
     * <p>
     * 由 {@link CustomerSimulationTask} 在排队阶段调用。
     * 若成功获取，返回包含坐席编号的 {@link AgentUsage}；若超时则返回 null。
     *
     * @param customerIndex  当前客户的批次索引，用于后续追踪哪个客户占用了该坐席
     * @param simulatedTime  当前模拟时间，用于记录时间线
     * @param timeoutMs      超时时间（毫秒）
     * @return AgentUsage（包含 agentId），null 表示排队超时
     * @throws InterruptedException 若等待过程中线程被中断
     */
    public AgentUsage acquire(int customerIndex, Date simulatedTime, long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        lock.lockInterruptibly();
        try {
            while (true) {
                // 尝试找一个空闲坐席
                int agentId = findFreeAgent();
                if (agentId >= 0) {
                    // 成功占用该坐席
                    busyAgents.incrementAndGet();
                    AgentUsage usage = new AgentUsage();
                    usage.agentId = agentId;
                    usage.customerIndex = customerIndex;
                    usage.startTime = simulatedTime;
                    return usage;
                }

                // 没有空闲坐席，等待
                long nanosLeft = deadline - System.nanoTime();
                if (nanosLeft <= 0) {
                    return null; // 超时
                }
                available.awaitNanos(nanosLeft);
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * 查找并占用一个空闲坐席。
     * <p>
     * 采用"随机起始点 + 顺序扫描"策略，避免总是优先分配低编号坐席，
     * 使各坐席的繁忙率在统计意义上趋于均匀，符合现实中"坐席争抢客户"的场景。
     *
     * @return 占用的坐席编号，-1 表示无空闲坐席
     */
    private int findFreeAgent() {
        // 随机起始点：每次从不同的位置开始扫描，打破顺序偏好
        int start = ThreadLocalRandom.current().nextInt(totalAgents);
        for (int offset = 0; offset < totalAgents; offset++) {
            int i = (start + offset) % totalAgents;
            if (agentFree[i].compareAndSet(true, false)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 释放指定坐席。
     * <p>
     * 由 {@link CustomerSimulationTask} 在人工通话结束后调用，
     * 将坐席归还给池子，并唤醒一个等待的排队线程。
     *
     * @param agentId 要释放的坐席编号
     */
    public void release(int agentId) {
        if (agentId < 0 || agentId >= totalAgents) {
            log.warn("[AgentPool] 释放非法坐席编号: {}, 总数={}", agentId, totalAgents);
            return;
        }
        lock.lock();
        try {
            agentFree[agentId].set(true);
            busyAgents.decrementAndGet();
            available.signal();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 获取当前正在通话的坐席数量。
     *
     * @return 当前被占用的坐席数
     */
    public int getBusyAgents() {
        return busyAgents.get();
    }

    /**
     * 获取坐席总数。
     *
     * @return 坐席总数
     */
    public int getTotalAgents() {
        return totalAgents;
    }

    /**
     * 坐席占用信息：acquire 成功时返回，包含坐席编号和客户索引。
     */
    public static class AgentUsage {
        /** 坐席编号（0 ~ totalAgents-1） */
        public int agentId;
        /** 客户的批次索引 */
        public int customerIndex;
        /** 占用开始时间（模拟时间） */
        public Date startTime;
    }
}
