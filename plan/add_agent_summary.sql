-- ============================================
-- 坐席汇总统计表：全新建表语句（推荐新环境使用）
-- ============================================
CREATE TABLE IF NOT EXISTS `simulation_agent_summary` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `simulation_id` BIGINT NOT NULL COMMENT '关联模拟ID',
    `agent_id` INT DEFAULT NULL COMMENT '坐席编号，NULL表示整体汇总',
    `total_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '总忙线时间(秒)',
    `max_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最长忙线时间(秒)',
    `avg_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '平均忙线时间(秒) — 段加权：总繁忙时长 / 总繁忙段数',
    `total_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '总空闲时间(秒)',
    `max_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最长空闲时间(秒)',
    `avg_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '平均空闲时间(秒) — 段加权：总空闲时长 / 总空闲段数',
    `busy_rate` DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '忙线率(百分比0-100)',

    -- 运营指标（agent_id != null 时有效；整体汇总时部分字段复用为平均值）
    `calls_handled` INT NOT NULL DEFAULT 0 COMMENT '服务客户数（繁忙段数）',
    `first_response_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '首次响应等待时间（秒）',
    `max_consecutive_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最大连续空闲时长（秒）',
    `transfer_success_rate` DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '转人工成功率（百分比）',

    -- 整体汇总特有：各坐席平均通话/空闲时长的算术平均
    `avg_busy_sec_by_agent` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '各坐席平均通话时长的算术平均（秒）',
    `avg_free_sec_by_agent` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '各坐席平均空闲时长的算术平均（秒）',

    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sim_agent` (`simulation_id`, `agent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='坐席汇总统计表';

-- ============================================
-- 存量环境升级脚本（如已存在旧表结构，按顺序执行以下 ALTER）
-- ============================================
-- 1. 删除无统计意义的 min 字段
-- ALTER TABLE simulation_agent_summary
--     DROP COLUMN min_busy_sec,
--     DROP COLUMN min_free_sec;

-- 2. 补充运营指标及口径区分字段
-- ALTER TABLE simulation_agent_summary
--     ADD COLUMN calls_handled INT NOT NULL DEFAULT 0 COMMENT '服务客户数（繁忙段数）',
--     ADD COLUMN first_response_sec DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '首次响应等待时间（秒）',
--     ADD COLUMN max_consecutive_free_sec DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最大连续空闲时长（秒）',
--     ADD COLUMN transfer_success_rate DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '转人工成功率（百分比）',
--     ADD COLUMN avg_busy_sec_by_agent DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '各坐席平均通话时长的算术平均（秒）',
--     ADD COLUMN avg_free_sec_by_agent DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '各坐席平均空闲时长的算术平均（秒）';
