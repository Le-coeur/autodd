package com.example.autodd.simulation;

import com.example.autodd.test.Customer;

import java.util.Date;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * 窗口统计：维护一个线程安全的滑动窗口队列，存储已结束的通话记录。
 * <p>
 * 在整个系统中的作用：
 * 为 {@link SimulationScheduler} 每轮决策提供历史统计依据。通过维护一个按
 * {@code beginTime} 排序的队列，配合 {@link #evictBefore(Date)} 方法淘汰过期记录，
 * 实现滑动时间窗口效果。{@link #computeMetrics()} 遍历当前窗口内的全部记录，
 * 计算接通率、转人工率、平均振铃/机器人时长等核心指标，供 Step 1~9 算法使用。
 * <p>
 * 线程安全性：使用 {@link ConcurrentLinkedDeque} 保证多线程并发添加记录与单线程
 * 淘汰/计算的安全性（evictBefore 与 computeMetrics 由 SimulationScheduler 主线程调用，
 * addRecord 由多个 CustomerSimulationTask 线程并发调用）。
 */
public class WindowStats {

    /** 按 beginTime 升序排列的通话记录双端队列。
     *  队头为最早开始的记录，队尾为最新结束的记录。 */
    private final ConcurrentLinkedDeque<CallRecord> windowQueue = new ConcurrentLinkedDeque<>();

    /**
     * 将一条通话记录追加到队列尾部。
     * <p>
     * 由 {@link CustomerSimulationTask} 在通话结束后调用，
     * 将本次模拟结果加入滑动窗口，供后续轮次统计。
     *
     * @param record 通话结束后的完整记录，包含起止时间、最终状态、各阶段时长等
     */
    public void addRecord(CallRecord record) {
        windowQueue.addLast(record);
    }

    /**
     * 淘汰 beginTime 早于等于 windowBegin 的旧记录（从队头移除）。
     * <p>
     * 由 {@link SimulationScheduler} 在每轮决策开始时调用，
     * 保证窗口内仅保留最近一个统计周期内的数据，实现滑动窗口效果。
     *
     * @param windowBegin 窗口起始时间界限，beginTime <= windowBegin 的记录将被移除
     */
    public void evictBefore(Date windowBegin) {
        long windowBeginTime = windowBegin.getTime();
        // 从队头开始遍历，移除所有已超出窗口范围的旧记录
        while (!windowQueue.isEmpty()) {
            CallRecord record = windowQueue.peekFirst();
            if (record != null && record.getBeginTime().getTime() <= windowBeginTime) {
                windowQueue.pollFirst();
            } else {
                // 队头记录仍在窗口内，由于队列按 beginTime 升序，后续记录也必然在窗口内，直接结束
                break;
            }
        }
    }

    /**
     * 获取窗口内已结束通话总数。
     * <p>
     * 即当前滑动窗口中保留的 {@link CallRecord} 数量。
     *
     * @return 窗口内已结束通话总数
     */
    public int endedTotal() {
        return windowQueue.size();
    }

    /**
     * 遍历当前窗口，计算接通率、转人工率、平均振铃时间、平均机器人时间等指标。
     * <p>
     * 计算逻辑与原有 CalculateWindows 保持一致：
     * <ul>
     *   <li>endedTotal：窗口内记录总数；</li>
     *   <li>connectNum：connectFlag 为 true 的记录数；</li>
     *   <li>transferNum：transferFlag 为 true 的记录数；</li>
     *   <li>transferSuccessNum：最终状态为 talkHangup 的记录数；</li>
     *   <li>avgRingTime：所有记录的 ringTime 平均值（秒）；</li>
     *   <li>avgRobotTime：接通记录的 robotTime 平均值（秒）。</li>
     * </ul>
     *
     * @return 当前窗口的各项统计指标封装为 {@link WindowMetrics}
     */
    public WindowMetrics computeMetrics() {
        WindowMetrics metrics = new WindowMetrics();
        int endedTotal = 0;
        int connectNum = 0;
        int transferNum = 0;
        int transferSuccessNum = 0;
        double ringTimeSum = 0;
        double robotTimeSum = 0;

        // 遍历当前窗口内所有记录，累加各项指标
        for (CallRecord record : windowQueue) {
            endedTotal++;
            if (record.isConnectFlag()) {
                connectNum++;
                // 机器人时长只对已接通的记录累加（未接通的记录 robotTime 通常为 0）
                robotTimeSum += record.getRobotTime();
            }
            if (record.isTransferFlag()) {
                transferNum++;
            }
            // talkHangup 表示客户成功完成转人工并通话结束，即转人工成功
            if (record.getFinalState() == Customer.PhoneState.talkHangup) {
                transferSuccessNum++;
            }
            // 振铃时长对所有记录累加（无论是否接通）
            ringTimeSum += record.getRingTime();
        }

        metrics.setEndedTotal(endedTotal);
        metrics.setConnectNum(connectNum);
        metrics.setTransferNum(transferNum);
        metrics.setTransferSuccessNum(transferSuccessNum);
        // 平均振铃时间 = 总振铃时长 / 记录数；防止除零，无记录时设为 0
        metrics.setAvgRingTime(endedTotal == 0 ? 0 : Math.round((ringTimeSum / endedTotal) * 100.0) / 100.0);
        // 平均机器人时间 = 机器人总时长 / 记录数；同上防止除零
        metrics.setAvgRobotTime(endedTotal == 0 ? 0 : Math.round((robotTimeSum / endedTotal) * 100.0) / 100.0);

        return metrics;
    }
}
