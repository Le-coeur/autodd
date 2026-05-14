package com.example.autodd.config;

import lombok.Data;

@Data
public class TaskConfig {
    // ==================== 任务参数 ====================
    public int minConcurrency = 5;//最小并发数
    public int maxConcurrencyCap = 500;//最大并发数
    public int initConcurrency = 20;//初始并发数
    public int controlPeriodSec = 10;// 控制周期（秒）
    public int statWindowSec = 60;// 统计窗口（秒）
    public  int agents = 30;// 坐席总数
    public int reserveAgents = 10;// 冗余坐席数
    public double alpha = 1.0;// 外呼比例（人工旋钮）
    public double k = 0.7;// 延迟放大经验系数
    public int coldStartThreshold = 50;// 冷启动样本阈值
    public int rounds = 1;//模拟计算轮次
    public int beforeConcurrency = 0;//上轮窗口计算的目标并发值,初始值是initConcurrency
    public long batchId; // 批次id
}
