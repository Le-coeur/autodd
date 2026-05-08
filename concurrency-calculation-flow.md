# 外呼并发智能调度计算流程图

本文档使用 Mermaid 流程图描述 `CalculateController.adjustConcurrency()` 方法的核心计算过程，适用于外呼并发智能调度系统。

---

## 1. 变量中英文对照表

| 英文变量名 | 中文含义 | 说明 |
|---|---|---|
| `tc` | `taskConfig` | 任务配置 |
| `cc` | `customerConfig` | 客户配置 |
| `rounds` | 总轮数 | 调度总轮次 |
| `initConcurrency` | 初始并发数 | 冷启动阶段的初始外呼并发 |
| `controlPeriodSec` | 控制周期(秒) | 每轮调度的时间间隔 |
| `statWindowSec` | 统计窗口(秒) | 获取窗口统计数据的时间范围 |
| `windowDate` | 当前窗口时间 | 本轮调度的目标时间点 |
| `ns` | `nodeState` | 节点状态 / 窗口统计结果 |
| `total` | 窗口内外呼总数 | 统计窗口内累计拨打的客户数量 |
| `connectNum` | 接通数 | 接通客户总数 |
| `transferNum` | 转人工数 | 触发转人工的客户数 |
| `busyAgents` | 人工服务中坐席数 | 当前正在通话的坐席数 |
| `freeAgents` | 空闲坐席数 | `agents - busyAgents`，可能为负数表示排队 |
| `currentConcurrency` | 当前并发数 | 当前正在拨打中的客户数 |
| `avgConnectRate` | 平均接通率 | 窗口内接通比例 |
| `avgTransferRate` | 平均转人工率 | 接通客户中转人工的比例 |
| `avgRingTime` | 平均振铃时间 | 客户振铃阶段的平均时长(秒) |
| `avgRobotTime` | 平均机器人通话时间 | 机器人对话阶段的平均时长(秒) |
| `demandRate` (D) | 需求比例 / 转人工需求比例 | `avgConnectRate × avgTransferRate` |
| `rawDelay` | 原始延迟 | `(avgRingTime + avgRobotTime) / controlPeriodSec` |
| `delayFactor` | 延迟压缩因子 | `rawDelay / (1 + rawDelay)`，压缩到 `[0,1)` |
| `delayDiscount` (M) | 折减系数 | `1 - delayFactor`，用于折减目标并发 |
| `demandRateAdjusted` (D') | 调整后需求比例 | `demandRate × (1 + k × rawDelay)`，需求放大 |
| `effectiveAgents` (S) | 可用坐席能力 | `max(freeAgents, 0)`，空闲坐席数取非负 |
| `targetConcurrency` | 目标并发(理论值) | 经延迟折减和外呼比例调整后的理论并发 |
| `alpha` (α) | 外呼比例系数 / 人工旋钮 | 人工调整外呼比例的乘数因子 |
| `minConcurrency` | 最小并发限制 | 并发下限保护值 |
| `maxConcurrencyCap` | 最大并发上限 | 并发上限保护值 |
| `beforeConcurrency` | 上一轮配置的并发数 | 上一轮的最终并发结果 |
| `upStep` | 上升步长上限 | 每轮最多上升的幅度，`max(before × 10%, 1)` |
| `downStep` | 下降步长上限 | 每轮最多下降的幅度，`max(before × 20%, 1)` |
| `newConcurrency` | 新并发数 | 经平滑调整和保护机制后的并发值 |
| `finalConcurrency` | 最终并发数 | 四舍五入后的最终目标并发 |
| `newCallNum` | 本轮新发起外呼数量 | `finalConcurrency - currentConcurrency` |
| `k` | 延迟补偿系数 | 控制延迟需求放大的强度 |

---

## 2. 计算流程图

```mermaid
flowchart TD
    Start([开始调度]) --> Init[初始化<br/>nowDate 启动时间<br/>taskConfig 任务配置<br/>customerConfig 客户配置]
    Init --> Loop{循环轮次<br/>i &lt; rounds 总轮数}

    Loop -->|是| CalcTime[计算当前窗口时间<br/>windowDate 当前窗口时间]
    CalcTime --> Branch{判断轮次阶段}

    %% 分支1: 冷启动第一轮
    Branch -->|i == 0| ColdStart[冷启动策略<br/>finalConcurrency = initConcurrency<br/>最终并发 = 初始并发数]
    ColdStart --> CreateCustomer[创建客户并入库<br/>createCu<br/>批次 = batchId]

    %% 分支2: 冷启动延续
    Branch -->|controlPeriod × i &lt; statWindow| ColdExtend[冷启动延续<br/>finalConcurrency = initConcurrency<br/>最终并发 = 初始并发数]
    ColdExtend --> QueryStats[查询窗口统计<br/>getNodeState<br/>窗口范围 = statWindowSec]
    QueryStats --> CreateCustomer

    %% 分支3: 自动调度
    Branch -->|其他| AutoStart[自动调度策略]
    AutoStart --> QueryStats2[查询窗口统计<br/>getNodeState<br/>获取 nodeState 节点状态]

    %% Step 1: 需求比例
    QueryStats2 --> Step1[Step1 计算需求比例 D<br/>demandRate = avgConnectRate × avgTransferRate<br/>平均接通率 × 平均转人工率]
    Step1 --> CheckD{demandRate &lt; 0.01?}
    CheckD -->|是| ForceD[强制设为 0.01]
    CheckD -->|否| Step2
    ForceD --> Step2

    %% Step 2&3: 延迟补偿
    Step2 --> Step23[Step2&3 延迟补偿<br/>rawDelay 原始延迟 = (avgRingTime + avgRobotTime) / controlPeriodSec<br/>delayFactor 延迟压缩因子 = rawDelay / (1 + rawDelay)<br/>delayDiscount M 折减系数 = 1 - delayFactor<br/>demandRateAdjusted D' 调整后需求 = demandRate × (1 + k × rawDelay)]

    %% Step 4: 可用坐席
    Step23 --> Step4[Step4 可用坐席能力 S<br/>effectiveAgents = max(freeAgents, 0)<br/>空闲坐席数取非负]

    %% Step 5: 理论目标并发
    Step4 --> Step5[Step5 理论目标并发<br/>targetConcurrency = S / D'<br/>可用坐席 / 调整后需求<br/>× delayDiscount M 延迟折减<br/>× alpha α 外呼比例]

    %% Step 6: 范围限制
    Step5 --> Step6[Step6 范围限制<br/>targetConcurrency ∈ [minConcurrency 最小并发, maxConcurrencyCap 最大并发]]

    %% Step 7: 平滑调整
    Step6 --> Step7[Step7 平滑调整<br/>upStep 上升步长 = max(beforeConcurrency × 10%, 1)<br/>downStep 下降步长 = max(beforeConcurrency × 20%, 1)<br/>newConcurrency 新并发 = beforeConcurrency ± min(差值, 步长)]

    %% Step 8: 保护机制
    Step7 --> Step8[Step8 保护机制<br/>排队保护: freeAgents &lt; 0 则 ×0.7<br/>坐席不足保护: 0 ≤ freeAgents ≤ reserveAgents 则限制为 beforeConcurrency × 0.8]

    %% Step 9: 兜底
    Step8 --> Step9[Step9 兜底限制<br/>newConcurrency &lt; 1 则兜底为 1<br/>newConcurrency = max(minConcurrency 最小并发, newConcurrency)]
    Step9 --> Round[四舍五入<br/>finalConcurrency 最终并发 = round(newConcurrency)]

    %% 新外呼数
    Round --> NewCall[计算新外呼数<br/>newCallNum = finalConcurrency - currentConcurrency]
    NewCall --> NeedCall{newCallNum &gt; 0?}
    NeedCall -->|是| CreateCustomer2[创建客户并入库<br/>createCu<br/>数量 = newCallNum]
    NeedCall -->|否| SkipCall[无新发起外呼]
    CreateCustomer2 --> SaveBefore
    SkipCall --> SaveBefore

    %% 保存并循环
    SaveBefore[保存本轮并发<br/>beforeConcurrency = finalConcurrency<br/>记录结果和日志] --> Loop

    Loop -->|否| End([结束调度<br/>返回 CalculateResult<br/>包含并发结果和日志])

    %% 子图标注
    subgraph AutoSchedule [自动调度策略核心逻辑]
        direction TB
        QueryStats2
        Step1
        CheckD
        ForceD
        Step23
        Step4
        Step5
        Step6
        Step7
        Step8
        Step9
        Round
        NewCall
        NeedCall
        CreateCustomer2
        SkipCall
    end
```

---

## 3. 关键公式速查

```
demandRate         = avgConnectRate × avgTransferRate
rawDelay           = (avgRingTime + avgRobotTime) / controlPeriodSec
delayFactor        = rawDelay / (1 + rawDelay)
delayDiscount (M)  = 1 - delayFactor
demandRateAdj (D') = demandRate × (1 + k × rawDelay)

targetConcurrency  = max(freeAgents, 0) / D' × M × α
                   ↓ 限制范围 [minConcurrency, maxConcurrencyCap]
                   ↓ 平滑调整 (± upStep / downStep)
                   ↓ 保护机制 (排队×0.7, 坐席不足限制)
                   ↓ 兜底 max(minConcurrency, 1)
finalConcurrency   = round(newConcurrency)
newCallNum         = finalConcurrency - currentConcurrency
```

---

## 4. 说明

- 流程图对应源码位置：`src/main/java/com/example/autodd/control/CalculateController.java`
- 冷启动阶段（前 `statWindowSec` 秒内）直接沿用 `initConcurrency` 初始并发数，不做自动调度计算。
- 自动调度阶段每轮都会根据窗口统计数据重新计算目标并发，并通过平滑调整和保护机制防止并发剧烈波动。
- `upStep` / `downStep` 设置了最小值 1.0，防止小基数（如并发=2）时出现因 `Math.round` 四舍五入导致的上升死锁。
