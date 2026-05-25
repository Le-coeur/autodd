package com.example.autodd.test;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * 批次信息表：记录每次生成批次的元数据及生成结果统计。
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

    /** 生成结果统计：振铃挂断数量 */
    private Integer ringHangupCount;

    /** 生成结果统计：机器人挂断数量 */
    private Integer robotHangupCount;

    /** 生成结果统计：人工通话挂断数量 */
    private Integer talkHangupCount;

    /** 创建时间 */
    private Date createdAt;
}
