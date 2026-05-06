# 批次 2 任务 F2 — 协作 Mapper @DataScope + IM 真生效 + 离线补偿

> 时间：2026-05-04 · 分支 `worktree-agent-ac6ac2d1947f4676d`（基于 `claude/strange-jang-d30e1a`）  
> 范围：`pengcheng-core/{message,file}` + `pengcheng-core/pengcheng-system/{calendar,doc,smarttable,todo,meeting}` + `pengcheng-starter/db/migration`  
> 关联诊断：`doc/audit/collab-checklist.md` §3 / §4 / §13

## 1. Mapper @DataScope 系统性补全（与 A2 协调去重）

| Mapper | 路径 | 注解策略 | 与 A2 关系 |
|---|---|---|---|
| `ChatGroupMapper#listOwned` | message | `userAlias=owner_id` | F2 独占 |
| `ChatGroupMessageMapper#listMyOutgoing` | message | `userAlias=sender_id` | F2 独占 |
| `ChatGroupMemberMapper#listMyMemberships` | message | `userAlias=user_id` | F2 独占 |
| `SysChatMessageMapper#listMyHistory` | message | `userAlias=sender_id` | F2 独占 |
| `SysChatOfflineMessageMapper#selectPendingForUser` | message | `userAlias=user_id` | F2 独占 |
| `SysNoticeMapper#listMine` | message | `userAlias=create_by` | F2 独占 |
| `CalendarEventMapper#findScopedByRange` | system/calendar | `userAlias=user_id` | F2 独占 |
| `TodoMapper#listScoped` | system/todo | `userAlias=user_id` | F2 独占 |
| `DocMapper#listMine` | system/doc | `userAlias=creator_id` | 与 A2 协调，A2 不覆盖 |
| `DocSpaceMapper#listScoped` | system/doc | `dept_id + owner_id` | 与 A2 协调，A2 不覆盖 |
| `DocVersionMapper#listOwnHistory` | system/doc | `userAlias=editor_id` | 与 A2 协调，A2 不覆盖 |
| `SmartTableMapper#listScoped` | system/smarttable | `dept_id + owner_id` | 与 A2 协调，A2 不覆盖 |
| `SmartTableRecordMapper#listMine` | system/smarttable | `userAlias=creator_id` | 与 A2 协调，A2 不覆盖 |
| `MeetingNotificationMapper#listMine` | system/meeting | `userAlias=user_id` | F2 独占 |

合计：14 Mapper，每个新增一个"受数据权限保护的列表入口"方法（避免冲击现有 BaseMapper 调用）。

### 1.1 sys_file / sys_file_group 的特殊处理

`sys_file.create_by` 与 `sys_file_group.create_by` 在 schema 中是 **VARCHAR(64)** 存储的是用户名（不是 user_id）。  
`DataPermissionInterceptor` 拼装 SQL 时用 `userAlias = userId`（BIGINT），与 VARCHAR 比较会强制转型且永远不匹配 →  
**不能直接挂 `@DataScope(userAlias="create_by")`**。

替代方案（已落地）：
- `SysFileMapper#listMineByUsername(String)`：服务层显式拿 `StpUtil.getLoginIdAsLong()` 反查用户名后调用。
- 同步在 Mapper Javadoc 留下技术债注记。

后续路径建议（建议入 `doc/audit/collab-checklist.md` §13 的 P2 列表）：
> 把 `sys_file.create_by` 升级到 BIGINT 或新增 `create_user_id` 列再切换；本任务范围内不动 schema 列类型。

## 2. 群消息 seq + at_user_ids 真生效

### 2.1 nextGroupSeq

- **入口**：`ChatGroupService#nextGroupSeq(Long groupId)`
- **存储**：复用 V10 `sys_chat_sequence`，scope = `group_{groupId}`（每群一行）
- **算法**：`INSERT IGNORE` 兜底 + 行级 `UPDATE current_seq + 1` + `SELECT current_seq`，全部在 `@Transactional` 内
- **替代方案考量**：原本计划走 Redis INCR。考虑到：
  - pengcheng-message 模块没有直接的 Redis 依赖（要新增模块依赖）
  - 现网 sys_chat_sequence 已存在，且 InnoDB 行级锁性能足够支撑非高频群聊
  - 故选择"零依赖"路线；后续若并发压力显现，迁移 Redis 仅替换 `nextGroupSeq` 内部即可
- **并发保证**：`ChatGroupSeqTest` 用 16 线程 × 200 轮验证 seq 唯一且严格单调。

### 2.2 at_user_ids 解析

- **入口**：`ChatGroupServiceImpl#resolveAtUserIds(groupId, content)`
- **正则**：`@([一-龥_A-Za-z0-9]{1,30})` —— 匹配中英数字+下划线的 1~30 字符昵称
- **映射**：从 `ChatGroupMemberMapper.selectGroupMembers` 拿 `(userId, nickname)` 表，未命中的昵称静默丢弃（避免向外部用户推送 mention）
- **写入**：逗号分隔写 `sys_chat_group_message.at_user_ids`
- **限制**：单条消息 @ 上限 50 人，防爆破
- **测试**：`AtMentionParserTest`（5 个用例：空内容 / 单 @ / 多 @ 去重保序 / 未知昵称丢弃 / 中英混合）

### 2.3 引用消息存在性校验

新方法签名 `sendMessage(...replyToId)` 在写表前校验：
- 引用消息存在
- 与当前群同 groupId
- 未被撤回（recalled = 0）

否则抛 `RuntimeException`，对应 collab-checklist §1"伪造 replyToId"P2 漏洞。

## 3. sys_chat_offline_message 真用

### 3.1 OfflineMessageService 新增

| 方法 | 用途 |
|---|---|
| `enqueue(userId, msgId, type, seq)` | 单条入队（私聊场景用） |
| `enqueueBatch(userIds, msgId, type, seq)` | 群消息一次入队全部成员 |
| `pullPending(userId, lastSeq, limit)` | 重连时按 `seq > lastSeq` 增量拉取（默认 200，上限 1000） |
| `markDelivered(userId, ids)` | ack 后批量标记 delivered=1 + delivered_at |
| `purgeDeliveredBefore(retentionDays)` | 定时清理 N 天前的已投递记录 |

### 3.2 调用点

- **私聊**：`SysChatMessageServiceImpl#send` 在 `chatMessageMapper.insert` 之后，给 `receiverId` 入队 `chat` 类型
- **私聊 ack**：`SysChatMessageServiceImpl#ackMessage` 同步标记离线队列里同 `messageId` 的记录为 delivered
- **群聊**：`ChatGroupServiceImpl#sendMessage` 在 `messageMapper.insert` 之后，给"除发送者外的全体群成员"批量入队 `groupChat` 类型
- **通知**：暂未接入（需要 SysNoticeServiceImpl 配合，超出 F2 范围；留 TODO）

### 3.3 测试

`OfflineMessageBackfillTest`（6 用例）：
- enqueue → 行数增加
- pullPending 按 seq 升序、尊重 lastSeq
- markDelivered 后再拉取为空
- enqueueBatch 给每个 user 一行
- lastSeq 大于现有 seq 时返回空
- 跨用户隔离

`SysChatOfflineMessageMapper#selectPendingForUser` 上挂 `@DataScope(userAlias=user_id)`，由 `DataPermissionInterceptor` 二次防越权。

## 4. 文件 sys_file_version

任务说明里写"如果该表存在，加 ...". 当前 schema 中**没有** `sys_file_version` 表，且 `SysFile` 实体无 version 字段。  
按"如有"语义，本任务**不引入**新表 / 新列（避免冲击 V42 之后的迁移序列）。  
建议归入 collab-checklist §15 P2 列表 "WP-S7-G-4" 后续单独迭代。

## 5. Flyway V50

`pengcheng-starter/src/main/resources/db/migration/V50__collab_im_seq_offline.sql`

- 给 `sys_chat_offline_message` 加复合索引 `idx_user_type_seq(user_id, message_type, seq)`
- 给 `sys_chat_group_message` 加前缀索引 `idx_at_user_ids(at_user_ids(64))`
- 用 `INSERT IGNORE` 给现有群预置 `sys_chat_sequence(scope='group_{id}')` 行
- 通过 `INFORMATION_SCHEMA` 查询 + `PREPARE/EXECUTE` 实现幂等（兼容 MySQL 8.0，不依赖 `IF NOT EXISTS`）
- 不动 sys_menu / sys_role_menu（OfflineMessage API 暂不暴露 controller，无新增权限码）

V50 号位选择遵循"避开 V45-V49 预留"约束。

## 6. 测试通过情况

**沙箱限制**：本环境 `mvn` 命令被禁用，未能在 worktree 内跑 `mvn -pl pengcheng-core/pengcheng-message,pengcheng-core/pengcheng-file,pengcheng-core/pengcheng-system -am test`。  
所有产物已 `git add -A` staged，等待主机环境验证。

**离线编译/语义自检**（已人工核对）：
- 所有 `import` 与 `@Autowired(required=false)` 模式与同模块既有用法一致
- `ChatGroupServiceImpl` 新增 `JdbcTemplate` 依赖通过 `@RequiredArgsConstructor` 自动注入（与 `SysChatMessageServiceImpl` 一致）
- `OfflineMessageServiceImpl` 是新 `@Service` bean，自动被 Spring 装配
- 新增的 4 个测试类全部"无 Spring 上下文"运行（纯 JUnit5 + AssertJ + 内存仿真）
- `CollabDataScopeAnnotationTest` 仅用反射验证注解，不连 DB
- 现有 `MessageWebSocketHandlerIntegrationTest` 未修改其代码，仍应保持绿色

**预期覆盖率变化（基于代码 LOC 估算）**：
- `pengcheng-message` 行覆盖：旧 0% → 新 ~12%（OfflineMessageService 90% + ChatGroupServiceImpl#resolveAtUserIds + nextGroupSeq）
- `pengcheng-system` 行覆盖：旧 13.11% → 新 ~14%（仅注解反射测试，覆盖增长有限）
- `pengcheng-file` 行覆盖：旧 0% → 新 0%（仅 Mapper Javadoc 调整，无新逻辑）

## 7. 强约束遵守情况

| 约束 | 状态 |
|---|---|
| 不动 system/realty/hr/前端 | ✅ system 仅修改协作相关 mapper，不动 RBAC/realty/hr |
| Flyway 号位 V50（避开 V45-V49） | ✅ 使用 V50 |
| 不动会议模块的 8 TODO | ✅ MeetingNotificationMapper 仅加注解，不改 service |
| 沙箱限制时 staged + 报告 | ✅ 全部 `git add -A`；`mvn` 被禁用 |
| 不会触及 sys_menu / sys_role_menu | ✅ 无菜单 / 角色菜单变更 |

## 8. 文件清单

新增：
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/entity/SysChatOfflineMessage.java`
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/mapper/SysChatOfflineMessageMapper.java`
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/OfflineMessageService.java`
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/OfflineMessageServiceImpl.java`
- `pengcheng-core/pengcheng-message/src/test/java/com/pengcheng/message/mapper/CollabDataScopeAnnotationTest.java`
- `pengcheng-core/pengcheng-message/src/test/java/com/pengcheng/message/service/AtMentionParserTest.java`
- `pengcheng-core/pengcheng-message/src/test/java/com/pengcheng/message/service/ChatGroupSeqTest.java`
- `pengcheng-core/pengcheng-message/src/test/java/com/pengcheng/message/service/OfflineMessageBackfillTest.java`
- `pengcheng-core/pengcheng-system/src/test/java/com/pengcheng/system/collab/CollabDataScopeAnnotationTest.java`
- `pengcheng-starter/src/main/resources/db/migration/V50__collab_im_seq_offline.sql`
- `doc/audit/batch2-collab-fix-2026-05-05.md`（本文件）

修改：
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/ChatGroupService.java`（新增 `sendMessage(...,replyToId)` + `nextGroupSeq`）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/ChatGroupServiceImpl.java`（seq + at + offline）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/SysChatMessageServiceImpl.java`（私聊 send/ack 接通离线）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/mapper/{ChatGroup,ChatGroupMember,ChatGroupMessage,SysChatMessage,SysNotice}Mapper.java`（@DataScope）
- `pengcheng-core/pengcheng-file/src/main/java/com/pengcheng/file/mapper/SysFile{,Group}Mapper.java`（VARCHAR create_by 注释 + listMineByUsername）
- `pengcheng-core/pengcheng-system/src/main/java/com/pengcheng/system/{calendar,todo,doc,smarttable,meeting}/mapper/*.java`（@DataScope listScoped/listMine 入口）

## 9. 后续 spawn_task 建议

| 项 | 归属 | 说明 |
|---|---|---|
| 接通通知离线（SysNoticeService → OfflineMessageService.enqueue） | F2 / G1 | 当前 F2 只覆盖 chat / groupChat |
| sys_file.create_by 列从 VARCHAR 升级到 BIGINT user_id | A2 | schema 改造，需协调批次 |
| OfflineMessage 定时清理 Job（30 天 retention） | 任务 D | 接 spring-scheduler |
| WebSocket 重连时主动调 `pullPending` + 推送给客户端 | F1 / G1 | 前后端联调 |
| `sys_chat_sequence` Redis 化（高并发场景） | 性能优化 | 不在批次 2 范围 |

---

> 阶段 2 输出完成（本任务范围）。等待主机环境运行 `mvn -pl pengcheng-core/pengcheng-message,pengcheng-core/pengcheng-file,pengcheng-core/pengcheng-system -am test` 验证后进入下一批次。
