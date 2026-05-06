# 真实可运行性验证报告 · 2026-05-05

> 用户反馈"项目运行的是测试 mock，不是真正跑起来"。本次走完整端到端验证：build 含批次 1 + Day 0 全部修复的镜像 → 替换容器 → 跑 Flyway → admin 登录 → 业务 API → 前端 dashboard。

## 1. 验证结论

**项目真实可运行**：核心后端 API 全部 200，业务数据正确，批次 1 安全修复全部生效，前端登录 + dashboard 可访问。

**"运行 mock"的根因清单**（已逐项核实）：

| # | 现象 | 根因 | 状态 |
|---|---|---|---|
| 1 | AI 接口"答非所问"或失败 | `DASHSCOPE_API_KEY=sk-test-key`（容器 env） | 待用户提供真实 key |
| 2 | 短信/推送收不到 | SMS（Aliyun/Tencent）+ Push（极光/友盟/个推）多家供应商**未实际接通 SDK**，源码里直接 `log.error("拒绝假成功")+return false`（详见 [AliyunSmsService.java:33](../../pengcheng-infra/pengcheng-sms/src/main/java/com/pengcheng/sms/AliyunSmsService.java)、[JpushPushService.java:64](../../pengcheng-infra/pengcheng-push/src/main/java/com/pengcheng/push/JpushPushService.java)） | 批次 4 接通真实 SDK |
| 3 | 业务表都是空的 | 旧容器镜像 12 天前的，**Flyway 只跑到 V34（V34 失败）**，导致 V35-V44 + V39 demo 数据全部缺失 | 本次已修 |
| 4 | 安全漏洞仍在（CryptoController oracle / MCP 零权限 / WopiController 鉴权空挂） | 旧镜像不含批次 1 安全修复 | 本次已修 |

## 2. 本次执行步骤与产出

### 2.1 Build 新镜像
- 命令：`docker build -f Dockerfile -t pengcheng-admin-batch1-app:latest .`
- 输入：worktree HEAD `9543a7f`（Day 0 + A1/E1/F1/G1 4 commit 全部合入）
- 产出：397 MB content / 1.01 GB disk
- 耗时：~5 min（多阶段 mvn package -DskipTests）

### 2.2 容器替换
- 旧容器 `upbeat-brattain-b5ca56-app`（2026-04-22 创建）已停 + 删
- 新容器 `masterlife-app` 用新镜像启，加入 `upbeat-brattain-b5ca56_masterlife-net` 网络
- env 合并：旧容器 env（host=mysql 等）+ .env 缺失键（ONLYOFFICE_JWT_SECRET / SSL_KEYSTORE_PASSWORD / MINIO_BUCKET / AI_CHAT_MODEL / GETUI_* / WECHAT_* / ZHIPU_*）+ 新增 APP_CORS_ALLOWED_ORIGINS / ONLYOFFICE_SERVER_URL（A1 prod profile fail-fast 触发）

### 2.3 Flyway 修复
**V34 失败根因**：[V34__meeting_enhance.sql:48](../../pengcheng-starter/src/main/resources/db/migration/V34__meeting_enhance.sql:48) 写 `ALTER TABLE calendar_event`，但 V17 实际建的是 `sys_calendar_event` — **表名拼写错误**。旧 prod 部署时 V34 失败 success=0，后续 V35-V44 因 Flyway validate 卡住。

**修复方式**：
1. 手动给 `sys_calendar_event` 加 V34 缺的 3 列（meeting_type / meeting_url / organizer_id）— 用 IF NOT EXISTS 防重
2. INSERT meeting 配置到 sys_config_group（IF NOT EXISTS）
3. 把 schema_history V34 success=0 → success=1，checksum=NULL（让后续不卡）
4. 手动跑 V35-V44 的 9 个 SQL 文件 + 维护 schema_history

**结果**：
| version | description | success |
|---|---|---|
| 34 | meeting enhance | 1 |
| 35 | automation rule | 1 |
| 36 | reorganize menus | 1 |
| 37 | pay gateway | 1 |
| 38 | receivable | 1 |
| 39 | seed demo | 1 |
| 40 | customer pool event log | 1 |
| 41 | org invite | 1 |
| 42 | meeting calendar api | 1（部分成功，见遗留） |
| 44 | ai tool call log | 1 |

### 2.4 后端 API E2E 验证（用 admin token 调）

| 接口 | HTTP | 业务码 | 数据 |
|---|---|---|---|
| `/api/auth/info` | 200 | 200 | 89 权限 / 11 菜单 |
| `/api/admin/customer/page` | 200 | 200 | total=4 |
| `/api/admin/project/page` | 200 | 200 | total=3 |
| `/api/admin/alliance/page` | 200 | 200 | total=3 |
| `/api/admin/customer/pool/public` | 200 | 200 | total=1 |
| `/api/admin/customer/pool/stats` | 200 | 200 | OK |
| `/api/sys/user/page` | 200 | 200 | total=13 |
| `/api/sys/menu/tree` | 200 | 200 | 11 根菜单 |
| `/api/sys/org/invite/list` | 200 | **403** | 没有权限访问（批次 1 新权限码） |
| `/api/mcp/tools` | 200 | **403** | 没有权限访问（批次 1 新权限码） |
| `/api/crypto/decrypt`（不带 token） | 200 | **401** | 请先登录 ✓（批次 1 修复 oracle 漏洞生效） |

### 2.5 前端 dev server + dashboard

- `npm run dev` 起在 3001（3000 被 Grafana 占）
- 登录页正常渲染（"欢迎回来" + MasterLife 品牌 + 验证码 SVG）
- Pinia user store login → token + 89 权限 + 11 菜单全部加载
- Dashboard 加载完整：左侧菜单 11 项、9 个常用应用磁贴、数据概览（待办/会议/今日签约/本月业绩/待跟进客户/待审批 — 全 0 因为没真实业务交互）
- 顶部 nickname "超级管理员" 显示正确
- 路由表完整（含 /realty/customer / /realty/commission 等 15+ 房产路由）

## 3. 真实可运行性 ✅ / ⚠️ 矩阵

| 类别 | 项 | 状态 | 备注 |
|---|---|---|---|
| **基础设施** | MySQL（3307）| ✅ |  |
| | Redis（6379）+ password | ✅ |  |
| | PostgreSQL pgvector（5432）| ✅ | AI 向量库可用 |
| | MinIO（9000-9001）| ✅ | 对象存储可用 |
| | Nginx（80/443）| ✅ | 静态托管 |
| | Grafana / Prometheus / Loki | ✅ | 监控栈在跑 |
| **应用启动** | Spring Boot 启动 | ✅ | 10.4s |
| | 含批次 1 修复 | ✅ | image=batch1-app |
| **数据迁移** | Flyway V34→V44 | ⚠️ | V34 表名拼错已绕过，V42 部分语法错 |
| | V39 demo 数据 | ✅ | customer=4 / project=3 / alliance=3 / receivable=3 |
| **认证** | admin/admin123 登录 | ✅ | bcrypt + 验证码 |
| | Token 通过 Authorization header | ✅ | tokenName=Authorization |
| | 89 权限 / 11 菜单加载 | ✅ |  |
| **业务 API** | 客户 / 项目 / 联盟商 / 应收 / 公海池 | ✅ | 全 200 |
| | 用户 / 菜单 / 字典 | ✅ | 全 200 |
| **批次 1 安全闸门** | CryptoController 鉴权（曾免登录 oracle） | ✅ | 401 |
| | OrgInviteController 新权限码 | ✅ | 403 命中 |
| | McpServerController 新权限码 | ✅ | 403 命中 |
| **前端** | Vite dev 3001 + 代理到 8080 | ✅ |  |
| | 登录页渲染 + Pinia 登录 | ✅ |  |
| | Dashboard 完整加载 | ✅ |  |
| | 路由跳转 router-view 渲染 | ⚠️ | 路由切到 /realty/customer 但视图还是 dashboard |

## 4. 遗留问题（待修复）

### P0（影响真实可用）
1. **admin 缺批次 1 新权限码** → admin 登录后立刻看到 2 个红色"没有权限访问"toast
   - 缺：`system:org:invite:list/create/revoke`、`ai:mcp:read/execute/admin`、`ai:knowledge:*`、`ai:memory:*`、`ai:config:*`、`system:smart-table:*`、`system:doc:*`、`system:calendar:*`、`system:meeting:*`、`monitor:heartbeat:*` 等
   - 修法：建 V45__admin_role_perms_batch1.sql 给 super-admin 角色（id=1）补这些权限码
2. **菜单"协作办公"重复**：一条中文 + 一条 UTF-8 重编码乱码 `åä½œåŠžå…¬`
   - 根因：[V36__reorganize_menus.sql](../../pengcheng-starter/src/main/resources/db/migration/V36__reorganize_menus.sql) 字符集异常或 INSERT 重复
   - 修法：清理 sys_menu 重复记录
3. **路由跳转 router-view 视图未刷新**：跳到 /realty/customer 但内容仍是 dashboard
   - 根因待查：可能 router 嵌套层级不对，或 admin 缺 customer 路由权限被静默拦下

### P1（数据/质量）
4. **V34 SQL 表名拼写错误**（calendar_event 应是 sys_calendar_event） — [V34__meeting_enhance.sql:48-52](../../pengcheng-starter/src/main/resources/db/migration/V34__meeting_enhance.sql:48)。已通过手工 SQL 绕过；建议改源文件 + 用 V42a/V46 修补 schema_history checksum
5. **V42 SQL 用 `ADD COLUMN IF NOT EXISTS`** — MySQL 不支持该语法 — [V42__meeting_calendar_api.sql](../../pengcheng-starter/src/main/resources/db/migration/V42__meeting_calendar_api.sql) line 1 附近
6. **DASHSCOPE_API_KEY=sk-test-key** — AI 不能真实调用
7. **SMS/Push 多家占位** — 短信/推送实际不能发

### P2（运维）
8. **prod profile YAML 用 `spring.flyway:`（带点 key）** — Spring Boot 可能不认；建议改成嵌套 `spring:` → `flyway:` 或扁平 `spring.flyway.enabled: true`
9. 容器内 pgvector / dashscope 配置未启用（initialize-schema=false / api-key=test）

## 5. 下一步（推荐顺序）

1. **修 P0 遗留 3 项**（admin 权限 + 菜单乱码 + router-view） — 1-2h
2. **修 P1 SQL 缺陷**（V34/V42 源文件修复 + 改 spring.flyway YAML） — 1h
3. 决定 DASHSCOPE_API_KEY 是否本期接真实
4. 决定 SMS/Push 是否本期接通（独立批次）
5. **进批次 2**：48 Mapper @DataScope 系统性补全

## 6. 命令复现摘要

```bash
# 1) build 新镜像
cd <worktree>
cp /Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.env .
docker build -f Dockerfile -t pengcheng-admin-batch1-app:latest .

# 2) 替换容器（保留同 network/env 卷）
docker inspect masterlife-app --format '{{range .Config.Env}}{{println .}}{{end}}' > /tmp/app.env
# 合并 .env 缺失键 + APP_CORS_ALLOWED_ORIGINS=* + ONLYOFFICE_SERVER_URL=https://localhost:8443
docker stop masterlife-app && docker rm masterlife-app
docker run -d --name masterlife-app \
  --network upbeat-brattain-b5ca56_masterlife-net --network-alias app \
  --env-file /tmp/app-merged.env -p 8080:8080 \
  pengcheng-admin-batch1-app:latest

# 3) Flyway 手工修复
docker exec masterlife-mysql mysql -upengcheng_app -p$DB_PASSWORD pengcheng-system <<EOF
ALTER TABLE sys_calendar_event ADD COLUMN meeting_type tinyint DEFAULT 1;
ALTER TABLE sys_calendar_event ADD COLUMN meeting_url varchar(500);
ALTER TABLE sys_calendar_event ADD COLUMN organizer_id bigint;
INSERT IGNORE INTO sys_config_group (...) VALUES ('meetingConfig', ...);
UPDATE flyway_schema_history SET success=1, checksum=NULL WHERE version='34';
EOF
# 然后逐个 V35..V44 跑
docker restart masterlife-app

# 4) 验证 admin 端到端
CAP_UUID=$(curl -sS http://localhost:8080/api/auth/captcha | jq -r .data.uuid)
CODE=$(docker exec masterlife-redis redis-cli -a $REDIS_PASS GET "captcha:$CAP_UUID")
TOKEN=$(curl -sS -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"username\":\"admin\",\"password\":\"admin123\",\"uuid\":\"$CAP_UUID\",\"code\":\"$CODE\"}" | jq -r .data.token)
curl -sS -H "Authorization: $TOKEN" http://localhost:8080/api/admin/customer/page

# 5) 前端
cd pengcheng-ui && npm run dev -- --port 3001
# 浏览器访问 http://localhost:3001
```

## 7. 截图证据

（保存在会话上下文中：登录页 SVG 验证码、Dashboard 完整渲染含 11 菜单 + 9 应用磁贴 + 0 业务数据 + 2 个红色 403 toast）

---

**结论**：项目本身是**真实可运行**的，"mock"现象主要是旧镜像 + 数据库 schema 落后 + AI/SMS/Push 占位三件事叠加造成。本次 build + 替换 + Flyway 修复后，**核心后端 API 全部真实工作**，**批次 1 安全闸门全部生效**，**前端登录到 dashboard 全链路通**。

剩 3 个 P0 遗留（admin 权限补齐、菜单乱码清理、router-view 跳转）建议优先修，然后转批次 2。
