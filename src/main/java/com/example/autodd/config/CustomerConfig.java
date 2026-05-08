package com.example.autodd.config;

import lombok.Data;

@Data
public class CustomerConfig {
    public double connectRoteMin;            // 接通率范围-最小
    public double connectRoteMax;            // 接通率范围-最大
    public double transferRoteMin;            // 转人工率范围-最小
    public double transferRoteMax;            // 转人工率范围-最大
    public double ringTimeMin;            // 振铃时间范围-最小
    public double ringTimeMax;            // 振铃时间范围-最大
    public double robotTimeMin;            // 机器人通话时间范围-最小
    public double robotTimeMax;            // 机器人通话时间范围-最大
    public double queueTimeMin;            // 排队等待时间范围-最小
    public double queueTimeMax;            // 排队等待时间范围-最大
    public double talkTimeMin;            // 坐席通话时间范围-最小
    public double talkTimeMax;            // 坐席通话时间范围-最大

    public  long batchId; //批次id

    public boolean newBatchId; //数据集使用标识
}