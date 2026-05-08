package com.example.autodd.test;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

@Data
@TableName("customer_call")
public class Customer {
    //外呼发起 → 振铃 → 接通并机器人对话 → 触发转人工 → 转人工等待 → 坐席接听 → 通话结束
    public enum PhoneState{
        Begin,//开始拨打
        ring,//振铃中
        robot,//机器人对话中
        queue,//排队转人工中
        talk,//人工通话中
        ringHangup,//振铃挂断
        robotHangup,//机器人挂断
        queueHangup,//排队挂断
        talkHangup//人工对话挂断
    }

    @TableId(type = IdType.AUTO)
    public int id;//客户id

    public long batchId;//计算批次Id
    public PhoneState state;// 通话状态

    public Date beginTime; //拨打时间
    public double ringTime; //振铃时间
    public double robotTime; //机器人通话时间
    public double queueTime; //排队等待时间
    public double talkTime; //与坐席通话时间

    public Date endTime; //拨打结束时间

}
