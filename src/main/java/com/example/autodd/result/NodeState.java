package com.example.autodd.result;

import lombok.Data;
import java.util.Date;

@Data
public class NodeState {

    public Date nowTime; // 当前时间
    public int currentConcurrency;    // 当前并发
    public int total;//窗口外呼总量
    public int connectNum;//接通量
    public int transferNum;//触发转人工量
    public int busyAgents;            // 空闲坐席数
//    public int transferQueue;         // 转人工排队数
    public double avgConnectRote; //平均接通率
    public double avgTransferRote; //平均转人工率
    public double avgRingTime; //平均振铃时间
    public double avgRobotTime; //平均机器人时间


}
