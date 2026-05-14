package com.example.autodd.simulation;

import lombok.Data;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 实时状态：记录当前正在进行的各类通话数量（线程安全）。
 */
@Data
public class RealtimeState {
    /** 正在拨号中的客户数（包含振铃、机器人、排队、通话全阶段） */
    public final AtomicInteger dialingCount = new AtomicInteger(0);
    /** 正在振铃中的客户数 */
    public final AtomicInteger ringingCount = new AtomicInteger(0);
    /** 正在机器人对话中的客户数 */
    public final AtomicInteger robotCount = new AtomicInteger(0);
    /** 正在排队等待人工的客户数 */
    public final AtomicInteger queuingCount = new AtomicInteger(0);
    /** 正在与坐席通话的客户数 */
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
