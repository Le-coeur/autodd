package com.example.autodd.simulation;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 坐席池：使用 Semaphore 模拟有限数量的坐席座位。
 * 转人工客户需要 acquire 一个座位，通话结束后 release。
 */
public class AgentPool {
    /** 信号量，代表可用坐席数 */
    private final Semaphore semaphore;
    /** 当前正在通话的坐席数量（原子计数） */
    private final AtomicInteger busyAgents = new AtomicInteger(0);

    public AgentPool(int agents) {
        this.semaphore = new Semaphore(agents);
    }

    /**
     * 尝试在指定超时内获取一个坐席
     * @param timeoutMs 超时时间（毫秒）
     * @return true 表示成功获取，false 表示排队超时
     */
    public boolean acquire(long timeoutMs) throws InterruptedException {
        boolean acquired = semaphore.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS);
        if (acquired) {
            busyAgents.incrementAndGet();
        }
        return acquired;
    }

    /**
     * 释放一个坐席
     */
    public void release() {
        busyAgents.decrementAndGet();
        semaphore.release();
    }

    public int getBusyAgents() {
        return busyAgents.get();
    }
}
