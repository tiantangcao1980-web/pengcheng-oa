# pengcheng V1.0 修复 + V1.1 功能 + 工程加固 PR 描述

> 本文档配合 [`COMMIT-PLAN.md`](./COMMIT-PLAN.md) 与 [`MOBILE-DEV-TEST-PLAN.md`](../pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md)、[`RELEASE-RUNBOOK.md`](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md) 阅读，目标是让审阅者在 5 分钟内完成「概览 + 风险定位 + 上线步骤」三件事。

---

## TL;DR

- V1.0 修关键 Bug（readNotice 路径 / TabBar Badge / 拍照打卡硬编码 URL / PC 库组件误用 / QUICK-START 文档对齐）+ V1.1 拍照打卡 / 扫码签到 photoUrl / 语音消息 / 消息撤回 + 工程加固（schema 一致性 verify / WebSocket ticket / CI 双 job）。
- **48 个文件改动**（35 modified + 13 新增条目）、**3 个 SQL migration（V10 / V11 / V12）+ 配套 rollback**、**11 个 commit 提案**、`+1995 / -287` 行；前端 `npm run verify` 三脚本已对齐 67 个前端调用 / 459 个后端路径。
- **上线依赖严格按序**：**SQL → 后端 → 前端**，任何反向操作（先发前端 / 先发后端再升库）都会触发 `Unknown column` 故障。详见 [RELEASE-RUNBOOK § 二](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md)。

---

## 改动概览

按 [`COMMIT-PLAN.md`](./COMMIT-PLAN.md) 的 11 个 commit 提案分组（依赖顺序自上而下）：

| # | 模块 | 改动类别 | 文件数 | 关键 commit 标题 |
|---|---|---|---|---|
| 1 | 工程基础设施 | chore(verify) | 4 | 扩展 verify 脚本覆盖率 + 新增 schema 一致性校验（T6+T7+L） |
| 2 | 移动端 | fix(mobile) | 3 | readNotice 路径 + TabBar Badge fail 回调 + 移除 PC 库组件（T1+T3+T4） |
| 3 | 文档 | docs(quick-start) | 1 | 对齐登录方式说明（T5） |
| 4 | 后端 + SQL | feat(attendance) | 12 | 拍照打卡 + 扫码签到 photoUrl 端到端后端（T2+G，含 V10/V12 + rollback） |
| 5 | 后端 | feat(file) | 1 | 按 URL 清理孤儿文件接口 DELETE /api/sys/file/by-url（H） |
| 6 | 移动端 | feat(attendance) | 3 | 拍照打卡 + 扫码签到 photoUrl 前端闭环（T2+G+H 前端） |
| 7 | 全栈 + SQL | feat(chat) | 9 | 语音消息端到端 duration（T8+E，含 V11 + rollback + utils/recorder.js） |
| 8 | 全栈 | feat(chat) | 11 | 消息撤回多端同步 + msgType=99 占位 + 列表预览统一（J） |
| 9 | 安全 | feat(websocket) | 6 | WebSocket ticket 一次性鉴权替代长期 token（K） |
| 10 | CI | ci | 2 | 前端 verify + 后端 mvn test-compile 双 job 流水线 + PR 模板（M） |
| 11 | 文档 + 测试 | test(e2e) + docs | 11+ | E2E 骨架（9 用例）+ 发布手册 + 移动端测试计划（I+F+N） |

> 部分文件跨多个 commit（如 `utils/api.js` / `utils/websocket.js` / `pages/chat/index.vue` / `pages/group-chat/index.vue` 共享多 Track 改动），COMMIT-PLAN 第 562 行起列出了 `git add -p` 的拆分指引。

### 顶层目录改动统计

| 路径 | 修改 | 新增 | 说明 |
|---|---|---|---|
| `pengcheng-api/pengcheng-admin-api/` | 4 | 1 | 控制器 + Redis ticket 实现 |
| `pengcheng-api/pengcheng-app-api/` | 3 | 0 | App 端打卡控制器 + DTO |
| `pengcheng-core/pengcheng-hr/` | 6 | 0 | 考勤 entity / DTO / service |
| `pengcheng-core/pengcheng-message/` | 7 | 0 | 私聊 / 群聊 entity / service |
| `pengcheng-infra/pengcheng-websocket/` | 1 | 1 | 握手拦截器 + ticket 接口 |
| `pengcheng-uniapp/pages/` | 7 | 0 | 移动端业务页 |
| `pengcheng-uniapp/scripts/` | 2 | 1 | verify 三脚本 |
| `pengcheng-uniapp/utils/` | 2 | 1 | api / websocket / recorder |
| `pengcheng-uniapp/test/e2e/` | 0 | 多 | mocha + miniprogram-automator 骨架 |
| `pengcheng-uniapp/doc/` | 0 | 2 | RELEASE-RUNBOOK + MOBILE-DEV-TEST-PLAN |
| `sql/` | 0 | 6 | V10 / V11 / V12 + 三个 rollback |
| `doc/` | 0 | 2 | COMMIT-PLAN + 本文档 |
| `.github/` | 1 | 1 | ci.yml + pull_request_template.md |
| 其他根级 | 3 | 0 | App.vue / package.json / QUICK-START.md |

---

## 价值与影响

### 用户可见的功能

- **拍照打卡 / 扫码签到保留照片**：考勤打卡页可附带照片，月历视图日期格右上角显示相机角标，点击放大查看。
- **私聊 + 群聊语音消息**：长按发送 60s 内语音，气泡按时长动态宽度，tap 播放/暂停。
- **私聊 + 群聊消息撤回**：2 分钟时限；群主 / 管理员（role≥1）不受限；系统消息（msgType=4）禁止撤回；多端实时同步。
- **群成员管理 UI**：添加 / 移除 / 设管理员 / 转群主 / 解散（`pages/group/detail.vue` UI 闭环）。
- **私聊消息搜索 + 离线消息拉取**：`searchChatMessages` / `fetchOfflineMessages` 已暴露给前端。
- **会话列表预览统一**：`[图片]` / `[文件]` / `[语音]` / `[消息已撤回]` 全部场景覆盖。
- **考勤日历显示打卡照片缩略图**：含 photoUrl 的日期格右上显示相机角标。

### 内部改进（不可见但重要）

- **WebSocket 鉴权改 ticket**（Track K）：5 分钟一次性 32 字符随机串、Redis TTL 300s、消费即作废，sa-token 长期 token 不再写入 ws URL → 不再被 nginx access_log 记录。
- **schema 一致性 verify**（Track L）：扫描 89 个 `@TableName` 实体 vs 120 张 SQL 表，能拦下「实体加字段但 migration 漏写」事故。
- **CI 双 job + PR 模板**（Track M）：`frontend-verify` / `backend-compile` / `schema-consistency` 三 job 并行，5 分钟反馈，`pull_request_template.md` 强制审核清单。
- **E2E 骨架**（Track I）：基于 `miniprogram-automator` 的 9 条 mocha 用例（TC-01/02/03/04/05/06/09/12 + recall），可独立扩展。
- **修了一系列前期 Bug**：`readNotice` 路径、TabBar Badge crash、`<n-button>` / `<n-modal>` PC 库误用、拍照打卡硬编码 URL（旧版直接走 `uni.uploadFile({url:'/api/attendance/clock'})`）。

---

## Review 重点（按风险降序）

### 高风险（必须仔细看）

1. **schema 升级 V10 / V11 / V12** — 数据库不可逆操作；一旦在 production 跑了就**不能直接 `git revert`**。重点检查：
   - 三个 SQL 的列定义、字段长度（`photo_url VARCHAR(512)` / `duration INT`）；
   - 对应 entity（`AttendanceRecord` / `SignInRecord` / `SysChatMessage` / `ChatGroupMessage`）字段是否齐全；
   - `sql/rollback/V10` `V11` `V12` 三个回滚脚本是否齐全且语义正确。
2. **WebSocket ticket 改造**（Track K，commit #9）— 改了核心鉴权链路。重点看：
   - `WebSocketHandshakeInterceptor` 的 `?token=` 兼容分支（`@Deprecated`，标 `// TODO V1.2 删除`）逻辑是否正确；
   - `RedisWsTicketStore` 并发场景（同一 ticket 被并发消费时的 race condition，是否原子 `getDel`）；
   - 前端 `utils/websocket.js` 中 `connecting` 锁是否正确避免并发请求 ticket。
3. **撤回的二次撤回保护**（Track J，commit #8）— `SysChatService.recall` / `ChatGroupService.recallMessage` 重点看：
   - 是否阻止重复撤回（已 `recalled=true` 的消息再次调用接口的语义）；
   - `msgType=99` 占位的 `recalled=true` 在 entity 层落库正确；
   - 群聊撤回的群主 / 管理员豁免（role ≥ 1，且可撤他人消息）逻辑、`msgType=4` 系统消息不可撤回。

### 中风险

4. **photoUrl 孤儿清理**（Track H，commit #5）— `DELETE /api/sys/file/by-url` 是新接口，权限校验仅 `createBy`。需要看：
   - 如果存在文件 URL 重复（不同上传产生同 URL）会误删；
   - `@SaCheckLogin` 而非 `sys:file:delete` 权限是否符合「员工自删自传文件」语义。
5. **群成员管理**（Track Q，commit #11 旁支） — `pages/group/detail.vue` 触发后端写动作，重点看权限矩阵（群主 / 管理员 / 成员）的边界，例如「管理员是否能踢群主」「转群主后旧群主自动降级」。
6. **群聊 sendMessage 重载**（Track E，commit #7）— 新增 5 参方法（含 `duration`）；旧 4 参委托新 5 参传 `null`。需确认所有调用方都覆盖（控制器 / 内部服务调用 / 系统消息发送链路）。

### 低风险（可扫一眼）

7. 文档：[`COMMIT-PLAN.md`](./COMMIT-PLAN.md) / [`RELEASE-RUNBOOK.md`](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md) / [`MOBILE-DEV-TEST-PLAN.md`](../pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md) / 本文档。
8. CI workflow（`.github/workflows/ci.yml` + `.github/pull_request_template.md`）— 仅 GitHub Actions，影响范围限于 PR 流水线。
9. verify 脚本扩展（`scripts/verify-*.js`）— 拦不下东西最坏情况就是回到 review 阶段，不会破坏运行时。
10. E2E 骨架（`pengcheng-uniapp/test/e2e/`）— 9 条用例尚未真机跑通，骨架先入主线。

---

## 上线 checklist

按 [`RELEASE-RUNBOOK.md`](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md) 浓缩为 7 步（详细命令 / 验证 SQL / 监控指标见原文）：

1. **备份四张表**：`attendance_record` / `sign_in_record` / `sys_chat_message` / `sys_chat_group_message`（`mysqldump` 直接导出，作 SQL 回滚兜底）。
2. **按 V10 → V11 → V12 顺序执行 migration**（不可乱序；V11 同时 ALTER 两张消息表）；执行后用 `INFORMATION_SCHEMA` 对照列名确认成功。
3. **部署后端 jar**（含 WebSocket ticket / 撤回 / 语音 duration / photoUrl 字段 / 孤儿清理接口）；启动后看日志无 `Unknown column` 错误。
4. **关键接口冒烟**：
   ```bash
   # 5xx 兜底
   curl -i https://<host>/actuator/health
   # ws ticket 接口（@SaCheckLogin，需带 token）
   curl -i -H "Authorization: Bearer <token>" https://<host>/api/auth/ws-ticket
   # 撤回接口（私聊）
   curl -i -X POST -H "Authorization: Bearer <token>" https://<host>/api/sys/chat/recall/<msgId>
   ```
5. **前端配置**：填 `manifest.json` `appid` + `mp-weixin.appid`，`utils/config.js` `DEFAULT_API_BASE_URL` 切生产 HTTPS，微信公众平台「服务器域名」三类白名单（request / socket / uploadFile）已加。
6. **上传体验版**：`VERIFY_RELEASE=1 npm run verify` 必须 exit 0；HBuilderX → 发行 → 微信小程序 → 上传体验版；体验版二维码分发 ≥3 名内部员工 24h 试用。
7. **灰度策略**：体验版 24h 无 P0 → 提交审核 → 灰度 10%（24h 持续监控 5xx / WebSocket 连接数 / `[图片][语音][消息已撤回]` 异常率）。

详细见 [`RELEASE-RUNBOOK.md`](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md)。

---

## 回滚

如果 PR 合并后线上出现问题，按下列层次回滚（优先级从低风险到高风险）：

- **前端有问题**：微信小程序后台「版本回退」到上一发布版（零成本）。
- **后端有问题**：部署上一个 jar；schema 已升级但后端能向下兼容（`photoUrl` 字段 null-safe 写入、`duration` 仅 `msgType=5` 使用、撤回接口 `msgType=99` 占位）。
- **SQL 有问题**：按 `sql/rollback/V12` → `V11` → `V10` 顺序执行（**先回滚 jar 再 DROP 列**，否则后端会立即报 `Unknown column 'photo_url'` / `Unknown column 'duration'`）。

详细决策树见 [RELEASE-RUNBOOK § 四 回滚剧本](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md)。

---

## 测试矩阵

| 项 | 状态 | 备注 |
|---|---|---|
| `cd pengcheng-uniapp && npm run verify`（miniapp + api + schema 三脚本） | ✅ | 退出 0 |
| `VERIFY_RELEASE=1 npm run verify` | ⏳ | 上线前发布人在填完 appid + 切生产 API 后跑 |
| `mvn -DskipTests test-compile` 全模块 | ✅ | BUILD SUCCESS |
| `mvn test`（单测全量） | ⏳ | 待 Track T 报告（`mvn-test.log` 生成中） |
| 真机 E2E（TC-01 ~ TC-15） | ⏳ | 详见 [MOBILE-DEV-TEST-PLAN § 五](../pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md)，需要发布人在体验版上手动跑 |
| 边界与稳定性（TC-20 ~ TC-25） | ⏳ | 弱网 / 断线重连 / TabBar Badge / 401 重登 / 安全区适配 |

---

## 反向回归测试已通过（5 项）

工程加固脚本能否拦下回归，已用反向用例验证：

1. ✅ `readNotice` 路径错配（`/read/{id}` → `/{id}/read`）→ `verify:api` 能拦下
2. ✅ 引入 PC 库 `<n-button>` / `<n-modal>` → `verify:miniapp` 的 PC 库扫描能拦下
3. ✅ entity 加字段但 SQL 漏写 → `verify:schema` 的 `@TableName` vs `sql/V*.sql` 对比能拦下
4. ✅ recall 路径无效（前端写 `/api/chat/recall/{id}` 但后端是 `/api/sys/chat/recall/{id}`）→ `verify:api` 能拦下
5. ✅ `VERIFY_RELEASE=1` + `manifest.json appid` 空 / `utils/config.js` 仍指向 `localhost` → `verify:miniapp` 能拦下

---

## 已知遗留 / 留作 V1.2

引用 [MOBILE-DEV-TEST-PLAN § 8.2](../pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md)（按优先级排序）：

1. **删除 WebSocket token 兼容分支**：Track K 留下的 `WebSocketHandshakeInterceptor#legacyTokenAuth` 灰度兼容代码，确认全量客户端切到 ticket 后移除（建议 V1.1 上线 ≥4 周后执行）。
2. **群聊功能补全**：消息搜索（群聊维度）、离线消息拉取（私聊已暴露 `fetchOfflineMessages`，群聊待补）。
3. **真实支付接入**：`createPaymentOrder` 已暴露但未接 UI，需在工作台或申请单详情页打通。
4. **工作台动态化**：按角色权限渲染快捷入口（详见 `MENU-AND-BACKEND.md`）。
5. **客户管理增强**：文件附件、跟进记录、客户标签。
6. **E2E 用例补全**：当前 9 条骨架，需扩展到 TC-13 / TC-14 / TC-15 + TC-20 ~ TC-25 边界用例。

---

## Reviewer 互动友好度

- **关联 issue**：（占位 — 由提交人填）
- **关联文档**：
  - [COMMIT-PLAN](./COMMIT-PLAN.md) — 11 个 commit 提案 + git 命令模板
  - [MOBILE-DEV-TEST-PLAN](../pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md) — 测试用例 / msgType 占位表 / V1.2 候选
  - [RELEASE-RUNBOOK](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md) — 发布顺序 / 回滚剧本 / SQL 回滚说明
- **单 commit cherry-pick 友好度**：参考 COMMIT-PLAN 末尾的依赖关系图与 cherry-pick / revert 友好度评分表。
  - 完全独立可单独 cherry-pick：#1 verify、#3 docs、#5 file by-url、#10 CI、#11 e2e + docs
  - 含 SQL，revert 时需配套回滚 schema：#4（V10/V12）、#7（V11）
  - 跨文件 hunk，需 `git add -p` 拆分：#2 / #6 / #7 / #8 / #9（详见 COMMIT-PLAN 第 596 行起的「已知遗留与归属争议」）

---

## 备注

- 本 PR 不直接合并 11 个 commit；建议参考 [`COMMIT-PLAN.md`](./COMMIT-PLAN.md) 在 backup 分支基础上按序 `git add` + `git commit`，每条 commit 后跑 `npm run verify` + `mvn test-compile`。
- `mvn-test.log` 由 Track T 单独生成，不在本 PR 范围内。
