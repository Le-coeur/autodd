package com.example.autodd.simulation;

import com.example.autodd.test.Customer;
import lombok.Data;

import java.util.Date;

/**
 * 通话记录：当客户模拟任务结束后，将其结果写入窗口统计队列。
 * <p>
 * 在整个系统中的作用：
 * 作为 {@link CustomerSimulationTask} 与 {@link WindowStats} 之间的数据载体，
 * 记录一次外呼生命周期的完整结果。每个 CallRecord 实例在任务结束时生成，
 * 包含时间信息、最终状态、各阶段行为标志和时长，随后被加入 WindowStats 的滑动窗口，
 * 供后续轮次的 {@link WindowStats#computeMetrics()} 计算接通率、平均时长等统计指标。
 * <p>
 * 与 {@link CustomerData} 的区别：
 * CustomerData 是模拟前的输入参数（剧本），CallRecord 是模拟后的输出结果（履历）。
 */
@Data
public class CallRecord {
    /** 拨打开始时间，作为该记录进入滑动窗口的时间锚点，用于 {@link WindowStats#evictBefore(Date)} 淘汰判断 */
    private Date beginTime;
    /** 通话结束时间，即 CustomerSimulationTask 完成时的真实时间 */
    private Date endTime;
    /** 最终状态，标识该客户在整个外呼流程中在哪一环节结束：
     *  ringHangup（振铃未接）、robotHangup（机器人后挂断）、
     *  queueHangup（排队超时）、talkHangup（正常通话结束） */
    private Customer.PhoneState finalState;
    /** 振铃时长（秒），复制自 CustomerData 的 ringTime */
    private double ringTime;
    /** 机器人对话时长（秒），复制自 CustomerData 的 robotTime */
    private double robotTime;
    /** 是否接通。true 表示 survive 了振铃阶段，用于计算接通率 */
    private boolean connectFlag;
    /** 是否转人工。true 表示触发了转人工流程，用于计算转人工率 */
    private boolean transferFlag;
}
