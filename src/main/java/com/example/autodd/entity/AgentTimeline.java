package com.example.autodd.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 坐席状态时间线表：记录每个坐席在每次模拟中的状态切换时刻。
 * <p>
 * 在整个系统中的作用：
 * 为前端"坐席甘特图"提供基础数据，精确记录每个坐席何时空闲、何时繁忙、
 * 繁忙时服务了哪个客户。通过聚合 start_time 和 end_time 的差值，
 * 可计算每个坐席的繁忙率和整体繁忙率。
 */
@Data
@TableName("agent_timeline")
public class AgentTimeline {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联模拟ID */
    private Long simulationId;

    /** 坐席编号（0 ~ agents-1） */
    private Integer agentId;

    /**
     * 状态：0=空闲, 1=繁忙（通话中）
     */
    private Integer state;

    /** 状态开始时间（模拟时间） */
    private LocalDateTime startTime;

    /** 状态结束时间（模拟时间），NULL 表示持续到模拟结束 */
    private LocalDateTime endTime;

    /** 服务的客户在 batchData 中的索引（仅 state=1 时有值） */
    private Integer customerBatchIndex;

    /** 客户最终状态（talkHangup / queueHangup 等，仅 state=1 时有值） */
    private String customerState;

    /** 记录创建时间 */
    private LocalDateTime createdAt;
}
