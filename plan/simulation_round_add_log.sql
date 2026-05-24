-- simulation_round 表已包含 decision_log 字段，以下 SQL 用于确认字段存在（若不存在则添加）
-- 该字段在每轮决策后自动写入完整决策日志，用于历史回溯展示

SET @dbname = DATABASE();
SET @tablename = 'simulation_round';
SET @columnname = 'decision_log';

SET @sql = CONCAT(
    'SELECT COUNT(*) INTO @exists FROM information_schema.columns ',
    'WHERE table_schema = ? AND table_name = ? AND column_name = ?'
);
PREPARE stmt FROM @sql;
EXECUTE stmt USING @dbname, @tablename, @columnname;
DEALLOCATE PREPARE stmt;

SET @addsql = CONCAT(
    'ALTER TABLE ', @tablename,
    ' ADD COLUMN `decision_log` TEXT DEFAULT NULL COMMENT ''该轮完整决策日志（用于历史回溯）'''
);

SET @dosql = IF(@exists = 0, @addsql, 'SELECT ''decision_log 字段已存在，无需修改'' AS msg');
PREPARE stmt2 FROM @dosql;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;
