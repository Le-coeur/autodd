package com.example.autodd.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.autodd.test.Batch;
import org.apache.ibatis.annotations.Mapper;

/**
 * 批次信息表 Mapper。
 */
@Mapper
public interface BatchMapper extends BaseMapper<Batch> {
}
