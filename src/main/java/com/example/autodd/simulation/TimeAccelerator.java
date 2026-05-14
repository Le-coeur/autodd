package com.example.autodd.simulation;

import org.springframework.stereotype.Component;

/**
 * 时间加速器：将模拟时间按 speedFactor 倍压缩为真实时间。
 * 例如 speedFactor=10 时，模拟 10 秒仅消耗真实 1 秒。
 */
@Component
public class TimeAccelerator {
    /** 加速倍率，默认 10 倍 */
    private final int speedFactor = 10;

    /**
     * 将模拟毫秒转换为真实毫秒
     */
    public long toRealMillis(long simulatedMillis) {
        return simulatedMillis / speedFactor;
    }

    /**
     * 按加速后的真实时间进行 Thread.sleep
     */
    public void simulatedSleep(double simulatedSeconds) throws InterruptedException {
        long realMillis = toRealMillis((long) (simulatedSeconds * 1000));
        Thread.sleep(Math.max(realMillis, 1));
    }

    public int getSpeedFactor() {
        return speedFactor;
    }
}
