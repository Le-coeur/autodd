package com.example.autodd.config;

import lombok.Data;

@Data
public class RunTimeData {
    public int freeAgentsMin;            // 空闲坐席数-最小
    public int freeAgentsMax;            // 空闲坐席数-最大
    public int freeAgents;            // 空闲坐席数
    public int transferQueue;         // 转人工排队数
    public int currentConcurrency;    // 当前并发
}
