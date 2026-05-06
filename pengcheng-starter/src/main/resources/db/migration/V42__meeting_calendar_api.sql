-- =============================================================================
-- V42: 会议日历 API 基础列与配置
-- =============================================================================
-- 修订历史：
--   - 原 V42 直接使用 `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` —— MySQL 8 不
--     支持该语法，导致迁移失败。
--   - 现改为 information_schema 检查 + PREPARE/EXECUTE 动态 SQL 模拟 IF NOT EXISTS，
--     幂等且兼容 MySQL 5.7/8.0。
--
-- 注意：sys_calendar_event 的 meeting_type/meeting_url/organizer_id 三列在 V34
--      （拼错为 calendar_event 已被 V45a 补齐）也会被尝试写入；这里再次 IF NOT
--      EXISTS 防御，跑过 V45a 后这里会全部 noop。
-- =============================================================================

-- ---- 1. sys_calendar_event ADD COLUMN meeting_type --------------------------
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

-- ---- 2. sys_calendar_event ADD COLUMN meeting_url ---------------------------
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

-- ---- 3. sys_calendar_event ADD COLUMN organizer_id --------------------------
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

-- ---- 4. sys_config_group meetingConfig --------------------------------------
INSERT INTO `sys_config_group` (`group_code`, `group_name`, `config_value`, `sort`, `status`, `remark`, `create_time`, `update_time`)
SELECT 'meetingConfig',
       '会议配置',
       '{"defaultReminder":15,"internalNotification":true,"email":false}',
       18,
       1,
       '会议日历提醒配置',
       NOW(),
       NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_config_group WHERE group_code = 'meetingConfig');
