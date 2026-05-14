package com.example.autodd.simulation;

import com.example.autodd.test.Customer;
import lombok.Data;

import java.util.Date;

/**
 * 通话记录：当客户模拟任务结束后，将其结果写入窗口统计队列。
 */
@Data
public class CallRecord {
    /** 拨打开始时间 */
    private Date beginTime;
    /** 通话结束时间 */
    private Date endTime;
    /** 最终状态（ringHangup / robotHangup / queueHangup / talkHangup） */
    private Customer.PhoneState finalState;
    /** 振铃时长（秒） */
    private double ringTime;
    /** 机器人对话时长（秒） */
    private double robotTime;
    /** 是否接通 */
    private boolean connectFlag;
    /** 是否转人工 */
    private boolean transferFlag;
}
