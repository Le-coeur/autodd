package com.example.autodd.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.autodd.test.Customer;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface CustomerMapper extends BaseMapper<Customer> {
    int insertBatch(@Param("list") List<Customer> list);
}
