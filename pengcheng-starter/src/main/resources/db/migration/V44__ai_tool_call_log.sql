-- =====================================================================
-- V44: AI 工具调用审计日志（ai_tool_call_log）
--
-- 说明：原始 DDL 位于 sql/V4__ai_tool_audit.sql，但 Flyway 实际加载路径为
--       pengcheng-starter/src/main/resources/db/migration/，sql/V*.sql 整组
--       未被加载。本迁移将该建表 SQL 收口到 Flyway 主路径。
--
-- 注：V42/V43 已被批次 2/3 预占，本任务（批次 1 · 任务 E1）使用 V44。
--    若该表已通过手工执行预先存在，使用 IF NOT EXISTS 保持幂等。
-- =====================================================================

CREATE TABLE IF NOT EXISTS `ai_tool_call_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `tool_name` VARCHAR(64) NOT NULL COMMENT '工具名称',
  `scene` VARCHAR(16) NOT NULL COMMENT '调用场景: APP/ADMIN',
  `intent` VARCHAR(32) NOT NULL COMMENT '意图路由',
  `conversation_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '会话ID',
  `user_id` BIGINT NULL DEFAULT NULL COMMENT '调用用户ID',
  `role_codes` VARCHAR(255) NULL DEFAULT NULL COMMENT '角色编码列表(逗号分隔)',
  `request_summary` VARCHAR(500) NULL DEFAULT NULL COMMENT '请求摘要',
  `response_summary` VARCHAR(500) NULL DEFAULT NULL COMMENT '响应摘要',
  `success` TINYINT NOT NULL DEFAULT 1 COMMENT '是否成功: 1成功 0失败',
  `latency_ms` BIGINT NULL DEFAULT NULL COMMENT '耗时(ms)',
  `call_chain` VARCHAR(255) NULL DEFAULT NULL COMMENT '调用链摘要',
  `error_message` VARCHAR(500) NULL DEFAULT NULL COMMENT '错误信息',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  INDEX `idx_tool_scene_time` (`tool_name`, `scene`, `create_time`),
  INDEX `idx_conversation` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI工具调用审计日志';
