-- 模拟结果存储与可视化分析 - 数据库建表语句
-- 执行方式：在 MySQL 中执行以下 SQL

CREATE TABLE IF NOT EXISTS `simulation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '模拟ID',
    `batch_id` BIGINT NOT NULL COMMENT '客户批次ID',
    `name` VARCHAR(100) DEFAULT '' COMMENT '模拟名称',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0=运行中, 1=已完成, 2=异常终止',
    `param_json` JSON NOT NULL COMMENT '任务参数快照',
    `result_json` JSON DEFAULT NULL COMMENT '结果快照',
    `agent_busy_rate` DECIMAL(5,2) DEFAULT NULL COMMENT '坐席整体繁忙率（0~1）',
    `started_at` DATETIME NOT NULL COMMENT '模拟开始时间',
    `ended_at` DATETIME DEFAULT NULL COMMENT '模拟结束时间',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    INDEX `idx_batch_id` (`batch_id`),
    INDEX `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模拟记录表';

CREATE TABLE IF NOT EXISTS `simulation_round` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `simulation_id` BIGINT NOT NULL COMMENT '关联模拟ID',
    `round_idx` INT NOT NULL COMMENT '轮次索引（从0开始）',
    `simulated_time` DATETIME NOT NULL COMMENT '该轮对应的模拟时间',
    `target_concurrency` INT NOT NULL COMMENT '该轮目标并发',
    `current_concurrency` INT NOT NULL DEFAULT 0 COMMENT '当前正在进行的通话总数',
    `dialing` INT NOT NULL DEFAULT 0 COMMENT '拨号中',
    `ringing` INT NOT NULL DEFAULT 0 COMMENT '振铃中',
    `robot` INT NOT NULL DEFAULT 0 COMMENT '机器人对话中',
    `queuing` INT NOT NULL DEFAULT 0 COMMENT '排队中',
    `talking` INT NOT NULL DEFAULT 0 COMMENT '人工通话中',
    `free_agents` INT NOT NULL DEFAULT 0 COMMENT '空闲坐席数',
    `busy_agents` INT NOT NULL DEFAULT 0 COMMENT '繁忙坐席数',
    `window_ended` INT NOT NULL DEFAULT 0 COMMENT '窗口内已结束通话数',
    `window_connect` INT NOT NULL DEFAULT 0 COMMENT '窗口内接通数',
    `window_transfer` INT NOT NULL DEFAULT 0 COMMENT '窗口内转人工触发数',
    `window_success` INT NOT NULL DEFAULT 0 COMMENT '窗口内转人工成功数',
    `avg_ring_time` DOUBLE DEFAULT 0 COMMENT '平均振铃时间',
    `avg_robot_time` DOUBLE DEFAULT 0 COMMENT '平均机器人时间',
    `decision_log` TEXT DEFAULT NULL COMMENT '该轮完整决策日志',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sim_round` (`simulation_id`, `round_idx`),
    INDEX `idx_sim_time` (`simulation_id`, `simulated_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模拟轮次快照表';

CREATE TABLE IF NOT EXISTS `agent_timeline` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `simulation_id` BIGINT NOT NULL COMMENT '关联模拟ID',
    `agent_id` INT NOT NULL COMMENT '坐席编号（0 ~ agents-1）',
    `state` TINYINT NOT NULL COMMENT '状态：0=空闲, 1=繁忙',
    `start_time` DATETIME NOT NULL COMMENT '状态开始时间（模拟时间）',
    `end_time` DATETIME DEFAULT NULL COMMENT '状态结束时间（模拟时间）',
    `customer_batch_index` INT DEFAULT NULL COMMENT '服务的客户在batchData中的索引',
    `customer_state` VARCHAR(20) DEFAULT NULL COMMENT '客户最终状态',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    INDEX `idx_sim_agent` (`simulation_id`, `agent_id`),
    INDEX `idx_sim_time` (`simulation_id`, `start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='坐席状态时间线表';
