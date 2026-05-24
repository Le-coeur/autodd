package com.example.autodd.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.autodd.entity.SimulationAgentSummary;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SimulationAgentSummaryMapper extends BaseMapper<SimulationAgentSummary> {

    @Select("SELECT * FROM simulation_agent_summary WHERE simulation_id = #{simulationId} ORDER BY agent_id")
    List<SimulationAgentSummary> selectBySimulationId(@Param("simulationId") Long simulationId);
}
