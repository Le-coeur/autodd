package com.example.autodd.simulation;

import lombok.Data;

import java.util.Date;

/**
 * 客户模拟数据：单个客户的外呼行为参数（轻量级 DTO，不映射数据库）。
 */
@Data
public class CustomerData {
    /** 拨打开始时间 */
    private Date beginTime;
    /** 振铃时长（秒） */
    private double ringTime;
    /** 机器人对话时长（秒） */
    private double robotTime;
    /** 排队等待时长（秒） */
    private double queueTime;
    /** 与坐席通话时长（秒） */
    private double talkTime;
    /** true：该客户会接通（ survive 振铃阶段） */
    private boolean connectFlag;
    /** true：该客户会触发转人工 */
    private boolean transferFlag;
}
