-- V46: 清理 V36 在 prod 数据库中产生的"协作办公"乱码重复记录（FIX-2）
--
-- 背景
-- ---------------------------------------------------------------
-- runtime-verify-2026-05-05.md §4 P0-2 记录：admin 登录后菜单树出现两条
-- "协作办公"——一条正确的中文（id=311），一条 UTF-8 双重编码乱码
-- (id=321, name='åä½œåŠžå…¬')。
--
-- 根因
-- ---------------------------------------------------------------
-- V36__reorganize_menus.sql 源文件本身是正确的 UTF-8（hexdump 与 file 命令
-- 已确认，"协作办公"出现 31 次且字节均为 E58D 8FE4 BD9C E58A 9EE5 85AC）。
-- 但旧 prod 容器在跑 Flyway 时未显式声明 spring.flyway.encoding=UTF-8，
-- 也未配置 -Dfile.encoding=UTF-8，JVM 平台默认 charset 为 ISO-8859-1，
-- 于是 V36 第 61-63 行的 INSERT 被以 latin1 字节流读取后再交给 JDBC
-- （URL 已指定 characterEncoding=UTF-8）, 形成"latin1 字节 → utf8 列"的
-- 双重编码：12 字节 UTF-8 → 25 字节 mojibake，正是 id=321 的样子。
--
--   id=311  协作办公   HEX = E58D8FE4BD9CE58A9EE585AC                  (12 bytes, 4 chars)
--   id=321  åä½œåŠžå…¬  HEX = C3A5C28DC28FC3A4C2BDC593C3A5C5A0C5BEC3A5E280A6C2AC (25 bytes, 12 chars)
--
-- 由于 V36 同时存在 NOT EXISTS 防重写法 + 后续 UPDATE 子菜单 SET parent_id =
-- new_p.id（按"协作办公"中文匹配）—— 一旦第一次 INSERT 走 latin1 路径
-- 写入了 id=321 乱码，第二次启动（容器/容器升级）使用了正确编码就再插
-- 一条 id=311 中文，并且后续 UPDATE 把全部子菜单 parent_id 指向了正确
-- 的 id=311。所以 id=321 是"孤儿"乱码，可安全删除。
--
-- V36 已在 flyway_schema_history 中标记 success=1（详见 verify 报告 §2.3），
-- 不能直接修改 V36 源文件（checksum 失效）；本文件用补丁式 UPDATE+DELETE
-- 只清理脏数据，不动 V36。
--
-- 防御策略
-- ---------------------------------------------------------------
-- 1. 备份 sys_menu 到 sys_menu_backup_20260505_v46（IF NOT EXISTS）
-- 2. 把 sys_role_menu 中 menu_id=321 的映射先迁到 311（兜底）
-- 3. 软删除 id=321（保留行，便于回滚），同时也把所有以
--    HEX(name) LIKE 'C3%' 或 'C5%' 开头的 sys_menu 行一并软删除
--    （prod 实际上仅 id=321 命中）
-- 4. 物理删除 sys_role_menu 中重复指向 321 的映射
-- 5. 兜底 UPDATE：若 prod 还有任何按字符串拼写错的 "åä½œåŠžå…¬"，
--    把它的 name 修复成 "协作办公"（再被软删时也不会留乱码 visible）
--
-- 执行后预期
-- ---------------------------------------------------------------
-- SELECT id, parent_id, name, permission FROM sys_menu
--   WHERE name LIKE '%办公%' AND deleted = 0
--   ORDER BY id;
-- 仅返回 id=311 协作办公。
--
-- 回滚（若需要）
-- ---------------------------------------------------------------
-- DROP TABLE sys_menu_backup_20260505_v46 之前可执行：
--   UPDATE sys_menu SET deleted=0 WHERE id=321;  -- 但这会再次出现乱码
--   INSERT INTO sys_role_menu (role_id, menu_id) VALUES (1, 321);

-- ==========================================================
-- Step 1: 备份当前 sys_menu（一次性，IF NOT EXISTS 防重）
-- ==========================================================
CREATE TABLE IF NOT EXISTS sys_menu_backup_20260505_v46 AS
SELECT * FROM sys_menu;

-- ==========================================================
-- Step 2: 迁移 sys_role_menu 中乱码菜单(id=321)的映射至正确菜单(id=311)
--   - 用子查询找出"中文协作办公"的 id（不写死 311，便于不同环境复现）
--   - 用 INSERT IGNORE 避免重复 (role_id, menu_id) 唯一键冲突
-- ==========================================================
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT rm.role_id, correct_m.id
FROM sys_role_menu rm
JOIN sys_menu bad_m  ON bad_m.id  = rm.menu_id
                    AND bad_m.parent_id = 0
                    AND (HEX(bad_m.name) LIKE 'C3%' OR HEX(bad_m.name) LIKE 'C5%')
JOIN sys_menu correct_m ON correct_m.name = '协作办公'
                       AND correct_m.parent_id = 0
                       AND correct_m.deleted = 0;

-- ==========================================================
-- Step 3: 删除 sys_role_menu 中指向乱码菜单的映射（物理删除）
--   命中条件：menu 是顶级目录(parent_id=0)且 name 第一个字节是 C3/C5
--   （UTF-8 中文首字节范围是 E4-E9，不会误命中）
-- ==========================================================
DELETE rm FROM sys_role_menu rm
JOIN sys_menu m ON m.id = rm.menu_id
WHERE m.parent_id = 0
  AND (HEX(m.name) LIKE 'C3%' OR HEX(m.name) LIKE 'C5%');

-- ==========================================================
-- Step 4: 软删除乱码菜单本体（保留行，便于回滚 / 审计）
--   只命中真乱码：HEX 首字节 = C3 或 C5
--   注意：utf8 中文首字节是 E4..E9，绝不会以 C3/C5 开头
--   sys_menu 没有 remark 列；统一用 update_time 标记本次清理时间
-- ==========================================================
UPDATE sys_menu
SET deleted = 1,
    update_time = NOW()
WHERE deleted = 0
  AND parent_id = 0
  AND (HEX(name) LIKE 'C3%' OR HEX(name) LIKE 'C5%');

-- ==========================================================
-- Step 5: 兜底：若 V36 在某些环境留下了未被上面命中的乱码，
--   按精确字面量再清一次（仅作防御，prod 应已无残留）
-- ==========================================================
UPDATE sys_menu
SET deleted = 1,
    update_time = NOW()
WHERE deleted = 0
  AND name = 'åä½œåŠžå…¬';

-- ==========================================================
-- Step 6: 校验输出（仅注释，便于人工核对）
-- ==========================================================
-- 跑完后预期：
--   SELECT id, parent_id, name FROM sys_menu
--    WHERE deleted=0 AND parent_id=0 AND name LIKE '%办公%';
--   仅返回一行 id=311 协作办公
--
--   SELECT id, parent_id, name FROM sys_menu
--    WHERE deleted=0 AND parent_id=0 ORDER BY sort, id;
--   返回 9 个一级目录：房产业务/智能助手/协作办公/人事管理/组织管理/
--                       系统管理/系统监控/系统日志/开发工具
