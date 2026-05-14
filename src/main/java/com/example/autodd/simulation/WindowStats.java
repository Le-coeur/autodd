package com.example.autodd.simulation;

import java.util.Date;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * 窗口统计：维护一个线程安全的滑动窗口队列，存储已结束的通话记录。
 * 每轮决策前淘汰超出窗口范围的旧记录，并计算窗口指标。
 */
public class WindowStats {

    /** 按 beginTime 升序排列的通话记录队列 */
    private final ConcurrentLinkedDeque<CallRecord> windowQueue = new ConcurrentLinkedDeque<>();

    /**
     * 将一条通话记录追加到队列尾部
     */
    public void addRecord(CallRecord record) {
        windowQueue.addLast(record);
    }

    /**
     * 淘汰 beginTime <= windowBegin 的旧记录（从队头移除）
     */
    public void evictBefore(Date windowBegin) {
        long windowBeginTime = windowBegin.getTime();
        while (!windowQueue.isEmpty()) {
            CallRecord record = windowQueue.peekFirst();
            if (record != null && record.getBeginTime().getTime() <= windowBeginTime) {
                windowQueue.pollFirst();
            } else {
                break;
            }
        }
    }

    /**
     * @return 窗口内已结束通话总数
     */
    public int endedTotal() {
        return windowQueue.size();
    }

    /**
     * 遍历当前窗口，计算接通率、转人工率、平均振铃时间、平均机器人时间等指标。
     * 计算逻辑与原有 CalculateWindows 保持一致。
     */
    public WindowMetrics computeMetrics() {
        WindowMetrics metrics = new WindowMetrics();
        int endedTotal = 0;
        int connectNum = 0;
        int transferNum = 0;
        double ringTimeSum = 0;
        double robotTimeSum = 0;

        for (CallRecord record : windowQueue) {
            endedTotal++;
            if (record.isConnectFlag()) {
                connectNum++;
                robotTimeSum += record.getRobotTime();
            }
            if (record.isTransferFlag()) {
                transferNum++;
            }
            ringTimeSum += record.getRingTime();
        }

        metrics.setEndedTotal(endedTotal);
        metrics.setConnectNum(connectNum);
        metrics.setTransferNum(transferNum);
        metrics.setAvgRingTime(endedTotal == 0 ? 0 : Math.round((ringTimeSum / endedTotal) * 100.0) / 100.0);
        metrics.setAvgRobotTime(endedTotal == 0 ? 0 : Math.round((robotTimeSum / endedTotal) * 100.0) / 100.0);

        return metrics;
    }
}
