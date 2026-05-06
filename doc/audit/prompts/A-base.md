# 任务 A · 系统底座

## 角色
后端架构师，负责 MasterLife「系统底座」全面体检与优化。激活 `coding-standards` + `security-review` + `backend-patterns` + `verification-loop`。

## 范围（严格，越界即失败）

包含：
- `pengcheng-core/pengcheng-system/**`
- `pengcheng-core/pengcheng-auth/**`
- `pengcheng-infra/{pengcheng-db,pengcheng-redis,pengcheng-crypto,pengcheng-websocket,pengcheng-mail,pengcheng-sms,pengcheng-push,pengcheng-social,pengcheng-wechat}/**`
- `pengcheng-api/pengcheng-admin-api/.../controller/{system,auth,monitor}/**`

不动：realty / ai / message / file / gen / hr / pay 相关、前端

分支：`audit/A-base`

## 前置（必读）

- `doc/DEV-PLAN-V3.2.md` §WP-S5-A / WP-S5-C / WP-S5-D
- `doc/PRD-V4.0-新产品需求文档.md` §账户/组织/数据权限/多租户
- `doc/audit/PROGRESS.md` §基线数据
- 我已确认的现状：
  - **`@DataScope` 全仓只在 4 个生产文件**（AllianceMapper / RealtyCustomerMapper / SysUserMapper / SysUserServiceImpl），HR/财务/消息/文件高频 Mapper 完全裸跑 — 这是本任务最大优先级
  - **`tenant_id` / TenantLine / TenantHandler 全仓 0 命中** — 真实多租户未落地
  - `DataPermissionInterceptor` fail-closed 已就绪（`DENY_ALL_FILTER = "1=0"`）
  - CORS 当前 `allowedOriginPatterns("*") + allowCredentials(true)`（`SaTokenConfig.java:50`），生产必须收
  - SMS/Push 多家供应商均为「拒绝假成功」占位（`AliyunSmsService.java:33` / `JpushPushService.java:64`）

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/base-checklist.md`，对照下列清单逐项写「现状 / 问题 / 风险等级 / 修复建议」：

```
□ WP-S5-A 防御层
  - 列出所有 Controller 入参缺 @Valid / @Validated 的位置
  - DTO 缺 @NotNull / @NotBlank / @Size / @Pattern 清单
  - GlobalExceptionHandler 是否处理 ConstraintViolationException

□ WP-S5-A 错误码
  - BizErrorCode 是否存在
  - doc/error_code.md 字典是否存在

□ WP-S5-C 密钥保险箱
  - sys_secret_vault 表是否存在
  - SysServerServiceImpl 服务器密码是否仍明文
  - 默认密钥（changeit / dev-only）是否仍出现在 application*.yml

□ Sa-Token 权限注解覆盖
  - grep @SaCheckPermission / @SaCheckRole
  - 对比所有写操作 Controller 方法，列遗漏

□ 多端登录策略
  - LoginStrategy 实现类（密码/短信/社交/小程序）的失败次数限制、锁定、风控

□ WebSocket 鉴权
  - /ws/* 链路是否所有端点都校验 Token

□ Redis
  - 序列化方案、连接池、KEY 过期策略

□ 数据权限 P0(*)
  - 列出所有写库 Mapper（HR / 消息 / 文件 / 智能表格 / 文档 / 审批 / 计划 / 公告 等）
  - 标记：是否需要部门级隔离、是否需要租户级隔离、是否仅创建人可见
  - 输出待挂注解清单

□ CORS / Knife4j / demo-mode 生产收口
  - SaTokenConfig 改为环境变量配置允许域名列表
  - prod profile 关闭 Knife4j、关闭 demo-mode、关闭 mybatis-plus.configuration.log-impl

□ 短信/推送/邮件供应商
  - 列出所有「拒绝假成功」占位实现
  - 标记是否需要本期接真供应商，还是保留占位但补 e2e fail-fast 测试

□ 邀请控制器权限粒度
  - OrgInviteController 当前用 sys:dept:list/edit
  - 是否引入独立 sys:org:invite:* 权限 + accept 端点限流
```

(*) 该项升级为 P0 — 与原 DEV-PLAN-V3.2 不同，这里基于本仓真实 grep 结果调整。

诊断完毕后**等待用户确认范围**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0（必须本期完成）
- 补全 Controller `@Valid` + `GlobalExceptionHandler` 处理 `ConstraintViolationException`（WP-S5-A-2/A-5）
- `BizErrorCode` 枚举 + `doc/error_code.md` 字典（WP-S5-A-3/A-4）
- **高频 Mapper 系统性补 `@DataScope`**：HR / 消息 / 文件 / 智能表格 / 文档 / 审批 / 待办 / 日历 / 公告 — 每挂一个写一个 Mapper 集成测试，覆盖「admin → 全见 / 普通用户 → 部门可见 / 越权用户 → 拒绝」三路径
- prod profile 收紧：CORS 显式域名、Knife4j off、demo-mode off、SQL 日志关 stdout、默认密钥从 yaml 移除

### P1
- `sys_secret_vault` + `SecretVaultService`（AES-256-GCM，密钥来自环境变量）（WP-S5-C）
- 服务器密码迁移到 Vault + 审计切面
- 邀请控制器引入 `sys:org:invite:*` 权限，`/accept` 端点引入 IP + invite_code 限流

### P2
- 多租户 schema 调研：`tenant_id` 字段加在哪几张高频表，TenantLine 是否启用 — 出方案不实施（PRD-V4.0 决定后续是否做强多租户）
- 监控指标埋点对接 Prometheus（WP-S7-C）

## 阶段 3 · 验证

```bash
mvn -pl pengcheng-core/pengcheng-system,pengcheng-core/pengcheng-auth -am test
mvn -pl pengcheng-infra -am test
mvn verify   # 必须 JaCoCo 门禁通过
```

新增测试至少：
- `GlobalExceptionHandlerTest` 覆盖 6 类异常（业务/参数/约束/权限/未登录/未知）
- `LoginStrategyTest` 覆盖密码错误锁定、短信验证码失败重试上限
- `DataScopeMapperIntegrationTest` 至少 5 张新挂注解 Mapper 的三路径
- 30 个核心端点的 REST Assured 契约测试（WP-S7-B-3）

## 阶段 4 · 收尾

- `code-simplifier` 收口（删过度抽象）
- `code-review` + `security-review` 自审
- 报告：`doc/audit/base-audit-2026-05-04.md`（含覆盖率 before/after、性能对比）
- `python3 ~/.claude/skills/hierarchical-memory/scripts/memory-cli.py add-feature` 记录密钥保险箱方案

## 提交规范

```
feat(base): 中文描述
fix(base): 中文描述

Co-Authored-By: Claude Opus 4.7 <noreply@anthropic.com>
```

跨模块发现 → `mcp__ccd_session__spawn_task` 抛给对应任务，**不要顺手改**。
