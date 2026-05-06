# 任务 A · 系统底座 · 诊断清单（2026-05-04）

> 范围：`pengcheng-core/{pengcheng-system,pengcheng-auth}` + `pengcheng-infra/{db,redis,crypto,websocket,mail,sms,push,social,wechat}` + `pengcheng-api/pengcheng-admin-api/.../controller/{system,auth,monitor}`
>
> 阶段 1：诊断（不动手改）。共 27 个 in-scope Controller、113 个写入端点、51 个 system Mapper、4 个 LoginStrategy、9 个 infra 子模块。
>
> 风险等级定义：P0 = 安全/数据正确性高危，必须本期；P1 = 治理欠账，本期或下期；P2 = 优化/调研，可推后。

## 1. 防御层（WP-S5-A）

| 检查项 | 现状 | 问题 | 风险等级 | 修复建议 |
|---|---|---|---|---|
| Controller 入参 `@Valid` / `@Validated` | `grep -rn "@Valid\|@Validated"` 在 27 个 in-scope Controller 中 **0 命中** | 113 个写入端点（POST/PUT/DELETE）全部裸跑，DTO 无任何校验 | **P0** | 给所有 `@RequestBody` 加 `@Valid`；DTO 加 `@NotNull/@NotBlank/@Size/@Pattern` |
| DTO Bean 校验注解 | `SysUserController.UserRequest:178-183` / `OrgInviteController.CreateInviteRequest:64-69` / `AdminAuthController.RegisterRequest:297-305` / `SmsCodeRequest:313-316` / `PasswordRequest:308-311` / `TestPaymentRequest:148-151` / `TestEmailRequest:166-169` 等 7+ 个内嵌 DTO 全部裸 `@Data`，**无任何 jakarta.validation 注解** | 注册手机号/邮箱、邀请邮箱、邮件 to 字段全靠手写 if/else 校验，规则散落 + 容易遗漏 | **P0** | 集中规则：手机号 `@Pattern(regexp="^1[3-9]\\d{9}$")`、邮箱 `@Email`、用户名 `@Pattern(regexp="^[a-zA-Z0-9_]{4,20}$")`；DTO 移到独立 `dto/` 包 |
| GlobalExceptionHandler 处理 ConstraintViolationException | `pengcheng-common/.../GlobalExceptionHandler.java:95-106` **已处理**（含 violations 拼接） | 无问题，handler 已覆盖 9 类异常（Business/IllegalState/NotLogin/NotPermission/NotRole/MethodArgumentNotValid/Bind/ConstraintViolation/Runtime/IllegalArgument/Exception 兜底） | P2 | 现状达标。仅需补 `MissingServletRequestParameterException` 与 `HttpMessageNotReadableException` 两类常见反序列化异常的友好提示 |
| @ControllerAdvice 冲突 | 全仓 5 个：`GlobalExceptionHandler` / `RealtyExceptionHandler` / `AiExceptionHandler` / `EncryptResponseBodyAdvice` / `DecryptRequestBodyAdvice` | 多个 ExceptionHandler 之间未声明 `@Order`，Realty/AI 子异常可能被全局兜底吞掉 | P1 | 给 GlobalExceptionHandler 显式 `@Order(Ordered.LOWEST_PRECEDENCE)` 兜底，子模块 handler `@Order(Ordered.HIGHEST_PRECEDENCE)` |

## 2. 错误码体系

| 检查项 | 现状 | 问题 | 风险等级 | 修复建议 |
|---|---|---|---|---|
| `BizErrorCode` 枚举存在性 | `pengcheng-common/.../BizErrorCode.java:11-21` 存在但**仅 5 个码**：BAD_REQUEST(400) / UNAUTHORIZED(401) / FORBIDDEN(403) / BUSINESS_ERROR(500) / INTERNAL_ERROR(500) | 业务侧仍大量直接 `throw new BusinessException("中文文案")`（PasswordLoginStrategy / SmsCodeLoginStrategy / AdminAuthController / OrgInviteServiceImpl 等），错误码缺失，前端无法做差异化处理 | **P0** | 拆分子枚举：`AuthErrorCode`（10001~ 用户/密码/锁定/验证码）、`UserErrorCode`、`InviteErrorCode`、`PermissionErrorCode`；BusinessException 接 enum 而非 String |
| `doc/error_code.md` 字典 | `find . -name error_code*` **0 命中** | 无字典，前后端契约靠口头 | **P0** | 由本任务输出 `doc/error_code.md`，分模块列出 code/message/触发场景 |
| Result 兜底码 | `Result.fail(code,msg)` 现有签名良好 | OK | - | - |

## 3. 密钥保险箱（WP-S5-C）

| 检查项 | 现状 | 问题 | 风险等级 | 修复建议 |
|---|---|---|---|---|
| `sys_secret_vault` 表 | `find . -name "sys_secret*"` **0 命中** | 不存在 | P1 | 设计表 + Flyway V*；字段：id/secret_name/cipher_text/iv/key_version/owner/scope/created_at/rotated_at |
| 服务器密码加密 | `SysServerServiceImpl.java:117-130` 已用 `cryptoService.encrypt/decrypt` 包装 password/privateKey/passphrase | **未明文**，但加密密钥本身在哪？`CryptoServiceImpl` 在 `pengcheng-system/service/impl/CryptoServiceImpl.java`（非 vault），密钥来源需溯源 | P1 | 迁移到 `SecretVaultService`（AES-256-GCM，主密钥来自环境变量 `MASTERLIFE_VAULT_KEY`），并加审计切面 |
| 默认密钥出现在 application*.yml | `application-prod.yml:6` `SSL_KEYSTORE_PASSWORD:changeit` 默认值；`application.yml:28` knife4j basic.password=admin（虽然 enable=false）；`application-dev.yml:60-61` `MINIO_ACCESS_KEY:minioadmin / MINIO_SECRET_KEY:minioadmin`；`application-dev.yml:71` `ONLYOFFICE_JWT_SECRET:masterlife_onlyoffice_secret` | prod 的 `changeit` 默认值是高危：若 ENV 未注入会落到这里；OnlyOffice JWT 密钥写死 | **P0** | prod profile 删除所有默认值（必须强制 ENV）；dev profile 标注「仅本地」；CI 增加 grep 守卫拒绝 `:changeit\|:admin\|:minioadmin\|:masterlife_` |
| RSA 私钥/AES 主密钥来源 | `CryptoConfigProvider` 接口；实际值由 `pengcheng-system/.../CryptoServiceImpl` 加载（位置在范围外，但被 SaTokenConfig 设为免登录暴露 `/api/crypto/decrypt`） | `/api/crypto/decrypt` 端点 + 免登录 + 无限速 = 经典 padding oracle 风险 | **P0** | 删除 decrypt 测试端点，或加 `@SaCheckPermission("system:crypto:test")` + 限制 dev profile 才注册 |

## 4. Sa-Token 权限注解

| Controller | 写入端点数 | @SaCheckPermission 命中 | 风险等级 | 备注 |
|---|---|---|---|---|
| `system/SmartTableController` | 16 | **0** | **P0** | 整个智能表格（创建/字段/记录/视图/模板）零权限 — 任何登录用户均可建/删/改任意表 |
| `system/CalendarController` | 3 | **0** | **P0** | 日历事件可被任意用户创建/改/删；GET /team 还能看任意 dept |
| `system/DocController` | 9 | **0** | **P0** | 云文档空间/文档/版本/移动/恢复/导出全裸 |
| `system/TodoController` | 6 | **0** | P1 | 仅本人 todo，但无范围限制使他人 ID 也能改 |
| `system/SysConfigGroupController` | 5 | **0** | **P0** | `/sys/config-group/{groupCode}` POST 任意改安全/支付/邮件配置；`/test-email` 可让服务器主动发邮件给任意收件人（钓鱼）；`/generate-keys` 暴露 RSA 生成 |
| `system/ChannelController` | 5 | **0** | **P0** | broadcast 任意发全员推送；toggle 任意启停渠道 |
| `system/GlobalSearchController` | 0（只读） | 0 | P2 | 只读但缺 `@SaCheckLogin` 兜底 |
| `system/meeting/MeetingCalendarController` | 6 | **0** | **P0** | 任意用户创建/取消/改任何会议 |
| `monitor/HeartbeatController` | 3 | **0** | P1 | 任意用户触发 runFullCheck() |
| `monitor/DashboardController` | 0 | 0 | P1 | 用户/角色/菜单全表 count 暴露 |
| `auth/AdminAuthController` | 6 | **0** | P1 | 登录/注册/sms-code 本就免登录；`/profile` PUT、`/password` POST 是登录态但无权限注解（自己改自己 OK） |
| `auth/WechatMpAuthController` | 2 | **0** | P1 | callback 自动注册时密码硬编码 `123456`（line 72）— 与登录策略不一致 |
| `auth/CryptoController` | 1 | **0** | **P0** | `/decrypt` 端点 + 免登录路径 = 主动解密 oracle |
| `system/SysUserController` | 9 | **9** | OK | 全覆盖 |
| `system/SysDeptController` | 6 | **6** | OK | 全覆盖 |
| `system/SysRoleController` | 5 | **5** | OK | 全覆盖 |
| `system/SysPostController` | 7 | **7** | OK | 全覆盖 |
| `system/SysMenuController` | 5 | **5** | OK | 全覆盖 |
| `system/SysDictTypeController` | 5 | **5** | OK | 全覆盖 |
| `system/SysDictDataController` | 5 | **5** | OK | 全覆盖 |
| `system/AutomationController` | 6 | **7** | OK | 全覆盖 |
| `system/OrgInviteController` | 3 | **3** | P0 | 见 §11 |
| `monitor/SysServerController` | 9 | **9** | OK | 全覆盖（含密码字段过滤） |
| `monitor/MonitorController` | 7 | **7** | OK | 全覆盖 |
| `monitor/SysJobController` | 9 | **9** | OK | 全覆盖 |
| `monitor/SysLoginLogController` | 3 | **3** | OK | 全覆盖 |
| `monitor/SysOperLogController` | 3 | **3** | OK | 全覆盖 |

**统计：27 个 Controller 中 13 个无任何 SaCheckPermission，覆盖 60+ 个写入端点。**

## 5. 多端登录策略（pengcheng-auth）

| 策略 | 文件 | 失败次数限制 | 验证码 | 锁定 | 风控 | 备注 |
|---|---|---|---|---|---|---|
| `PasswordLoginStrategy` | `strategy/PasswordLoginStrategy.java` | ✅ `LOGIN_RETRY_KEY+username` 计数 + ttl | ✅ image/slider/sms 三类 | ✅ 锁定时间从 `configHelper.getLockTime()` 读 | ❌ 无 IP 维度 | 「滑块」校验是字符串等值 `"slider_verified"`（line 91）— 客户端可伪造，**形同虚设** |
| `SmsCodeLoginStrategy` | `strategy/SmsCodeLoginStrategy.java` | ❌ **完全没有失败计数** | ❌ 无图形/滑块二次校验 | ❌ 无锁定 | ❌ 无 IP 维度 | 仅 60s/手机号发送间隔（在 AdminAuthController:138）；**自动注册无审核**（line 71-95）— 攻击者可批量注册手机号占用 |
| `SocialLoginStrategy` | `strategy/SocialLoginStrategy.java` | ❌ | n/a | ❌ | ❌ | 三方平台兜住，但 unionId 字段已被移除（line 74 注释承认） |
| `MiniProgramLoginStrategy` | `strategy/MiniProgramLoginStrategy.java` | ❌ | n/a | ❌ | ❌ | wxCode 兜住；密码用 `SecureRandom` 24 字节是好实践 |

**风险等级：SMS 登录无失败次数限制 = P0**（短信轰炸 + 暴力撞验证码）。

## 6. WebSocket 鉴权

| 检查项 | 现状 | 问题 | 风险等级 |
|---|---|---|---|
| 握手拦截器 | `pengcheng-infra/pengcheng-websocket/.../WebSocketHandshakeInterceptor.java` 通过 query string `?token=xxx` 校验 sa-token | URL token 会进 access log + nginx 日志 + 浏览器历史 | **P0** |
| 是否所有 `/ws/*` 都注册了拦截器 | `pengcheng-api/pengcheng-admin-api/.../websocket/WebSocketConfig.java` **不在范围内**，需任务 F 协作 | 无法独立确认；范围内 `WebSocketContainerConfig` 只设缓冲区/超时，未挂拦截器 | P1 |
| 容器配置 | `WebSocketContainerConfig` setMaxTextMessageBufferSize=8192 / IdleTimeout=60s | 8KB 太小（含图片消息会切片）；超时 60s 偏短 | P2 |

## 7. Redis

| 检查项 | 现状 | 问题 | 风险等级 |
|---|---|---|---|
| 序列化方案 | 全仓只用 `StringRedisTemplate` 直接存 String，没有自定义 RedisTemplate Bean | 无 Bean = Spring Boot 默认 JdkSerializationRedisSerializer，二进制不可读，且不支持复杂类型 | P1 |
| `pengcheng-infra/pengcheng-redis` | 模块**只有 pom.xml，src 为空** | 模块无实际代码，存在感全靠 spring-boot-starter-data-redis 默认装配 | P1 |
| 连接池 | `application-prod.yml:24-29` lettuce.pool 配了 max-active=8 / max-idle=8 | 8 连接对生产偏小（多副本拉伸时不够） | P2 |
| KEY 过期策略 | `captcha:` 5min / `sms:login:` 5min / `sms:limit:` 60s / `login:retry:` lockTime（散落多文件） | KEY 命名前缀分散：`captcha:`、`sms:login:`、`sms:limit:`、`login:retry:`、`ai:`，无 envId/服务名前缀，多环境共用 Redis 时会撞 | P1 |
| 缓存防穿透/雪崩 | 全仓未见缓存预加载与互斥重建 | 不在本期范围 | P2 |

## 8. 数据权限 @DataScope 待挂注解清单（P0）

`@DataScope` 原理：MybatisPlusInterceptor 注入 `WHERE` 条件，**只对 SELECT 生效**（`DataPermissionInterceptor.java:54`）。`fail-closed` 已就绪：未匹配任何角色规则返回 `1=0`。

> ⚠️ UPDATE/DELETE 不受拦截器保护，业务代码必须自行校验 owner — 本期所有 P0 Mapper 修补必须配 service 层校验。

### 8.1 范围内（pengcheng-system）51 Mapper · 仅 `SysUserMapper.selectUserPage` 挂了

| Mapper | 文件 | 推荐策略 | 优先级 | 备注 |
|---|---|---|---|---|
| `SmartTableMapper` / `SmartTableFieldMapper` / `SmartTableRecordMapper` / `SmartTableViewMapper` / `SmartTableTemplateMapper` | `system/smarttable/mapper/` 5 个 | 创建人 + 部门（`userAlias=create_by, deptAlias=dept_id`） | **P0** | SmartTable 是「私人/团队工作表」，绝对不能跨用户可见 |
| `CalendarEventMapper` | `system/calendar/mapper/CalendarEventMapper.java` | 创建人（自有 user_id 字段） | **P0** | 私人日历泄漏 |
| `TodoMapper` | `system/todo/mapper/TodoMapper.java` | 创建人 | **P0** | 私人待办 |
| `MeetingMinutesMapper` / `MeetingNotificationMapper` / `MeetingFileMapper` | `system/meeting/mapper/` 3 个 | 部门 | **P0** | 会议纪要常含敏感决议 |
| `DocMapper` / `DocSpaceMapper` / `DocVersionMapper` | `system/doc/mapper/` 3 个 | 创建人 + 部门（`creatorId/owner_id`） | **P0** | 云文档跨租户泄漏 |
| `PmProjectMapper` / `PmProjectMemberMapper` / `PmTaskMapper` / `PmMilestoneMapper` / `PmTaskDependencyMapper` / `PmProjectStatusColumnMapper` | `system/project/mapper/` 6 个 | 部门 + 项目成员关联 | P0 | 项目管理需团队隔离 |
| `OrgInviteMapper` | `system/invite/mapper/OrgInviteMapper.java` | 部门管理员可见本部门 | **P0** | 邀请码列表跨部门会泄漏邮箱/手机号 |
| `ChannelConfigMapper` / `ChannelPushLogMapper` | `system/channel/mapper/` 2 个 | 仅 admin（`@SaCheckRole`） | P1 | 渠道配置仅运维操作 |
| `HeartbeatLogMapper` | `system/heartbeat/mapper/HeartbeatLogMapper.java` | 创建人 | P1 | 巡检告警按用户分发 |
| `AutomationRuleMapper` | `system/automation/mapper/AutomationRuleMapper.java` | 创建人 + 部门 | P1 | 自动化规则按团队 |
| `KpiScoreMapper` / `KpiTemplateMapper` / `KpiPeriodMapper`（system 内副本） | `system/hr/mapper/` 3 个 | **已停用**（注释说由 pengcheng-hr 模块提供） | - | 跳过，转抛单到任务 D |
| `SearchHistoryMapper` | `system/search/mapper/SearchHistoryMapper.java` | 创建人 | P1 | 搜索历史是个人 |
| `DailyReportMapper` | `system/report/mapper/DailyReportMapper.java` | 创建人 + 部门 | P0 | 日报跨部门看 |
| `SalesQualityScoreMapper` / `SalesVisitMapper` / `SalesVisitTagMapper` | `system/quality/mapper/` + `system/visit/mapper/` 3 个 | 创建人 + 部门 | P1 | 销售质检/拜访是销售域延伸（也可抛单到任务 B） |
| `SceneTemplateMapper` / `SceneTemplateUsageMapper` | `system/template/mapper/` 2 个 | 公共可读（无 @DataScope）+ 仅 admin 可写 | P2 | 模板属公共资源 |
| `SysOperLogMapper` / `SysLoginLogMapper` | `system/mapper/` 2 个 | 仅 admin（`@SaCheckRole`） | P1 | 审计日志收口 |
| `SysServerMapper` | `system/mapper/SysServerMapper.java` | 仅 admin | P1 | 服务器密码已加密但元信息仍敏感 |
| `SysUserBlacklistMapper` | `system/mapper/SysUserBlacklistMapper.java` | 仅 admin | P1 | - |
| `SysConfigGroupMapper` / `SysMenuMapper` / `SysDictTypeMapper` / `SysDictDataMapper` / `SysPostMapper` / `SysRoleMapper` / `SysRoleMenuMapper` / `SysRoleDeptMapper` / `SysUserPostMapper` / `SysUserRoleMapper` / `SysDeptMapper` | `system/mapper/` 11 个 | 系统配置类：仅 admin / 公共可读 | P2 | 系统级配置不需要 dept 隔离 |

### 8.2 P0 Mapper 集中清单（本期必挂）

```
共 22 个高频 Mapper：
- smarttable × 5
- calendar × 1
- todo × 1
- meeting × 3
- doc × 3
- project × 6
- invite × 1
- report × 1
- search × 1
合计 22
```

## 9. CORS / Knife4j / demo-mode 生产收口

| 检查项 | 当前 | 问题 | 风险等级 | 修复建议 |
|---|---|---|---|---|
| CORS | `SaTokenConfig.java:50-57` `allowedOriginPatterns("*") + allowCredentials(true) + maxAge(3600)` | 主流浏览器对 `*` + credentials 的组合会拒；安全上等于无限信任源 | **P0** | 抽 `pengcheng.security.cors.allowed-origins` 数组配置；prod 强制非空白名单；dev 默认 `http://localhost:5173` |
| Knife4j prod 开关 | `application.yml:21` `knife4j.enable: true`；prod 未关 | prod 暴露所有 API 文档 + 在线调试 | **P0** | `application-prod.yml` 加 `springdoc.api-docs.enabled: false / swagger-ui.enabled: false / knife4j.enable: false` |
| demo-mode | `application-prod.yml:78` `pengcheng.demo-mode: true` | **生产长期演示模式 = 任意写操作被拒**；这要么是部署遗留要么是配错 | **P0** | prod 默认 `false`，由独立 demo profile 启用 |
| MyBatis SQL 日志 | `application-prod.yml:36` `log-impl: org.apache.ibatis.logging.stdout.StdOutImpl` | **生产打全量 SQL 到 stdout** = 日志爆量 + 敏感字段（手机号/密码 hash）入 ELK | **P0** | prod 删除 `log-impl` 配置或换 `Slf4jImpl` + logger level WARN |
| 邀请 accept 端点 | `OrgInviteController.java:56-61` 免权限检查（业务上必须） | **无 IP/code 限流**，可暴力枚举 invite_code | **P0** | 见 §11 |

## 10. 短信/推送/邮件供应商

| 服务 | 文件 | 状态 | 行为 | 风险等级 |
|---|---|---|---|---|
| AliyunSmsService | `infra/sms/.../AliyunSmsService.java:32-39` | 占位 | log.error("拒绝假成功") + return false | OK |
| TencentSmsService | `infra/sms/.../TencentSmsService.java:33-40` | 占位 | 同上 | OK |
| ConsoleSmsService | `infra/sms/.../ConsoleSmsService.java` | 真（控制台输出） | 真发到控制台（dev 用） | OK |
| JpushPushService | `infra/push/.../JpushPushService.java:64` | 占位 | log + return false | OK |
| GetuiPushService | `infra/push/.../GetuiPushService.java:64` | 占位 | log + return false | OK |
| UmengPushService | `infra/push/.../UmengPushService.java:64` | 占位 | log + return false | OK |
| ConsolePushService | `infra/push/.../ConsolePushService.java` | 真 | dev 用 | OK |
| EmailService | `infra/mail/.../EmailService.java` | 真 | JavaMailSender 完整实现 | OK |

**结论：占位实现的「拒绝假成功」语义已正确（不会误以为发送成功）。本期不需要接真供应商，但需补 e2e fail-fast 测试**：让 PasswordLoginStrategy.validateCaptcha 走 sms 分支时，AliyunSmsService 返回 false → AdminAuthController 抛 BusinessException「短信发送失败」 → 前端显示。**P1**

## 11. 邀请控制器权限粒度

| 检查项 | 现状 | 问题 | 风险等级 |
|---|---|---|---|
| 创建邀请权限 | `OrgInviteController.java:35` `@SaCheckPermission("sys:dept:edit")` | 用错权限码 — 邀请功能不该和「编辑部门」共用 | P1 |
| 列表权限 | line 29 `@SaCheckPermission("sys:dept:list")` | 同上 | P1 |
| 撤销权限 | line 49 `@SaCheckPermission("sys:dept:edit")` | 同上 | P1 |
| accept 端点限流 | line 56-61 无 IP 限流、无 invite_code 失败计数 | invite_code 是 6-8 位随机字符（未确认长度），可暴力枚举接管账号 | **P0** |
| accept 端点幂等 | `@RepeatSubmit`（line 57）只防同 token 短时间重复 | 不防多 token 撞 code | **P0** |
| 默认过期 | `OrgInviteServiceImpl.java:38` `DEFAULT_EXPIRE_DAYS = 7` | 7 天偏长（行业 24-72h） | P2 |

修复建议：
1. 新增权限码 `sys:org:invite:list/add/revoke`
2. accept 端点：`@RateLimiter(key="ip", limit=10, period=60s)` + invite_code 失败 5 次锁 30 分钟
3. invite_code 用 8 位字母数字（基数 36⁸ ≈ 2.8×10¹²）

## 12. 跨模块抛单（写给其他任务）

| 抛给 | 描述 | 来源文件 |
|---|---|---|
| **任务 D（HR）** | `pengcheng-core/pengcheng-hr/.../mapper/` 12 个 Mapper（CompensateRequest/SignInRecord/Attendance/Leave/Kpi*/Employee*）**0 个** 挂 @DataScope，必须本期统一补 | `find pengcheng-core/pengcheng-hr -name "*Mapper.java"` |
| **任务 F（协作）** | `pengcheng-core/pengcheng-message/.../mapper/` 8 个 Mapper（ChatGroup*/Notification/SysNotice/SysChatMessage/MessageCategory/SysUserNotice）**0 个** 挂 @DataScope，IM/通知跨用户泄漏 | 同上 |
| **任务 F（协作）** | `pengcheng-core/pengcheng-file/.../mapper/` 2 个 Mapper（SysFile/SysFileGroup）**0 个** 挂 @DataScope，文件可被任意用户列出 | 同上 |
| **任务 F（协作）** | WebSocket 主拦截器在 `pengcheng-api/.../websocket/WebSocketConfig.java`（不在 A 范围），需确认每个 endpoint 都挂 `WebSocketHandshakeInterceptor`，且 token 改从 header 而非 query | - |
| **任务 G（前端）** | URL 中含 token 的 WebSocket 连接需改为 protocol 头或 first frame auth | - |
| **任务 0（统筹）** | `WechatMpAuthController.java:72` 自动注册时硬编码默认密码 `"123456"`，与 `MiniProgramLoginStrategy` 的 SecureRandom 不一致 | `controller/auth/WechatMpAuthController.java` |
| **任务 0（统筹）** | `application-prod.yml:78` `demo-mode: true` 进入生产是 Day 0 漏网项 | - |
| **任务 E（AI）** | `TodoController.java:96` `extractWithLlm` 使用裸 ObjectMapper 解析模型返回，未做 schema 校验，模型注入风险 | - |

## 13. 优先级汇总

### P0（必须本期完成 · 共 12 项）

1. **Controller @Valid 全覆盖 + DTO Bean Validation 注解**（§1，113 端点）
2. **BizErrorCode 体系扩充 + `doc/error_code.md` 字典**（§2）
3. **13 个无权限 Controller 补 @SaCheckPermission**（§4，60+ 端点）：
   - SmartTableController（16）/ DocController（9）/ MeetingCalendarController（6）/ ChannelController（5）/ SysConfigGroupController（5）/ TodoController（6）/ CalendarController（3）/ HeartbeatController（3）/ CryptoController（1）等
4. **22 个高频 Mapper 系统性挂 @DataScope**（§8.2）：smarttable×5 / calendar / todo / meeting×3 / doc×3 / project×6 / invite / report / search
5. **CORS 收口**：抽 `allowed-origins` 配置，prod 强制白名单
6. **Knife4j prod 关闭**（springdoc + knife4j 三处 enabled=false）
7. **`pengcheng.demo-mode: true` 在 prod 改为 false**
8. **MyBatis SQL stdout 日志在 prod 关闭**
9. **`SSL_KEYSTORE_PASSWORD:changeit` 等所有默认密钥从 yaml 移除**（含 OnlyOffice JWT、MinIO）
10. **CryptoController.decrypt 端点收口**（删或加权限+限流）
11. **SmsCodeLoginStrategy 加失败次数限制**
12. **OrgInviteController.accept 端点 IP + invite_code 限流**

### P1（治理欠账 · 共 9 项）

13. `sys_secret_vault` 表 + `SecretVaultService`（AES-256-GCM）
14. 服务器密码迁移 Vault + 审计切面
15. OrgInviteController 引入独立 `sys:org:invite:*` 权限
16. ChannelController（5 端点）权限补强
17. HeartbeatController / DashboardController 权限补强
18. WechatMpAuthController 默认密码 `123456` 改 SecureRandom
19. WebSocket token 从 query 移到 header
20. Redis KEY 加 envId/服务名前缀
21. SMS / Push 占位实现的 e2e fail-fast 测试

### P2（优化/调研 · 共 6 项）

22. RedisTemplate Bean 加 Jackson2 序列化器
23. lettuce.pool max-active 调到 16+
24. Knife4j basic 鉴权改为 dev profile only
25. WebSocket maxTextMessageBufferSize 调到 64KB
26. 多租户 schema 调研（PRD-V4.0 决定）
27. invite_code 默认过期 7d → 48h

---

## 附录：基线统计

- **范围内代码量**：51 system Mapper + 27 in-scope Controller + 4 LoginStrategy + 9 infra 模块（其中 redis/websocket 几乎空壳）
- **写入端点总数（in-scope）**：113
- **现有 @DataScope（in-scope）**：1（仅 `SysUserMapper.selectUserPage`）
- **现有 @SaCheckPermission（in-scope）**：约 120（集中在 14 个 Controller，13 个 Controller 完全无权限）
- **多租户落地度**：0（`tenant`/`TenantLine`/`TenantHandler` 全仓 0 命中，与 PROGRESS.md §0 一致）
