-- 为 batch_table 增加 config_json 字段，用于存储批次生成时的参数配置
ALTER TABLE `batch_table`
    ADD COLUMN `config_json` JSON DEFAULT NULL COMMENT '批次生成参数（接通率范围、通话时间范围等）';
