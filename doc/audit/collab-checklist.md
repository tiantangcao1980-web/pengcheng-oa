# 任务 F · 协作办公 — 阶段 1 诊断清单

> 分支 `audit/F-collab` · 范围 `pengcheng-core/{message,file,gen}` + `pengcheng-system/{smarttable,doc,todo,calendar,channel,template,report,quality,heartbeat,search,automation,meeting}` + `pengcheng-api` 中 `controller/{message,file,gen,system/meeting}` · 仅诊断不动业务代码。

## 0. 测试覆盖反查

| 模块 | jacoco.exec | 行覆盖 | 真实测试目标 |
|---|---|---|---|
| `pengcheng-core/pengcheng-message` | 已生成（target/jacoco.exec） | **0%（2183 instr / 0 covered）** | 仅 `NotificationServiceProperties.java` 是 jqwik property test，但其内部用自定义 `SimNotificationStore`/`SimNotificationService` 模拟器，**完全不触达** `NotificationServiceImpl` / `SysChatMessageServiceImpl` / `ChatGroupServiceImpl`。需补真单测才能拉覆盖率。 |
| `pengcheng-core/pengcheng-file` | 不存在 | **0%（无单测）** | 整个模块 `SysFileServiceImpl` / `SysFileGroupServiceImpl` / `SysFileMapper` 无任何测试。 |
| `pengcheng-core/pengcheng-gen` | 不存在 | **0%（无单测）** | `GenTableServiceImpl` 模板渲染、菜单创建、文件写盘三大风险点全部无测试。 |
| `pengcheng-api/pengcheng-admin-api` | 1.30% | 1.30% | 只有 `MessageWebSocketHandlerIntegrationTest` 通过，控制器 99% 未覆盖。 |
| `pengcheng-core/pengcheng-system` | 13.11% | 13.11% | 含 `MeetingCalendarServiceTest` / `AutomationEngineTest`，smarttable / doc / channel / heartbeat / search / quality / report 单测稀薄。 |

## 1. IM 链路（V10__chat_enhance.sql）

| 字段/能力 | DB 字段 | Service 实现 | Controller | WebSocket | 漏洞 / 风险 |
|---|---|---|---|---|---|
| 消息撤回 | `sys_chat_message.recalled` | `SysChatMessageServiceImpl#recallMessage` 校验自己 + 2 分钟窗口 | `SysChatController#recall` | **未通知对端**：撤回成功后没有通过 `MessageWebSocketHandler.sendToUser` 推送 `{type:"recall",id}`，前端只能下次刷新才看到撤回。 | P1：撤回需二次推送以及群消息撤回未实现（群表也加了 `recalled` 字段但 ChatGroupService 无 recall 方法）。 |
| 引用 | `sys_chat_message.reply_to_id`、`sys_chat_group_message.reply_to_id` | `SysChatMessage` 实体有字段，`send` 方法直接 insert，未做"被引用消息存在性校验"，可注入伪造 `replyToId` | 同上 | 未在 WebSocket payload 上回填被引消息预览 | P2：跨用户引用别人会话里的消息 ID 完全不校验。 |
| 序列号 seq | `sys_chat_sequence(scope='global')` | `nextSeq()` 单条 UPDATE+SELECT，作用域仅 `global` | `SysChatController#getOfflineMessages` 用 seq 拉补偿 | 群消息 `sys_chat_group_message.seq` 字段已加，但 `ChatGroupServiceImpl#sendMessage` **完全没有调用 `nextSeq()`**——所有群消息 seq 默认 0。 | P0：群消息无序列号 → 前端 ACK / 增量同步根本不工作。 |
| ACK 已送达 | `sys_chat_message.delivered` | `ackMessage(messageId,userId)` 单条更新 | `SysChatController#ack/{msgId}` | `MessageWebSocketHandler` 内部 `handleChatMessage` 私聊投递成功后 **没有自动写 delivered=1**，必须客户端再发一次 HTTP ACK。 | P1：双通道 ACK 路径混乱；同时群消息无 ACK 表（无 `sys_chat_group_message_ack`，无法做"已读人数"）。 |
| @ mention | `sys_chat_group_message.at_user_ids`（VARCHAR 逗号分隔） | `ChatGroupServiceImpl#sendMessage` **未读取 / 未写入 at_user_ids**，参数列表里根本没有 atUserIds | 群消息 controller 不传 @ 列表 | 未推送通知给被 @ 用户 | P0：@ 功能纯空挂。 |
| 未读角标 | `sys_chat_message.is_read` 旧字段 + `read_flag` 新字段（V10）并存 | `getUnreadCount(userId)` 仍用 `is_read=0`，未消费 V10 引入的 `read_flag` | `MessageWebSocketHandler#sendUnreadCount` 接收两个 int 但没有触发器，需要业务侧主动调用 | 双字段语义重复 | P1：选定一个字段，迁移历史数据；否则未读统计在两个字段间不一致。 |
| 全文搜索 | `ft_content` (ngram) on 私聊 + 群聊 | `searchMessages` 用 `MATCH(content) AGAINST(? IN BOOLEAN MODE)`，`recalled=0` 过滤 | `SysChatController` 暴露 | 未做关键词转义，用户传 `+/-` 等 BOOLEAN 模式操作符可改变查询语义 | P2：搜索注入低危。 |

## 2. MessageWebSocketHandlerIntegrationTest 范围 vs 未覆盖路径

**已覆盖**（`pengcheng-api/...src/test/...websocket/MessageWebSocketHandlerIntegrationTest.java`）：
- 握手成功（带 `?token=<userId>` 走自定义 `HandshakeInterceptor`）
- 收到 `connected` 系统消息
- `ping` → `pong`
- 私聊 `chat` 投递路径（receiverId>0）

**关键未覆盖路径**（生产 `pengcheng-api/.../websocket/MessageWebSocketHandler.java`）：
1. `broadcastMessage` 当 `receiverId<=0` 的广播分支（生产代码 109 行）
2. `afterConnectionEstablished` 同 userId 旧会话被替换 + 旧 session.close 异常路径（37-42 行）
3. `handleTransportError` / `afterConnectionClosed` 触发 `ONLINE_SESSIONS.remove`
4. `sendNotice(userId,title,content)` —— 通知广播 vs 单播
5. `sendUnreadCount(userId,noticeCount,chatCount)`
6. `getOnlineCount` / `isOnline`
7. `sendToUser` 发到不存在 / 已关闭 session
8. **没有持久化校验**：handler 不写 DB（`SysChatMessageServiceImpl#send` 才写），但测试用的是 `TestApp` 排除了 DataSource，等于**测试环境压根没把消息持久化**。
9. **没有 token 鉴权测试**：当前 HandshakeInterceptor 是测试专属，生产 handshake 拦截器在 `pengcheng-api` 主配置中（需另查），是否真正校验 sa-token 未验证。

## 3. 群消息权限

`ChatGroupServiceImpl`：
- `sendMessage(groupId, senderId, content, msgType)` 在写消息前调 `selectMemberInfo(groupId, senderId)`，非成员/被禁言抛 `RuntimeException` ✅
- `getMessageHistory(groupId, page, pageSize)` **没有任何权限校验**——非群成员只要知道 `groupId` 即可拉历史。Controller 层亦未做 `isMember` check。**P0 风险**。
- `getGroupMembers(groupId)` 同样无权限校验。
- `dissolveGroup` / `setAdmin` / `transferOwner` 校验仅靠 `equals(ownerId)`，**未校验 deleted/状态**，可对已解散群再次操作。
- 解散群时只更新 `status=0` + 删 `chat_group_member`，**消息表 `sys_chat_group_message` 不动**，残留可被未授权读取。

## 4. 离线消息表 `sys_chat_offline_message` 补偿

**重大问题**：V10 创建了 `sys_chat_offline_message` 表（含 user_id / message_id / message_type / seq / delivered），但**全代码库没有任何 INSERT/SELECT/UPDATE 引用此表**。

实际"离线补偿"走的是 `SysChatMessageServiceImpl#getOfflineMessages` —— 直接在主表 `sys_chat_message` 上按 `delivered=0 AND seq>lastSeq` 查询；接着 `markOfflineDelivered` 更新主表 delivered=1。

**漏洞**：
- 群消息（`sys_chat_group_message`）**完全没有离线补偿**——发给 1000 人，800 人离线，上线后无法回放。
- 通知（noticeType）声称的"系统通知"补偿也没接进去。
- 边缘场景未覆盖：
  - 用户长期离线（>30 天）：主表无清理策略，`offlineMessages` LIMIT 200 可能丢消息。
  - 群成员变更：用户 T0 入群 → 收消息 → T1 退群 → 仍可拉到 T1 之前的群消息（因为没有 group-member-since 字段过滤），**不构成漏洞但需 P2 业务确认**。
  - 撤回：`getOfflineMessages` 已过滤 `recalled=0`，但若用户离线时被撤回，会看不到被撤回的痕迹（行为合理但需文档化）。

**结论**：要么**接通 sys_chat_offline_message** 走真正的补偿队列（推荐），要么**显式去掉这张表**让代码与 schema 一致。

## 5. 智能表格 14 字段类型存储 / 查询性能（V11__smart_table.sql）

- 字段定义存 `smart_table_field.field_type` (VARCHAR(30))，类型字符串：text/number/select/multi_select/date/datetime/checkbox/url/email/phone/rating/progress/member/attachment（14 种 ✅）。
- 字段 `options` 用 JSON 存配置；记录 `smart_table_record.data` 用单一 JSON 列存所有字段值。
- `SmartTableServiceImpl#listRecords` 当前**完全没有按 filters 过滤**——签名里有 `Map<String, Object> filters` 但实现里只 `eq(table_id)` + `orderBy`，**filters 参数被丢弃**。P0 业务功能缺失。
- 高频字段（`select`、`status`、`date`）查询性能：
  - JSON 列上**没有任何虚拟列 / 函数索引**，按 `data->>'$.status'` 查询将走全表扫描。
  - V11 仅建了 `idx_table_sort(table_id, sort_order)`，没有针对 JSON path 的索引。
  - 阶段 2 P1 要补：`ALTER TABLE smart_table_record ADD COLUMN status_idx VARCHAR(50) GENERATED ALWAYS AS (JSON_UNQUOTE(JSON_EXTRACT(data,'$.status'))) STORED, ADD KEY idx_status(table_id, status_idx);`（按客户实际 hot field 决定）。
- `addRecord`/`updateRecord` **没有按 field_type 做服务端类型校验**——前端可写任意 JSON，rating 字段塞字符串、date 字段塞 12345 都不报错。P1 数据一致性风险。
- `required` 字段也没在服务端校验。
- 没有审计字段（最后修改人 / 修改历史），与 doc 模块的 `sys_doc_version` 不对称。

## 6. 云文档空间 + 版本管理（V12__document_space.sql）

DB 完整：`sys_doc_space` / `sys_doc` / `sys_doc_version` 三表 + 全文索引 + ngram 解析器 ✅。

`DocService` 实现状态：
- 空间可见性只有 `private/dept/all` 三档，但 `getUserSpaces(userId)` **只查 `owner_id=userId OR visibility='all'`，dept 路径完全没实现**。P0 功能缺失。
- 文档读 `getDoc(id)` 不做空间归属 / 可见性校验——任何登录用户传任意 id 即可读。P0 越权。
- `updateDoc` 在保存前调 `saveVersion(existing)` 写历史，version+1 ✅。但**无并发冲突检测**：A、B 同时读取 v3 → A 保存 v4 → B 保存 v5（覆盖 A）。需 optimistic lock（`WHERE version=?`）或 ETag。P1 协同编辑冲突。
- `restoreVersion` 直接覆盖当前文档，没有"恢复操作"审计。
- 软删 `deleted=1` 但 `getDocTree` 已过滤 ✅；`getDoc` **没过滤 deleted**——已删文档仍可通过 id 读取。P2。
- `searchDocs` 调 `docMapper.searchInSpace`，未做 spaceId 与 user 的可见性双向校验。
- `parent_id`（目录树）没做循环引用校验：A 的父设为 B，B 的父设为 A 会无限递归。

## 7. 文件上传白名单 + Tika MIME 检测

`SysFileServiceImpl#upload` 流程：
1. `configHelper.validateFileSize(file.getSize())` —— 通过 `sys_config` 读 `storage.maxSize`，默认 10MB ✅
2. `configHelper.validateFileType(originalName)` —— **仅按文件名后缀**核对 `storage.allowTypes` 字符串。
3. **没有任何 MIME 真伪检测**：`sysFile.setFileType(file.getContentType())` 直接用浏览器声明的 `Content-Type`，攻击者改后缀名 + 改 Content-Type 即可上传任意可执行文件。
4. 默认白名单（`SystemConfigHelper.getStorageAllowTypes`）极其宽松：`zip,rar,7z,tar,gz,bz2,sh,bat,ps1,jar,...`。**`.sh / .bat / .ps1` 进白名单本身就是问题**。
5. **Tika 状态**：根 `pom.xml` 在 `dependencyManagement` 声明了 `tika-core 2.9.1` 与 `tika-parsers-standard-package`，但 **`pengcheng-core/pengcheng-file/pom.xml` 没引入 Tika 依赖**——目前 Tika 仅 `pengcheng-ai` 在用。需阶段 2 P0 引入 Tika 并做 `Tika.detect(InputStream)` 与白名单 MIME 比对（不是后缀）。
6. `uploadImage` 用 `contentType.startsWith("image/")` 做判断，同样可被前端伪造。

## 8. kkFileView SSRF 风险

`FilePreviewController#getPreviewUrl(String filePath)`：
- 返回 `${kkfileview.url}/onlinePreview?url=${encodedFileUrl}`。
- `filePath` 是用户传入；只在前面拼 `fileAccessUrl` 基址，但**没有校验 filePath 是否真为本系统文件**——攻击者直接传完整外部 URL 走拼接也未必能绕（因为前面有强 `baseUrl + "/" + filePath` 拼接），但 `filePath="../../../../etc/passwd"` 路径穿越可生成被 kkFileView 回源访问的本机路径。
- 真正的 SSRF 风险点在 **kkFileView 服务端**：它会 GET `fileUrl` 拉取文件渲染。当 `fileAccessUrl` 配置成内网域名（`host.docker.internal:8080`），任何能调本接口的人都可伪造任意路径读取内部文件 / 探测内网。
- 没有 URL 域名白名单、没有 hash 校验、没有签名时效。
- P1 必须改：要么 `filePath` 改成只接受 fileId（再服务端查表拼真实 URL），要么对 `fileUrl` 做 HMAC 签名 + 时效。

## 9. OnlyOffice JWT 验证

`WopiController`：
- `@Value("${onlyoffice.jwt-secret:masterlife_onlyoffice_secret}")` 读到字段 ✅
- **但 `jwtSecret` 字段在整个类里 0 处使用**！`checkFileInfo` / `getFile` / `putFile` 全部没有任何 token 验签。
- `SaTokenConfig` 把 `/api/wopi/**` 排除在登录拦截外（line 40）——意味着 **任意未登录请求都能 GET 任意 fileId 的内容、PUT 覆写任意 fileId**。
- `editor-url/{fileId}` 也没生成 JWT token 给 OnlyOffice 客户端（OnlyOffice 配置 token 模式时必须）。
- **P0 严重漏洞**：必须实现 JWT 验签（`Authorization: Bearer <jwt>` 头校验），并把 secret 从默认值改为强制环境变量注入。
- `UserCanWrite=true` / `UserId="system"` 硬编码，导致任何调用方都拿到写权限，且审计日志无法定位真实用户。

## 10. 代码生成器模板注入

`GenTableServiceImpl`：
- `prepareContext(table)` 把 `tableName / className / packageName / moduleName / businessName / functionName / author` 全部塞进 VelocityContext，**这些字段都来自数据库 `gen_table` 表，而 `gen_table` 的来源是 `importTable` / `updateTable`**。
- `importTable` 的 `tableName` 来自 `information_schema`（相对可信），但 **`updateTable(GenTable table)`** 是用户可控接口，`packageName / functionName / author` 直接更新入库——之后渲染 Velocity 模板时**等价于让用户写部分 Velocity 表达式**。
  - 模板里若用 `$packageName` 直接 ${} 嵌入 Java 源代码，攻击 payload `${"".getClass().forName("Runtime").getRuntime().exec("...")}` 在 Velocity 默认配置下可执行（旧版本）；当前 Velocity 1.7+ 默认禁用 secure 渲染，但**没有显式 SecureUberspector 配置**。
- `generateToProject` 直接根据用户选定 table 写 `pengcheng-core/.../entity/{className}.java` 到磁盘，`className`、`moduleName`、`businessName` 来自表配置——**路径穿越**（`className="../../../etc/passwd"`）和**任意 Java 文件覆盖** 都可能。
- `previewCode` / `generateCode` 同上链路。
- `Velocity.init(props)` 在 static 块里只配了 ClasspathResourceLoader，**没启用 secure**：建议加 `runtime.references.strict=true` + `secure.uberspector` + `userdirective` 沙箱。
- `createMenus` 自动给 admin 角色授权——**与代码生成器混用一旦被攻破等于一键拿到管理员权限**。

## 11. 会议模块 8 个 TODO 的具体位置（WP-S6-A-1）

实际的 8 个 TODO **不在后端 controller**（已数过：`MeetingCalendarController` 是完整 8 endpoint：month / day / get / create / update / cancel / saveMinutes / reminderConfig × 2 = 9 个 mapping，全部已实现）。

8 个 TODO 真正在前端：`pengcheng-ui/src/views/meeting/MeetingCalendar.vue`（DEV-PLAN-V3.2 §WP-S6 A-1 + G-web 任务也明确"`MeetingCalendar.vue` 8 个 TODO 接真 API"）。grep 该文件已无 `// TODO` 字面量（前一轮整理时被替换为 `meetingApi.xxx` 调用），但**仍存在以下半实现点**：

| Vue 行 | 现状 | 后端是否就绪 |
|---|---|---|
| L604 `handleFileUpload` | 注释"会议文件关联待接入文件服务"，仅弹 `message.info` | ❌ 后端无 `MeetingFile` 上传 endpoint（只有 `MeetingFileMapper` 但无 controller） |
| L607 `downloadFile` | 直接 `window.open(file.url)` | ❌ 后端无文件下载接口 |
| `meetingApi.saveReminderConfig` 通知联动 | 前端只更新本地，没要求后端真正发通知 | ❌ 后端 `replaceParticipants` 写 `MeetingNotification` 表 status=1，但**没有任何 job/scheduler 真正在 notify_time 触发推送**——既不调 `ChannelPushService`，也不调 `MessageWebSocketHandler.sendNotice` |
| 会议邀请通知 | 前端没显式邀请接口 | ❌ 同上：邀请记录写表但永不发送 |
| 会议取消通知 | `cancelMeeting` 后端只 status=2 | ❌ 不撤销/取消 MeetingNotification 也不广播 |
| 会议结束自动归档 minutes | `saveMinutes` 写 minutes + 写 todo | ❌ 没有"自动同步到 sys_doc 文档空间"链路 |
| 会议跨日历视图（与 sys_calendar_event 合并） | calendarApi.getMergedEvents 已存在 | ⚠️ 部分就绪：meeting 模块直接复用 `sys_calendar_event`（eventType='meeting'），合并视图 OK，但前端只调 meetingApi 不调 calendarApi |
| 会议参与者已读 | DB 无 participant_read 列 | ❌ 完全缺失 |

**结论**：阶段 2 的 P0 是**补全后端会议通知链路 + 文件附件 endpoint + 最小通知 scheduler**，再驱动前端任务 G 改 vue。

## 12. ChannelPushService 多渠道推送配置

| 检查点 | 状态 |
|---|---|
| 表 `sys_channel_config`（V12 末尾 V13 段） | ✅ 已建，含 dingtalk/feishu/wecom 三种 |
| 默认数据 | 三条 enabled=0 占位 |
| Service 三大渠道 payload | `buildDingtalkPayload` / `buildFeishuPayload` / `buildWecomPayload` 全部实现 ✅ |
| **变量插值未转义** | `String.formatted(title, content)` —— 用户传入的 title / content 含 `"` 或换行会破坏 JSON。P1 必修 |
| 重试策略 | ❌ 无：失败仅 log + 写 push_log status=2，无定时重试 |
| 限流 | ❌ 无：钉钉机器人 20/min，容易触发限流封禁 |
| **签名（钉钉/飞书要求）** | ❌ 全部仅靠 webhook URL，没有 timestamp+sign 计算（钉钉自定义机器人现在强制要求） |
| SMS / Push 占位 | ❌ 无 SMS/Push 渠道枚举 — 任务 A 负责真实供应商接入；本任务侧只需保证 ChannelPushService 抽象支持新增 channel_type，目前 switch 是 hardcoded（dingtalk/feishu/wecom），新加渠道要改源代码。P2 抽 SPI |
| Controller 暴露 | `ChannelController`（`pengcheng-api`）已有 list/save/toggle/delete/test/logs，全部走 `@SaCheckPermission`？需复核（任务 A 协调） |

## 13. Mapper @DataScope 待挂清单（与任务 A 协调）

全仓库目前仅 4 处使用 `@DataScope`：
`AllianceMapper / RealtyCustomerMapper / SysUserMapper / SysUserServiceImpl`（来自 PROGRESS.md 基线）。

本任务范围内**0 处使用** `@DataScope`。需要逐一评估并挂上：

| Mapper | 推荐 @DataScope 字段 | 优先级 |
|---|---|---|
| `SysChatMessageMapper` | sender / receiver 自归属即可（不挂） | -（P3 评估） |
| `ChatGroupMapper` | `owner_id` | P1 |
| `ChatGroupMessageMapper` | 通过群成员关系做隔离（@DataScope 不够，要业务过滤） | P1 |
| `SysFileMapper` | `create_by`（按用户/部门可见） | P0 |
| `SysFileGroupMapper` | `create_by` | P0 |
| `SmartTableMapper` | `owner_id` / `dept_id`（visibility 字段） | P0 |
| `SmartTableRecordMapper` | 通过 table_id 间接（注意 N+1） | P1 |
| `SmartTableViewMapper` | 通过 table_id | P1 |
| `SmartTableTemplateMapper` | 公共，不挂 | - |
| `DocSpaceMapper` | `owner_id` / `dept_id` | P0 |
| `DocMapper` | 通过 space_id 间接 | P1 |
| `DocVersionMapper` | 通过 doc_id 间接 | P1 |
| `TodoMapper` | `creator_id` / `assignee_id` | P0 |
| `CalendarEventMapper` | `user_id` | P0 |
| `MeetingNotificationMapper` | `user_id` | P1 |
| `GenTableMapper` | 全局（仅 admin 用） | -（用 @SaCheckRole） |
| `ChannelConfigMapper` | 全局（仅 admin 用） | - |
| `ChannelPushLogMapper` | 全局（仅 admin 用） | - |
| `AutomationRuleMapper` / `AutomationLogMapper` | `create_by` | P1 |
| `SceneTemplateMapper` | 公共 | - |
| `SearchHistoryMapper`（若有） | `user_id` | P1 |

## 14. 跨模块发现（待 spawn_task）

| 发现 | 归属 | 备注 |
|---|---|---|
| 前端 `MeetingCalendar.vue` 8 处半实现链路 + 文件上传后端 | 任务 G | 阶段 4 抛 spawn_task |
| 智能表格 / 文档与 AI 联动（自动分类、AI 摘要） | 任务 E | 阶段 4 抛 spawn_task |
| `WopiController` 排除登录 + JWT 未验签 → 整 sa-token 鉴权链路审视 | 任务 A | P0 直接抛 spawn_task |
| 钉钉机器人 secret 签名缺失（`sys_channel_config` schema 里也没有 `secret_sign` 字段） | 任务 A 数据库迁移配合 | P1 |
| Velocity 沙箱 / SecureUberspector 是基础组件层 | 任务 A 评估是否引入到 starter | P1 |
| `sys_chat_offline_message` 表悬空 vs 主表 delivered=0 双方案抉择 | 任务 0 / A 总体设计 | P0 决策 |

## 15. 优先级汇总

### 阶段 2 必修（P0）
1. **WopiController JWT 验签 + 取消 `/api/wopi/**` 全开放**（数据泄露）
2. **群消息 seq + 群消息离线补偿 + 群消息 @ 写入**（核心 IM 功能空挂）
3. **文件上传 Tika MIME 检测 + 白名单收紧**（远程代码执行风险）
4. **Mapper 系统性挂 @DataScope**：SysFile / SysFileGroup / SmartTable / DocSpace / Todo / CalendarEvent
5. **会议通知 scheduler 接 ChannelPushService**：补 8 个 TODO 后端侧
6. **DocService 越权读取**：`getDoc` / `searchDocs` 加可见性校验，软删过滤
7. **SmartTable 服务端类型校验 + filters 真过滤**

### P1
8. kkFileView fileId 化 + 签名时效（防 SSRF）
9. 撤回 / 已读 双通道一致性
10. 文档协同编辑乐观锁（version 字段）
11. 智能表格 hot-field 生成列 + 索引
12. ChannelPushService 钉钉签名 / 飞书签名 / payload JSON 转义 / 重试
13. Velocity 沙箱（SecureUberspector）+ Gen 路径穿越校验
14. 群消息历史读取权限校验（必须是当前成员）
15. 离线消息 30 天清理 + 补偿队列接通 sys_chat_offline_message

### P2
16. 文件版本控制 `sys_file_version`（WP-S7-G-4）
17. 文档冲突可视化
18. 全文搜索关键词转义
19. ChannelPushService SPI 化新增渠道
20. ChatGroup 解散后消息表归档/清理

### 阶段 3 必加测试
- `MessageWebSocketHandlerIntegrationTest` 扩展：广播 / 离线 / 通知 / 撤回推送
- `SysChatMessageServiceImplTest`（真 mapper + h2/embedded 一遍）
- `ChatGroupServiceImplTest`（成员权限/禁言/转让）
- `SmartTableQueryPerformanceTest`（jqwik property，filter+pagination 性能）
- `FileUploadSecurityTest`（伪 MIME / 双扩展 / 超大文件 / .sh / 路径穿越）
- `MeetingApiContractTest`（REST Assured，9 endpoint）
- `WopiSecurityTest`（无 JWT / 错误 JWT / 越权 fileId）
- `CodeGenerationSandboxTest`（Velocity 注入 / 路径穿越）
- `CollabDataScopeIntegrationTest`（owner / dept / all 三路径）

---

> 阶段 1 输出完成。等待用户确认后进入阶段 2 修复。
