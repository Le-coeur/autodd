package com.example.autodd.test;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * 批次信息表：记录每次生成批次的元数据。
 */
@Data
@TableName("batch_table")
public class Batch {
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 批次ID（与 customer_call.batch_id 对应） */
    private Long batchId;

    /** 批次名字 */
    private String batchName;

    /** 该批次的客户数量 */
    private Integer count;

    /** 批次生成参数（JSON格式：接通率范围、通话时间范围等） */
    private String configJson;

    /** 创建时间 */
    private Date createdAt;
}
