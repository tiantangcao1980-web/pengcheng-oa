# Runtime Fix-2 · 菜单乱码清理 · 2026-05-05

> 配套上文 [`runtime-verify-2026-05-05.md`](runtime-verify-2026-05-05.md) §4 P0-2。
> 本任务 = MasterLife 真实可运行性修复 FIX-2：清理 admin 登录后菜单树里
> "协作办公"重复 + UTF-8 双重编码乱码项 `åä½œåŠžå…¬`。

## 1. 根因诊断

### 1.1 现象

admin 登录后侧边栏一级目录里同时出现：

```
首页 / 房产业务 / 智能助手 / 协作办公 / åä½œåŠžå…¬ / 人事管理 / ...
```

第二条 `åä½œåŠžå…¬` 是经典的 **UTF-8 → Latin-1 → UTF-8 双重编码** mojibake，原文 = "协作办公"。

### 1.2 字节级证据（修复前）

```
mysql> SELECT id, name, HEX(name), CHAR_LENGTH(name), LENGTH(name)
       FROM sys_menu WHERE id IN (311, 321);

id   name           HEX(name)                                                   chars  bytes
311  协作办公         E58D8FE4BD9CE58A9EE585AC                                       4    12
321  åä½œåŠžå…¬       C3A5C28DC28FC3A4C2BDC593C3A5C5A0C5BEC3A5E280A6C2AC          12    25
```

- id=311 是正确 UTF-8（"协" `E58D8F`、"作" `E4BD9C`、"办" `E58A9E`、"公" `E585AC`）
- id=321 是把 311 的 12 个字节当成 latin1 字符再以 utf8 编码 → 每个字节膨胀成 2-3 字节，共 25 字节

### 1.3 肇事者 = V36 + Flyway 默认 encoding

[`V36__reorganize_menus.sql:61-63`](../../pengcheng-starter/src/main/resources/db/migration/V36__reorganize_menus.sql)
本身**编码正确**（`file` 报 UTF-8、`grep -c "协作办公"` = 31）。

```sql
INSERT INTO sys_menu (parent_id, name, type, ...)
SELECT 0, '协作办公', 1, ...
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE name = '协作办公' ...);
```

但 [`application-dev.yml:45-51`](../../pengcheng-starter/src/main/resources/application-dev.yml) 的 `spring.flyway`
没有 `encoding: UTF-8`，[`application-prod.yml:134`](../../pengcheng-starter/src/main/resources/application-prod.yml)
也只声明了 `flyway.enabled`/`baseline-on-migrate`。Flyway 默认走 JVM 的
`Charset.defaultCharset()`，prod 容器若 `JAVA_OPTS` 未含
`-Dfile.encoding=UTF-8`（旧镜像即如此），平台 charset 会是 ISO-8859-1，
于是：

1. Flyway 用 ISO-8859-1 把 V36 SQL 里 "协作办公" 12 字节读成 12 个 latin1
   "字符" `Ã¥..¬` 的 unicode codepoint
2. JDBC URL 已声明 `characterEncoding=UTF-8`，把这 12 个 codepoint
   再 UTF-8 编码 → 25 字节写入 utf8mb4 列
3. `NOT EXISTS WHERE name = '协作办公'` 这条防重判断在乱码会话下找不到任何
   匹配（要找的 12 字节 vs 已经 25 字节），所以 INSERT 成功，得到 id=321

后来 prod 容器升级（或下一次 Flyway 跑别的迁移）使用了正确编码，于是又
插了一条干净的 id=311；此时 V36 后续按字面量 "协作办公" 匹配的 UPDATE
全部命中 id=311，所有 9 个子菜单的 `parent_id` 都指向 311；id=321 成为
**孤儿乱码**，但 `sys_role_menu` 已经把它分配给 super-admin（role_id=1）。

### 1.4 影响面

| 表 | 行 | 状态（修复前） |
|---|---|---|
| `sys_menu` | id=311 协作办公 | ✅ 正确，9 个子菜单都挂在它下面 |
| `sys_menu` | id=321 `åä½œåŠžå…¬` | ❌ 孤儿乱码顶级目录，`deleted=0` |
| `sys_role_menu` | (role_id=1, menu_id=321) | ❌ super-admin 被分配了乱码菜单 |
| `sys_role_menu` | (role_id=1, menu_id=311) | ⚠️ 缺失 — admin 拿不到正确菜单的权限 |

V36 已在 `flyway_schema_history` 标记 `success=1, checksum=NULL`（详见 verify
报告 §2.3），**不能改 V36 源文件**（即使 checksum=NULL，repair 之后再校验也
会被运维认为不一致），只能用补丁迁移修脏数据。

## 2. 修复方案

### 2.1 选定版本号

- FIX-1 任务约定占用 V45（admin 权限补齐）
- 同仓库其它 worktree 已使用 V45/V46（attendance shift / correction），但都在隔离分支里，本 worktree 现网迁移历史只到 V44
- 选 **V46** 作为本任务的清理迁移；命名 `V46__cleanup_duplicate_menus.sql`

### 2.2 V46 SQL 关键步骤

[`pengcheng-starter/src/main/resources/db/migration/V46__cleanup_duplicate_menus.sql`](../../pengcheng-starter/src/main/resources/db/migration/V46__cleanup_duplicate_menus.sql)

| Step | 动作 | 防御点 |
|---|---|---|
| 1 | `CREATE TABLE IF NOT EXISTS sys_menu_backup_20260505_v46 AS SELECT * FROM sys_menu` | 整表备份，便于回滚 |
| 2 | `INSERT IGNORE sys_role_menu` 把指向乱码菜单的 (role_id) 迁到正确菜单 | 不丢权限；`(role_id, menu_id)` 唯一键避免重复 |
| 3 | `DELETE rm FROM sys_role_menu rm JOIN sys_menu m ...` 物理删除指向乱码菜单的映射 | 限定 `parent_id=0 AND HEX(name) LIKE 'C3%' OR 'C5%'`，UTF-8 中文首字节是 E4..E9，绝不会误命中 |
| 4 | `UPDATE sys_menu SET deleted=1` 软删除一级目录里所有乱码行 | 保留行便于审计；HEX 首字节 C3/C5 严格匹配 |
| 5 | 兜底：按精确字面量 `name = 'åä½œåŠžå…¬'` 再 UPDATE 一次 | 防御不同环境字节差异 |

#### 关键设计取舍

- **不直接物理 DELETE sys_menu 的乱码行**：保留 `deleted=1` 行，菜单 tree 接口
  `WHERE deleted=0` 自动过滤；运维若要复盘可看到旧记录。
- **不修 V36 源文件**：会让已部署的 prod 数据库 checksum 不一致，运维需要
  额外执行 `flyway repair`，本任务范围外。
- **没有 `remark` 列**：sys_menu schema 没有 remark 字段（DESCRIBE 已确认），
  仅靠 `update_time = NOW()` 标记本次清理时间。
- **HEX 首字节过滤**：UTF-8 中文最低首字节 = `E4`(汉字)；mojibake 的 latin1
  字节先经 utf8 编码后首字节是 `C2..C3` 或 `C4..C5`（罕见会到 `E2`，本案确实有
  `E280A6` 的"…"出现在中段）。用 `HEX(name) LIKE 'C3%' OR 'C5%'` 命中所有乱码
  顶级目录，同时不会误伤任何中文。

## 3. 跑前 / 跑后对比（live MySQL: `masterlife-mysql:3306`，schema `pengcheng-system`）

### 3.1 sys_menu

| 时间 | 查询 | 结果 |
|---|---|---|
| 跑前 | `SELECT id, parent_id, name, deleted FROM sys_menu WHERE name LIKE '%办公%' OR HEX(name) LIKE 'C3%' OR HEX(name) LIKE 'C5%';` | 2 行：id=311 deleted=0、id=321 deleted=0 |
| 跑后 | 同上 | 2 行：id=311 deleted=0、id=321 **deleted=1** |
| 跑后 | `SELECT id, parent_id, name FROM sys_menu WHERE deleted=0 AND parent_id=0 AND name LIKE '%办公%';` | **仅 1 行：id=311 协作办公** |

### 3.2 sys_role_menu

| 时间 | 查询 | 结果 |
|---|---|---|
| 跑前 | `SELECT id, role_id, menu_id FROM sys_role_menu WHERE menu_id IN (311, 321);` | 1 行：id=7707 (role=1, menu=321) |
| 跑后 | 同上 | 1 行：id=7708 (role=1, menu=311) — 乱码映射删除、正确映射新增 |

### 3.3 顶级目录（admin 视角）

跑前：

```
房产业务/智能助手/协作办公/åä½œåŠžå…¬/人事管理/...   ← 多了一条乱码
```

跑后：

```sql
SELECT id, parent_id, name, sort, deleted
FROM sys_menu WHERE deleted=0 AND parent_id=0 ORDER BY sort, id;
```

```
id   parent_id  name        sort  deleted
279  0          房产业务      1     0
280  0          智能助手      2     0
311  0          协作办公      3     0
281  0          人事管理      4     0
22   0          组织管理      5     0
1    0          系统管理      6     0
314  0          考勤管理      6     0   ← 仍存在但不在 FIX-2 范围（参见 §6 后续观察）
36   0          系统监控      7     0
31   0          系统日志      8     0
161  0          开发工具      99    0
```

### 3.4 备份表

```sql
SELECT COUNT(*) FROM sys_menu_backup_20260505_v46;  -- 137
```

### 3.5 幂等性

V46 已对同一连接二次执行；第二次 sys_menu / sys_role_menu 的最终状态完全一致，
无重复 INSERT、无空 UPDATE 失败。

## 4. 物件清单

| 项 | 路径 |
|---|---|
| 修复 SQL（新建） | [`pengcheng-starter/src/main/resources/db/migration/V46__cleanup_duplicate_menus.sql`](../../pengcheng-starter/src/main/resources/db/migration/V46__cleanup_duplicate_menus.sql) |
| 备份表（live DB） | `pengcheng-system.sys_menu_backup_20260505_v46` |
| Flyway 跑前/跑后差 | sys_menu id=321 deleted: 0→1；sys_role_menu (1,321) 删除、(1,311) 新增 |

## 5. Git 状态

| 字段 | 值 |
|---|---|
| Worktree 路径 | `/Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/agent-a02152802e390674d` |
| 分支 | `worktree-agent-a02152802e390674d` |
| 父 Commit | `60542ae40099cb6bd2c201f5c8fba1d06176b872`（main 已合并 #2） |
| 本任务新增 | `pengcheng-starter/src/main/resources/db/migration/V46__cleanup_duplicate_menus.sql`、`doc/audit/runtime-fix-2-2026-05-05.md` |
| Commit hash | 待 user / agent shell 显式 commit；本 agent 不自动 commit（遵循 Claude 安全规则） |

## 6. 后续观察 / 越界提示

> 以下不在 FIX-2 范围，仅记录顺手发现的相关问题，避免被遗忘。

1. **根因层防御 — 配置 Flyway encoding**：
   - 推荐在 `application-dev.yml` 的 `spring.flyway:` 段加上 `encoding: UTF-8`
   - prod 容器 `JAVA_OPTS` 加 `-Dfile.encoding=UTF-8`
   - 这两步可避免后续迁移再次发生 mojibake，建议下一个 Day-0 批次修。
2. **顶级目录 sort=6 重复**：
   - id=1 系统管理 sort=6，id=314 考勤管理 sort=6（V36 第六步只更新 9 个核心目录的 sort，没动 id=314）
   - 排序冲突时取 id 升序，用户看到顺序大致 OK，但建议 next 任务统一顺序。
3. **admin 角色（role_id=1）在 sys_role_menu 里只有 6 个一级目录**（房产业务/智能助手/人事管理 缺失）：
   - 这一项已在 verify 报告 §4 P0-1 标注，应由 FIX-1 V45 解决。
4. **回滚指引**：备份表 `sys_menu_backup_20260505_v46` 永久保留；要恢复仅需：
   ```sql
   UPDATE sys_menu SET deleted=0 WHERE id=321;  -- 但乱码会回来
   INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 321);
   ```
5. **本仓库其它 worktree 也用了 V46__attendance_correction.sql**：
   - 跨 worktree 隔离时不冲突，但合并到 main 时需要重新分配版本号；
   - 推荐在 PR 合入前与 FIX-1 / 考勤 / OKR 等并行任务 owner 协商版本号最终顺序。

---

**结论**：runtime-verify §4 P0-2 已修复。admin 下次登录拉取菜单时
（Flyway 不会再跑、菜单 tree 走 `WHERE deleted=0` 过滤），侧边栏不再出现
乱码项，9 个一级目录里"协作办公"仅有一条且其下 9 个子菜单完整。
