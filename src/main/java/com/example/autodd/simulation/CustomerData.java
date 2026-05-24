package com.example.autodd.simulation;

import lombok.Data;

import java.util.Date;

/**
 * 客户模拟数据：单个客户的外呼行为参数（轻量级 DTO，不映射数据库）。
 * <p>
 * 在整个系统中的作用：
 * 作为 {@link CustomerDataLoader} 从数据库加载数据后的转换结果，
 * 供 {@link SimulationScheduler} 构造 {@link CustomerSimulationTask} 时使用。
 * 每个 CustomerData 实例代表一个客户的外呼剧本，包含各阶段的时长和行为标志，
 * 任务线程按这些参数依次执行振铃、机器人、排队、通话等阶段。
 * <p>
 * 字段与阶段对应关系：
 * <ul>
 *   <li>{@code beginTime}：该客户的拨打开始时间（排序和窗口淘汰用）；</li>
 *   <li>{@code ringTime}：振铃阶段时长（秒）；</li>
 *   <li>{@code robotTime}：机器人对话阶段时长（秒）；</li>
 *   <li>{@code queueTime}：排队等待坐席的超时时长（秒）；</li>
 *   <li>{@code talkTime}：人工通话阶段时长（秒）；</li>
 *   <li>{@code connectFlag}：true 表示振铃后客户会接听（进入机器人阶段）；</li>
 *   <li>{@code transferFlag}：true 表示机器人阶段后客户会要求转人工（进入排队阶段）。</li>
 * </ul>
 */
@Data
public class CustomerData {
    /** 拨打开始时间，用于窗口统计的时间锚点和批次数据排序 */
    private Date beginTime;
    /** 振铃时长（秒）。CustomerSimulationTask 在振铃阶段 sleep 该时长后判断是否接通 */
    private double ringTime;
    /** 机器人对话时长（秒）。接通后 sleep 该时长模拟自动语音交互 */
    private double robotTime;
    /** 排队等待时长（秒）。作为尝试获取坐席的超时时间，超时未获取到则挂断 */
    private double queueTime;
    /** 与坐席通话时长（秒）。成功获取坐席后 sleep 该时长模拟人工服务 */
    private double talkTime;
    /** true：该客户会接通（ survive 振铃阶段）；false：振铃后挂断（ringHangup） */
    private boolean connectFlag;
    /** true：该客户会触发转人工（survive 机器人阶段）；false：机器人阶段后挂断（robotHangup） */
    private boolean transferFlag;
}
