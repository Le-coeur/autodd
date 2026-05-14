package com.example.autodd.dto;

import lombok.Data;

/**
 * 生成批次响应 DTO。
 */
@Data
public class GenerateBatchResponse {

    /** 生成的批次ID */
    private Long batchId;

    /** 批次名字 */
    private String batchName;

    /** 总生成数量 */
    private Integer count;

    /** 振铃挂断数量 */
    private Integer ringHangupCount;

    /** 机器人挂断数量 */
    private Integer robotHangupCount;

    /** 人工通话挂断数量 */
    private Integer talkHangupCount;
}
