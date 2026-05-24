CREATE TABLE IF NOT EXISTS `simulation_agent_summary` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `simulation_id` BIGINT NOT NULL COMMENT '关联模拟ID',
    `agent_id` INT DEFAULT NULL COMMENT '坐席编号，NULL表示整体汇总',
    `total_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '总忙线时间(秒)',
    `max_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最长忙线时间(秒)',
    `min_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最短忙线时间(秒)',
    `avg_busy_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '平均忙线时间(秒)',
    `total_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '总空闲时间(秒)',
    `max_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最长空闲时间(秒)',
    `min_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '最短空闲时间(秒)',
    `avg_free_sec` DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '平均空闲时间(秒)',
    `busy_rate` DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '忙线率(百分比0-100)',
    `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sim_agent` (`simulation_id`, `agent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='坐席汇总统计表';
