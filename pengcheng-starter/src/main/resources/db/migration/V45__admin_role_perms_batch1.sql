-- =============================================================================
-- V45: 给 super-admin 角色（sys_role.id=1, code='admin'）补齐批次 1 新增的所有权限码
-- =============================================================================
-- 背景：
--   批次 1（A1 base + E1 ai）在 13 + 9 个 Controller 上补全了 @SaCheckPermission，
--   但所对应的权限码并没有写入 sys_menu。运行时 admin 登录后立即看到红色 403 toast。
--
-- 修法（最小侵入）：
--   SysUserServiceImpl#getPermissions(userId) 已经实现了 super-admin 全权限：
--       if (roleCodes.contains("admin")) return menuMapper.selectAllPermissions();
--   selectAllPermissions() = SELECT DISTINCT permission FROM sys_menu
--                           WHERE status=1 AND deleted=0 AND permission IS NOT NULL AND permission != '';
--   所以**只需把新权限码作为按钮型菜单 (type=3) 写入 sys_menu**，admin 自动拿到。
--
--   为了不污染左侧菜单视图（type=2 才会显示在侧边栏），全部以 type=3 + 隐藏目录承载。
--   先建一个隐藏的"权限钩子"目录（visible=0, status=1），然后把全部权限按钮挂在下面。
--
-- 防重：
--   全部使用 INSERT ... SELECT ... WHERE NOT EXISTS (按 permission 字段判重)。
--   重复跑该迁移 = no-op。
-- =============================================================================

-- ----------------------------------------------------------------------------
-- 1. 创建隐藏目录"权限钩子(批次1)"作为按钮父节点
-- ----------------------------------------------------------------------------
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT 0, '权限钩子(批次1)', 1, '', NULL, NULL, NULL, 999, 0, 1, 0, 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM sys_menu WHERE name = '权限钩子(批次1)' AND parent_id = 0 AND deleted = 0
);

-- ----------------------------------------------------------------------------
-- 2. 通用宏：把 permission code 作为 type=3 按钮塞进上述隐藏目录
--    使用 INSERT...SELECT...WHERE NOT EXISTS 防重
-- ----------------------------------------------------------------------------

-- 2.1 system:org:invite:* （组织邀请，OrgInviteController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'invite-list', 3, NULL, NULL, 'system:org:invite:list', NULL, 1, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'system:org:invite:list' AND deleted = 0);
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'invite-create', 3, NULL, NULL, 'system:org:invite:create', NULL, 2, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'system:org:invite:create' AND deleted = 0);
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'invite-revoke', 3, NULL, NULL, 'system:org:invite:revoke', NULL, 3, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'system:org:invite:revoke' AND deleted = 0);

-- 2.2 system:smart-table:* （智能表格 SmartTableController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('st-', code), 3, NULL, NULL, code, NULL, 100, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:smart-table:list'             AS code UNION ALL
  SELECT 'system:smart-table:get'              UNION ALL
  SELECT 'system:smart-table:create'           UNION ALL
  SELECT 'system:smart-table:update'           UNION ALL
  SELECT 'system:smart-table:delete'           UNION ALL
  SELECT 'system:smart-table:field:list'       UNION ALL
  SELECT 'system:smart-table:field:create'     UNION ALL
  SELECT 'system:smart-table:field:update'     UNION ALL
  SELECT 'system:smart-table:field:delete'     UNION ALL
  SELECT 'system:smart-table:record:list'      UNION ALL
  SELECT 'system:smart-table:record:create'    UNION ALL
  SELECT 'system:smart-table:record:update'    UNION ALL
  SELECT 'system:smart-table:record:delete'    UNION ALL
  SELECT 'system:smart-table:view:list'        UNION ALL
  SELECT 'system:smart-table:view:create'      UNION ALL
  SELECT 'system:smart-table:view:update'      UNION ALL
  SELECT 'system:smart-table:view:delete'      UNION ALL
  SELECT 'system:smart-table:template:list'    UNION ALL
  SELECT 'system:smart-table:template:create'  UNION ALL
  SELECT 'system:smart-table:template:update'  UNION ALL
  SELECT 'system:smart-table:template:delete'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.3 system:doc:* （云文档 DocController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('doc-', code), 3, NULL, NULL, code, NULL, 200, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:doc:list'              AS code UNION ALL
  SELECT 'system:doc:get'               UNION ALL
  SELECT 'system:doc:create'            UNION ALL
  SELECT 'system:doc:update'            UNION ALL
  SELECT 'system:doc:delete'            UNION ALL
  SELECT 'system:doc:export'            UNION ALL
  SELECT 'system:doc:space:list'        UNION ALL
  SELECT 'system:doc:space:create'      UNION ALL
  SELECT 'system:doc:space:update'      UNION ALL
  SELECT 'system:doc:space:delete'      UNION ALL
  SELECT 'system:doc:version:list'      UNION ALL
  SELECT 'system:doc:version:restore'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.4 system:calendar:* （销售/会议日历 CalendarController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('cal-', code), 3, NULL, NULL, code, NULL, 300, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:calendar:list'    AS code UNION ALL
  SELECT 'system:calendar:create'  UNION ALL
  SELECT 'system:calendar:update'  UNION ALL
  SELECT 'system:calendar:delete'  UNION ALL
  SELECT 'system:calendar:team'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.5 system:todo:* （待办事项 TodoController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('todo-', code), 3, NULL, NULL, code, NULL, 400, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:todo:list'      AS code UNION ALL
  SELECT 'system:todo:create'    UNION ALL
  SELECT 'system:todo:update'    UNION ALL
  SELECT 'system:todo:delete'    UNION ALL
  SELECT 'system:todo:complete'  UNION ALL
  SELECT 'system:todo:cancel'    UNION ALL
  SELECT 'system:todo:extract'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.6 system:channel:* （渠道推送 ChannelController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('ch-', code), 3, NULL, NULL, code, NULL, 500, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:channel:list'      AS code UNION ALL
  SELECT 'system:channel:save'      UNION ALL
  SELECT 'system:channel:delete'    UNION ALL
  SELECT 'system:channel:toggle'    UNION ALL
  SELECT 'system:channel:test'      UNION ALL
  SELECT 'system:channel:broadcast' UNION ALL
  SELECT 'system:channel:log'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.7 system:config:* （配置中心 SysConfigGroupController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('cfg-', code), 3, NULL, NULL, code, NULL, 600, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:config:list'           AS code UNION ALL
  SELECT 'system:config:get'            UNION ALL
  SELECT 'system:config:save'           UNION ALL
  SELECT 'system:config:test-payment'   UNION ALL
  SELECT 'system:config:test-email'     UNION ALL
  SELECT 'system:config:generate-keys'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.8 system:meeting:* （会议日历 MeetingCalendarController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('mt-', code), 3, NULL, NULL, code, NULL, 700, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'system:meeting:list'    AS code UNION ALL
  SELECT 'system:meeting:get'     UNION ALL
  SELECT 'system:meeting:create'  UNION ALL
  SELECT 'system:meeting:update'  UNION ALL
  SELECT 'system:meeting:cancel'  UNION ALL
  SELECT 'system:meeting:minutes' UNION ALL
  SELECT 'system:meeting:config'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.9 system:crypto:decrypt （CryptoController.decrypt — A1 把它从免登录列表移出后）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'crypto-decrypt', 3, NULL, NULL, 'system:crypto:decrypt', NULL, 800, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'system:crypto:decrypt' AND deleted = 0);

-- 2.10 monitor:heartbeat:* （HeartbeatController）+ monitor:dashboard:list（DashboardController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('mon-', code), 3, NULL, NULL, code, NULL, 900, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'monitor:heartbeat:list'   AS code UNION ALL
  SELECT 'monitor:heartbeat:run'    UNION ALL
  SELECT 'monitor:heartbeat:handle' UNION ALL
  SELECT 'monitor:dashboard:list'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.11 ai:mcp:* （MCP 工具 — McpServerController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('ai-', code), 3, NULL, NULL, code, NULL, 1000, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'ai:mcp:read'    AS code UNION ALL
  SELECT 'ai:mcp:execute'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.12 ai:knowledge:* （AiKnowledgeController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('ai-', code), 3, NULL, NULL, code, NULL, 1100, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'ai:knowledge:read'  AS code UNION ALL
  SELECT 'ai:knowledge:edit'  UNION ALL
  SELECT 'ai:knowledge:query'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.13 ai:memory:* （AiMemoryController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('ai-', code), 3, NULL, NULL, code, NULL, 1200, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'ai:memory:read' AS code UNION ALL
  SELECT 'ai:memory:edit'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.14 ai:config:* （AiConfigController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'ai-config-read', 3, NULL, NULL, 'ai:config:read', NULL, 1300, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'ai:config:read' AND deleted = 0);

-- 2.15 ai:analysis:read（AiAnalysisController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'ai-analysis-read', 3, NULL, NULL, 'ai:analysis:read', NULL, 1400, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'ai:analysis:read' AND deleted = 0);

-- 2.16 ai:content:generate（AiContentController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'ai-content-generate', 3, NULL, NULL, 'ai:content:generate', NULL, 1500, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'ai:content:generate' AND deleted = 0);

-- 2.17 ai:chat:* / ai:multimodal:* （AiChatController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('ai-', code), 3, NULL, NULL, code, NULL, 1600, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'ai:chat:invoke'       AS code UNION ALL
  SELECT 'ai:multimodal:invoke'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.18 ai:experiment:* （AiExperimentController）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, CONCAT('ai-', code), 3, NULL, NULL, code, NULL, 1700, 0, 1, 0, 0
FROM sys_menu p
CROSS JOIN (
  SELECT 'ai:experiment:read' AS code UNION ALL
  SELECT 'ai:experiment:edit'
) AS codes
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.permission = codes.code AND m.deleted = 0);

-- 2.19 ai:skill:toggle （AiSkillController）— 兜底（之前已存在则 noop）
INSERT INTO sys_menu (parent_id, name, type, path, component, permission, icon, sort, visible, status, is_frame, deleted)
SELECT p.id, 'ai-skill-toggle', 3, NULL, NULL, 'ai:skill:toggle', NULL, 1800, 0, 1, 0, 0
FROM sys_menu p WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'ai:skill:toggle' AND deleted = 0);

-- ----------------------------------------------------------------------------
-- 3. 显式确保 admin 角色拥有"权限钩子(批次1)"目录（保险，非必须）
--    SysUserServiceImpl#getPermissions 对 admin 走 menuMapper.selectAllPermissions()，
--    完全忽略 sys_role_menu 是否分配；这里只为保持 sys_role_menu 可读性。
-- ----------------------------------------------------------------------------
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, p.id
FROM sys_menu p
WHERE p.name = '权限钩子(批次1)' AND p.parent_id = 0 AND p.deleted = 0
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu r WHERE r.role_id = 1 AND r.menu_id = p.id);
