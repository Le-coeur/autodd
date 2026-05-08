package com.example.autodd.util;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.autodd.mapper.CustomerMapper;
import com.example.autodd.result.NodeState;
import com.example.autodd.test.Customer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class CalculateWindows {
    @Resource
    private CustomerMapper customerMapper;

    public NodeState getNodeState(Date nowDate, int statWindowSec, long batchId){
        //获取计算窗口内的客户数据，以时间，批次过滤
        Date windowBegin = new Date(nowDate.getTime() - TimeUnit.SECONDS.toMillis(statWindowSec));
        NodeState ns = new NodeState();
        log.debug("[CalculateWindows] 查询窗口统计，batchId={}, nowDate={}, windowBegin={}", batchId, nowDate, windowBegin);
        List<Customer> customers = customerMapper.selectList(
                new QueryWrapper<Customer>()
                        .eq("batch_id", batchId)
                        .gt("begin_time", windowBegin)   // 大于 windowBegin
                        .lt("begin_time", nowDate)
                        .orderByAsc("begin_time")        // 按 begin_time 升序排序
        );
        if (customers == null || customers.isEmpty()) {
            log.debug("[CalculateWindows] 窗口内无客户数据");
            return ns;
        }
        log.debug("[CalculateWindows] 窗口内客户总数={}", customers.size());
        int total = customers.size();//拨打总数
        int connectNum=0, transferNum=0;//接通数，触发转人工数
        int callingNum=0;//正在拨打的数量
        int endCallNum=0;//已拨打完的数量
        int talkingNum=0;//正在人工通话的数量
        double ringTimeSum=0,robotTimeSum=0;

        for (Customer ci: customers) {
            if (nowDate.before(ci.endTime)){//还在拨打中，占用并发
                callingNum++;
                long millisToAdd = Math.round((ci.ringTime + ci.robotTime) * 1000.0 );
                if((ci.state == Customer.PhoneState.talkHangup) && (new Date(ci.beginTime.getTime() + millisToAdd)).before(nowDate)){
                    //判断还在人工通话，占用坐席中
                    talkingNum++;
                }
            }else{//打完的，统计数量计算平均接通率、平均转人工率
                endCallNum++;
                switch (ci.state){
                    case ringHangup:
                        //未接通
                        ringTimeSum+=ci.ringTime;
                        break;
                    case robotHangup:
                        //接通但未转人工
                        connectNum++;//接通数增加
                        ringTimeSum+=ci.ringTime;
                        robotTimeSum+=ci.robotTime;
                        break;
                    case talkHangup:
                        //接通已转人工
                        connectNum++;//接通数增加
                        transferNum++;//转人工数增加
                        ringTimeSum+=ci.ringTime;
                        robotTimeSum+=ci.robotTime;
                        break;
                }
            }

        }

        ns.setNowTime(nowDate);
        ns.setCurrentConcurrency(callingNum);
        double avgConnectRote = (double) connectNum/total;
        ns.setAvgConnectRote(Math.round( avgConnectRote * 100.0) / 100.0);
        double avgTransferRote = (connectNum==0)? 0 : (double) transferNum/connectNum;
        ns.setAvgTransferRote(Math.round( avgTransferRote * 100.0) / 100.0);
        double avgRingTime = (endCallNum==0)? 0 : ringTimeSum/endCallNum;
        ns.setAvgRingTime(Math.round(avgRingTime * 100.0) / 100.0);
        double avgRobotTime = (endCallNum==0)? 0 : robotTimeSum/endCallNum;
        ns.setAvgRobotTime(Math.round(avgRobotTime * 100.0) / 100.0);
        ns.setBusyAgents(talkingNum);
        ns.setTotal(total);
        ns.setConnectNum(connectNum);
        ns.setTransferNum(transferNum);
        log.info("[CalculateWindows] 窗口统计完成，batchId={}, 总数={}, 接通={}, 转人工={}, 当前并发={}, 人工通话中={}, 平均接通率={}, 平均转人工率={}",
                batchId, total, connectNum, transferNum, callingNum, talkingNum, ns.avgConnectRote, ns.avgTransferRote);
        return ns;
    }
    public Date getBatchDate(long batchId) {
        Customer customer = customerMapper.selectOne(
                new QueryWrapper<Customer>()
                        .eq("batch_id", batchId)
                        .orderByAsc("begin_time")
                        .last("limit 1"));
        Date nowDate = customer != null ? customer.getBeginTime() : null;
        return nowDate;
    }
}
