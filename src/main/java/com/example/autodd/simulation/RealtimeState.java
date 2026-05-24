package com.example.autodd.simulation;

import lombok.Data;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 实时状态：记录当前正在进行的各类通话数量（线程安全）。
 * <p>
 * 在整个系统中的作用：
 * 作为 {@link SimulationScheduler} 与 {@link CustomerSimulationTask} 之间的共享状态容器，
 * 实时反映外呼系统的并发全景。各类计数器使用 {@link AtomicInteger} 保证多线程场景下的
 * 原子性与可见性，避免并发修改导致的数据不一致。
 * <p>
 * 状态语义说明：
 * <ul>
 *   <li>{@code dialingCount}：生命周期中的客户总数（从拨号开始到最终结束），是系统当前总并发数；</li>
 *   <li>{@code ringingCount}：正在振铃中的客户数；</li>
 *   <li>{@code robotCount}：正在机器人对话中的客户数；</li>
 *   <li>{@code queuingCount}：正在排队等待人工坐席的客户数；</li>
 *   <li>{@code talkingCount}：正在与人工坐席通话的客户数（等于当前占用的坐席数）。</li>
 * </ul>
 */
@Data
public class RealtimeState {
    /** 正在拨号中的客户数（包含振铃、机器人、排队、通话全阶段）。
     *  该值等于系统当前总并发数，用于与目标并发比较以决定是否需要新增外呼。 */
    public final AtomicInteger dialingCount = new AtomicInteger(0);
    /** 正在振铃中的客户数。振铃阶段结束后若未接通则直接挂断。 */
    public final AtomicInteger ringingCount = new AtomicInteger(0);
    /** 正在机器人对话中的客户数。机器人阶段结束后若未转人工则直接挂断。 */
    public final AtomicInteger robotCount = new AtomicInteger(0);
    /** 正在排队等待人工坐席的客户数。排队超时时会挂断。 */
    public final AtomicInteger queuingCount = new AtomicInteger(0);
    /** 正在与坐席通话的客户数。该值同时反映当前被占用的坐席数量。 */
    public final AtomicInteger talkingCount = new AtomicInteger(0);

//    /** 当前总并发 = 正在拨号中的客户数 */
//    public int getCurrentConcurrency() {
//        return dialingCount.get();
//    }
//
//    /** 振铃的客户数 */
//    public int getRingingCount() {
//        return ringingCount.get();
//    }
//
//    /** 机器人通话数 */
//    public int getRobotCount() {
//        return robotCount.get();
//    }
//
//    /** 排队转人工数 */
//    public int getQueuingCount() {
//        return queuingCount.get();
//    }
//
//    /** 当前忙碌坐席数 = 正在人工通话中的客户数 */
//    public int getBusyAgents() {
//        return talkingCount.get();
//    }
}
