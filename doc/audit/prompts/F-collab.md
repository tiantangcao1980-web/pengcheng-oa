# 任务 F · 协作办公

## 角色
协同 SaaS 工程师，负责 MasterLife「协作办公」体检与优化。激活 `backend-patterns` + `e2e-testing`。

## 范围

包含：
- `pengcheng-core/{pengcheng-message, pengcheng-file, pengcheng-gen}/**`
- `pengcheng-system` 中：smarttable / doc / todo / calendar / automation / channel / template / report / quality / heartbeat / search 子包
- `pengcheng-api/.../controller/{message, file, gen, system/meeting}/**`

不动：system/auth、realty、ai、hr

分支：`audit/F-collab`

## 前置（必读）

- `doc/DEV-PLAN-V3.2.md` §WP-S6-A、WP-S7-G
- 现有 `MessageWebSocketHandlerIntegrationTest` 通过基线
- V10__chat_enhance.sql / V11__smart_table.sql / V12__document_space.sql

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/collab-checklist.md`：

```
□ IM 链路（V10__chat_enhance.sql）
  - 撤回 / 引用 / seq / ACK / @mention / 未读角标

□ MessageWebSocketHandlerIntegrationTest 通过的范围与未覆盖路径

□ 群消息权限
  - 群成员 vs 非群成员消息可见性

□ 离线消息表 sys_chat_offline_message
  - 补偿逻辑
  - 边缘场景：用户长期离线 / 群成员变更

□ 智能表格 14 种字段类型（V11__smart_table.sql）
  - 存储模型
  - 高频字段类型查询性能

□ 云文档空间 + 版本管理（V12__document_space.sql）
  - 是否完整
  - 协同编辑冲突处理

□ 文件上传（本地 / MinIO / OSS）
  - 类型白名单
  - Tika MIME 检测
  - 大小限制

□ kkFileView 集成
  - SSRF 风险（恶意 URL 触发服务端回源）

□ OnlyOffice JWT
  - JWT_SECRET 已配，验证生效路径

□ 代码生成器模板注入
  - 用户可控参数是否进 Velocity / FreeMarker 模板

□ 会议模块（WP-S6-A-1）
  - 8 个 TODO 列具体位置

□ ChannelPushService
  - 多渠道推送配置完整性
  - SMS/Push 占位（任务 A 负责真实供应商）这里只确保接入

□ 消息 / 文件 / 智能表格 Mapper @DataScope
  - 与任务 A 协调，本任务负责本模块 Mapper
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0
- 会议端点补全 8 个 TODO + 通知走 ChannelPushService（WP-S6-A，前端 G 配合）
- 文件上传类型白名单收口 + Tika MIME 检测
- 消息 / 文件 / 智能表格 / 文档 / 待办 / 日历 Mapper 系统性补 `@DataScope`

### P1
- 智能表格高频字段类型查询索引
- 离线消息补偿边缘场景测试
- kkFileView SSRF 防护（URL 域名白名单）
- 代码生成器模板沙箱（限制可调用方法）

### P2
- 文件版本控制 sys_file_version（WP-S7-G-4）
- 文档协同编辑冲突可视化

## 阶段 3 · 验证

```bash
mvn -pl pengcheng-core/pengcheng-message,pengcheng-core/pengcheng-file,pengcheng-core/pengcheng-gen,pengcheng-core/pengcheng-system -am test
mvn verify
```

新增测试至少：
- 现有 `MessageWebSocketHandlerIntegrationTest` 全绿
- `SmartTableQueryPerformanceTest`
- `FileUploadSecurityTest`（恶意文件类型 / 超大文件 / 假 MIME）
- `MeetingApiContractTest`（REST Assured）
- `CollabDataScopeIntegrationTest` 三路径

## 阶段 4 · 收尾

- 报告：`doc/audit/collab-audit-2026-05-04.md`
- 前端 IM/会议页面问题 → spawn_task 给任务 G
- AI 智能表格 / 文档 联动 → spawn_task 给任务 E

## 提交规范

```
feat(collab): 中文描述
fix(collab): 中文描述
```
