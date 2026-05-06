-- =============================================================================
-- V45a: 补救 V34__meeting_enhance.sql 表名拼写错误
-- =============================================================================
-- 背景：
--   V34 第 48-52 行 ALTER TABLE `calendar_event` 写错了表名，实际表是
--   `sys_calendar_event`（V17 创建）。线上 prod 部署时 V34 失败 success=0，
--   导致 V35-V44 全部卡住。详见 doc/audit/runtime-verify-2026-05-05.md。
--
--   由于 V34 已被部署到 prod 且 checksum 已被记录在 flyway_schema_history，
--   不能直接改 V34 源文件（否则 Flyway validate 会拒绝；除非 flyway repair）。
--
-- 修法：保持 V34 源文件不动，本迁移用 IF NOT EXISTS 风格补齐 V34 的目标动作：
--   1) 给 sys_calendar_event 加 4 列（meeting_type / meeting_url / organizer_id /
--      reminder_minutes），使用 information_schema 检查避免重复添加（MySQL 8 没有
--      ADD COLUMN IF NOT EXISTS 语法）。
--   2) INSERT meetingConfig 到 sys_config_group，IF NOT EXISTS。
--
-- 幂等：列已存在/记录已存在时全部 noop。
-- =============================================================================

-- ---- 1. sys_calendar_event 加 meeting_type ---------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_calendar_event'
    AND COLUMN_NAME = 'meeting_type'
);
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE `sys_calendar_event` ADD COLUMN `meeting_type` tinyint DEFAULT 1 COMMENT ''会议类型：1-普通会议 2-视频会 3-电话会''',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---- 2. sys_calendar_event 加 meeting_url ----------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_calendar_event'
    AND COLUMN_NAME = 'meeting_url'
);
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE `sys_calendar_event` ADD COLUMN `meeting_url` varchar(500) DEFAULT NULL COMMENT ''视频会议链接''',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---- 3. sys_calendar_event 加 organizer_id ---------------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_calendar_event'
    AND COLUMN_NAME = 'organizer_id'
);
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE `sys_calendar_event` ADD COLUMN `organizer_id` bigint DEFAULT NULL COMMENT ''组织者 ID''',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---- 4. sys_calendar_event 加 reminder_minutes -----------------------------
SET @col_exists := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'sys_calendar_event'
    AND COLUMN_NAME = 'reminder_minutes'
);
SET @sql := IF(@col_exists = 0,
  'ALTER TABLE `sys_calendar_event` ADD COLUMN `reminder_minutes` int DEFAULT 15 COMMENT ''提前提醒分钟数''',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ---- 5. sys_config_group 注入 meetingConfig --------------------------------
INSERT INTO `sys_config_group` (`group_code`, `group_name`, `config_value`, `sort`, `status`, `remark`, `create_time`, `update_time`)
SELECT 'meetingConfig',
       '会议配置',
       '{"defaultReminder":15,"maxParticipants":50,"allowExternal":false}',
       18,
       1,
       '会议系统配置（V34 拼错表名后通过 V45a 补齐）',
       NOW(),
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_config_group WHERE group_code = 'meetingConfig');
