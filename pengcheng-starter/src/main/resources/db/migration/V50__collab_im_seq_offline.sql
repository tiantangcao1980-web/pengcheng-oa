-- =============================================================
-- V50: 协作 IM 真生效 - 群消息 seq 与离线消息补偿
--
-- 背景：批次 2 任务 F2 (collab-checklist §3 / §4)：
--   1. 群消息 seq 字段已存在但 Service 层从未调用 nextSeq()，所有群消息 seq=0。
--      新实现按 group_{groupId} 维护一行 sys_chat_sequence。
--   2. sys_chat_offline_message 整库零引用；OfflineMessageService 接通后需要
--      合适的 (user_id, message_type, seq) 索引支撑增量拉取。
--
-- 兼容：MySQL 8.0 不支持 CREATE INDEX IF NOT EXISTS；用 INFORMATION_SCHEMA 查询 +
-- 动态 SQL 方式实现幂等。本仓 Flyway 9.x 默认禁用 mixedStatements 但会按分号拆语句，
-- 因此用 dynamic prepared statement 实现条件建索引。
-- =============================================================

-- 1) sys_chat_offline_message: 复合索引（拉取离线消息按 user + type + seq）
SET @idx1 := (
    SELECT COUNT(1) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_chat_offline_message'
      AND INDEX_NAME = 'idx_user_type_seq'
);
SET @sql1 := IF(@idx1 = 0,
    'ALTER TABLE `sys_chat_offline_message` ADD INDEX `idx_user_type_seq` (`user_id`, `message_type`, `seq`)',
    'SELECT 1');
PREPARE stmt1 FROM @sql1;
EXECUTE stmt1;
DEALLOCATE PREPARE stmt1;

-- 2) sys_chat_group_message: at_user_ids 前缀索引（"@我的消息"列表）
SET @idx2 := (
    SELECT COUNT(1) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_chat_group_message'
      AND INDEX_NAME = 'idx_at_user_ids'
);
SET @sql2 := IF(@idx2 = 0,
    'ALTER TABLE `sys_chat_group_message` ADD INDEX `idx_at_user_ids` (`at_user_ids`(64))',
    'SELECT 1');
PREPARE stmt2 FROM @sql2;
EXECUTE stmt2;
DEALLOCATE PREPARE stmt2;

-- 3) 预置每个群的序列号占位行，避免首次 sendMessage 触发 INSERT 竞争
INSERT IGNORE INTO `sys_chat_sequence` (`scope`, `current_seq`)
SELECT CONCAT('group_', g.id), 0
FROM `sys_chat_group` g
WHERE g.status = 1;
