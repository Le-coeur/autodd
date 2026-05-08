package com.example.autodd.config;

import lombok.Data;

@Data
public class WindowData {
    public int dialCount;             // 外呼发起数
    public int connectCount;          // 接通数
    public int transferCount;         // 转人工触发数
    public int transferSuccessCount;  // 转人工成功数
    public double avgRingTime;        // 平均振铃时间（秒）
    public double avgRobotTime;       // 平均机器人通话时间（秒）
}
