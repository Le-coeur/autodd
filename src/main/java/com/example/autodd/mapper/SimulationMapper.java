package com.example.autodd.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.autodd.entity.Simulation;
import org.apache.ibatis.annotations.Mapper;

/**
 * 模拟记录表 Mapper。
 */
@Mapper
public interface SimulationMapper extends BaseMapper<Simulation> {
}
