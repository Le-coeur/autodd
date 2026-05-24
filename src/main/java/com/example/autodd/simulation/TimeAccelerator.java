package com.example.autodd.simulation;

import org.springframework.stereotype.Component;

/**
 * 时间加速器：将模拟时间按 speedFactor 倍压缩为真实时间。
 * <p>
 * 在整个系统中的作用：
 * 外呼系统的真实时间尺度（振铃几秒、通话几分钟）不适合直接用于快速仿真测试。
 * TimeAccelerator 将模拟时间统一压缩，使得模拟 100 秒的操作仅消耗真实 1 秒，
 * 从而在不改变业务逻辑的前提下大幅加速整个仿真的执行速度。
 * <p>
 * 使用方式：
 * <ul>
 *   <li>{@link #toRealMillis(long)}：将模拟毫秒转换为真实毫秒，用于计算调度周期和窗口长度；</li>
 *   <li>{@link #simulatedSleep(double)}：按压缩后的真实时间执行 Thread.sleep，模拟业务耗时。</li>
 * </ul>
 */
@Component
public class TimeAccelerator {
    /** 加速倍率，默认 100 倍（模拟 100 秒真实仅过 1 秒）。
     *  例如：模拟振铃 10 秒 → 真实 sleep 100 毫秒。 */
    private final int speedFactor = 100;

    /**
     * 将模拟毫秒转换为真实毫秒。
     * <p>
     * 转换公式：realMillis = simulatedMillis / speedFactor
     *
     * @param simulatedMillis 模拟时间（毫秒）
     * @return 压缩后的真实时间（毫秒）
     */
    public long toRealMillis(long simulatedMillis) {
        return simulatedMillis / speedFactor;
    }

    /**
     * 按加速后的真实时间进行 Thread.sleep。
     * <p>
     * 转换过程：
     * 1. 将模拟秒数转换为模拟毫秒：simulatedMillis = simulatedSeconds × 1000；
     * 2. 通过 {@link #toRealMillis(long)} 压缩为真实毫秒；
     * 3. 保证至少 sleep 1 毫秒，避免 0 毫秒导致 CPU 空转。
     *
     * @param simulatedSeconds 模拟时间（秒）
     * @throws InterruptedException 若睡眠过程中线程被中断
     */
    public void simulatedSleep(double simulatedSeconds) throws InterruptedException {
        long realMillis = toRealMillis((long) (simulatedSeconds * 1000));
        // 最小 sleep 1ms，防止模拟时间过短导致不 sleep，影响并发行为真实性
        Thread.sleep(Math.max(realMillis, 1));
    }

    /**
     * 将真实毫秒转换为模拟毫秒（反推）。
     * <p>
     * 转换公式：simulatedMillis = realMillis × speedFactor
     *
     * @param realMillis 真实时间（毫秒）
     * @return 对应的模拟时间（毫秒）
     */
    public long toSimulatedMillis(long realMillis) {
        return realMillis * speedFactor;
    }

    /**
     * 获取当前加速倍率。
     *
     * @return 加速倍率 speedFactor
     */
    public int getSpeedFactor() {
        return speedFactor;
    }
}
