package com.example.autodd.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.autodd.entity.AgentTimeline;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 坐席状态时间线表 Mapper。
 */
@Mapper
public interface AgentTimelineMapper extends BaseMapper<AgentTimeline> {

    /**
     * 查询某次模拟中每个坐席的繁忙总秒数（仅统计已结束时段）。
     *
     * @param simulationId 模拟ID
     * @return 每个坐席的统计结果：agent_id, busy_seconds
     */
    @Select("SELECT agent_id, " +
            "  COALESCE(SUM(TIMESTAMPDIFF(SECOND, start_time, end_time)), 0) AS busy_seconds " +
            "FROM agent_timeline " +
            "WHERE simulation_id = #{simulationId} AND state = 1 AND end_time IS NOT NULL " +
            "GROUP BY agent_id " +
            "ORDER BY agent_id")
    List<Map<String, Object>> selectAgentBusyStats(@Param("simulationId") Long simulationId);
}
