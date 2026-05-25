-- 为 batch_table 增加 config_json 字段，用于存储批次生成时的参数配置
ALTER TABLE `batch_table`
    ADD COLUMN `config_json` JSON DEFAULT NULL COMMENT '批次生成参数（接通率范围、通话时间范围等）';

-- 为 batch_table 增加生成结果统计字段
ALTER TABLE `batch_table`
    ADD COLUMN `ring_hangup_count` INT NOT NULL DEFAULT 0 COMMENT '振铃挂断数量',
    ADD COLUMN `robot_hangup_count` INT NOT NULL DEFAULT 0 COMMENT '机器人挂断数量',
    ADD COLUMN `talk_hangup_count` INT NOT NULL DEFAULT 0 COMMENT '人工通话挂断数量';
