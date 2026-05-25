package com.example.autodd.service;

import com.example.autodd.dto.RoundSnapshot;
import com.example.autodd.entity.AgentTimeline;
import com.example.autodd.entity.SimulationRound;
import com.example.autodd.mapper.AgentTimelineMapper;
import com.example.autodd.mapper.SimulationRoundMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.*;

/**
 * 模拟数据收集器：负责异步收集每轮快照和坐席时间线，并批量写入数据库。
 * <p>
 * 在整个系统中的作用：
 * 作为 {@link SimulationScheduler} 与数据库之间的缓冲层，避免每轮决策都同步写 DB 拖慢调度节奏。
 * 采用"内存队列 + 后台批量 flush"的策略：
 * <ul>
 *   <li>轮次快照：先进入 {@link BlockingQueue}，后台线程每 1 秒批量写入 simulation_round；</li>
 *   <li>坐席时间线：数据量小，实时直接写入 agent_timeline。</li>
 * </ul>
 * <p>
 * 线程安全性：BlockingQueue 是线程安全的，后台单线程消费；agent_timeline 直接写入，Mapper 由 MyBatis 保证线程安全。
 */
@Slf4j
@Component
public class SimulationDataCollector {

    @Resource
    private SimulationRoundMapper simulationRoundMapper;

    @Resource
    private AgentTimelineMapper agentTimelineMapper;

    /** 轮次快照队列 */
    private final BlockingQueue<RoundSnapshot> roundQueue = new LinkedBlockingQueue<>();
    /** 后台 flush 线程池 */
    private final ScheduledExecutorService flushExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "simulation-data-flush");
        t.setDaemon(true);
        return t;
    });

    /** 当前正在收集的模拟ID */
    private volatile Long currentSimulationId = null;
    /** 是否已启动后台 flush */
    private volatile boolean flushStarted = false;

    /**
     * 开始一次新的模拟数据收集。
     *
     * @param simulationId 模拟ID
     */
    public void start(Long simulationId) {
        this.currentSimulationId = simulationId;
        roundQueue.clear();
        if (!flushStarted) {
            flushStarted = true;
            flushExecutor.scheduleAtFixedRate(this::flushRounds, 1, 1, TimeUnit.SECONDS);
        }
        log.info("[SimulationDataCollector] 开始收集模拟数据, simulationId={}", simulationId);
    }

    /**
     * 结束数据收集，强制 flush 剩余数据，并关闭所有未结束的时间线记录（空闲+繁忙）。
     *
     * @param endTime 模拟结束时间（用于补齐未结束的记录）
     */
    public void stop(LocalDateTime endTime) {
        flushRounds();
        // 关闭当前模拟所有未结束的时间线记录（state=0 和 state=1）
        if (currentSimulationId != null && endTime != null) {
            try {
                for (int state : new int[]{0, 1}) {
                    List<AgentTimeline> openList = agentTimelineMapper.selectList(
                            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AgentTimeline>()
                                    .eq("simulation_id", currentSimulationId)
                                    .eq("state", state)
                                    .isNull("end_time")
                    );
                    for (AgentTimeline record : openList) {
                        record.setEndTime(endTime);
                        agentTimelineMapper.updateById(record);
                    }
                }
            } catch (Exception e) {
                log.error("[SimulationDataCollector] 关闭未结束时间线记录失败", e);
            }
        }
        this.currentSimulationId = null;
        log.info("[SimulationDataCollector] 停止收集模拟数据");
    }

    /**
     * 收集一轮快照数据。
     *
     * @param snapshot 轮次快照
     */
    public void collectRound(RoundSnapshot snapshot) {
        if (currentSimulationId == null) return;
        roundQueue.offer(snapshot);
    }

    /**
     * 记录坐席变为繁忙状态。先关闭上一个空闲记录，再插入繁忙记录。
     *
     * @param agentId         坐席编号
     * @param simulatedTime   模拟时间
     * @param customerIndex   客户索引
     */
    public void recordAgentBusy(int agentId, Date simulatedTime, int customerIndex) {
        if (currentSimulationId == null) return;
        LocalDateTime startTime = toLocalDateTime(simulatedTime);

        // 关闭该坐席上一个未结束的空闲记录
        try {
            List<AgentTimeline> freeList = agentTimelineMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AgentTimeline>()
                            .eq("simulation_id", currentSimulationId)
                            .eq("agent_id", agentId)
                            .eq("state", 0)
                            .isNull("end_time")
                            .orderByDesc("start_time")
                            .last("limit 1")
            );
            if (!freeList.isEmpty()) {
                AgentTimeline free = freeList.get(0);
                free.setEndTime(startTime);
                agentTimelineMapper.updateById(free);
            }
        } catch (Exception e) {
            log.error("[SimulationDataCollector] 关闭空闲记录失败", e);
        }

        AgentTimeline timeline = new AgentTimeline();
        timeline.setSimulationId(currentSimulationId);
        timeline.setAgentId(agentId);
        timeline.setState(1);
        timeline.setStartTime(startTime);
        timeline.setCustomerBatchIndex(customerIndex);
        try {
            agentTimelineMapper.insert(timeline);
        } catch (Exception e) {
            log.error("[SimulationDataCollector] 插入 agent_timeline 失败", e);
        }
    }

    /**
     * 记录坐席变为空闲状态。先关闭上一个繁忙记录（更新 end_time 和 customer_state），再插入空闲记录。
     *
     * @param agentId       坐席编号
     * @param simulatedTime 模拟时间
     * @param customerState 客户最终状态
     */
    public void recordAgentFree(int agentId, Date simulatedTime, String customerState) {
        if (currentSimulationId == null) return;
        LocalDateTime endTime = toLocalDateTime(simulatedTime);

        try {
            // 1. 关闭上一个繁忙记录
            List<AgentTimeline> busyList = agentTimelineMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AgentTimeline>()
                            .eq("simulation_id", currentSimulationId)
                            .eq("agent_id", agentId)
                            .eq("state", 1)
                            .isNull("end_time")
                            .orderByDesc("start_time")
                            .last("limit 1")
            );
            if (!busyList.isEmpty()) {
                AgentTimeline busy = busyList.get(0);
                busy.setEndTime(endTime);
                busy.setCustomerState(customerState);
                agentTimelineMapper.updateById(busy);
            }

            // 2. 插入新的空闲记录
            AgentTimeline free = new AgentTimeline();
            free.setSimulationId(currentSimulationId);
            free.setAgentId(agentId);
            free.setState(0);
            free.setStartTime(endTime);
            agentTimelineMapper.insert(free);
        } catch (Exception e) {
            log.error("[SimulationDataCollector] 更新 agent_timeline 失败", e);
        }
    }

    /**
     * 批量 flush 轮次快照队列到数据库。
     */
    private void flushRounds() {
        if (currentSimulationId == null) return;

        List<RoundSnapshot> batch = new ArrayList<>();
        roundQueue.drainTo(batch, 100); // 每次最多处理 100 条
        if (batch.isEmpty()) return;

        List<SimulationRound> entities = new ArrayList<>();
        for (RoundSnapshot snapshot : batch) {
            SimulationRound r = new SimulationRound();
            r.setSimulationId(currentSimulationId);
            r.setRoundIdx(snapshot.getRoundIdx());
            r.setSimulatedTime(snapshot.getSimulatedTime());
            r.setTargetConcurrency(snapshot.getTargetConcurrency());
            r.setCurrentConcurrency(snapshot.getCurrentConcurrency());
            r.setDialing(snapshot.getDialing());
            r.setRinging(snapshot.getRinging());
            r.setRobot(snapshot.getRobot());
            r.setQueuing(snapshot.getQueuing());
            r.setTalking(snapshot.getTalking());
            r.setFreeAgents(snapshot.getFreeAgents());
            r.setBusyAgents(snapshot.getBusyAgents());
            r.setWindowEnded(snapshot.getWindowEnded());
            r.setWindowConnect(snapshot.getWindowConnect());
            r.setWindowTransfer(snapshot.getWindowTransfer());
            r.setWindowSuccess(snapshot.getWindowSuccess());
            r.setAvgRingTime(snapshot.getAvgRingTime());
            r.setAvgRobotTime(snapshot.getAvgRobotTime());
            r.setDecisionLog(snapshot.getDecisionLog());
            entities.add(r);
        }

        try {
            // MyBatis-Plus 没有内置批量插入，逐条插入（小数据量可接受）
            // 如需高性能，可后续改为 XML 批量 insert
            for (SimulationRound r : entities) {
                simulationRoundMapper.insert(r);
            }
        } catch (Exception e) {
            log.error("[SimulationDataCollector] 批量写入 simulation_round 失败", e);
        }
    }

    private LocalDateTime toLocalDateTime(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
    }
}
