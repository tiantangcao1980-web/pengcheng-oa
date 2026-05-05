# 移动端（pengcheng-uniapp）开发与测试计划

> 基于 2026-04-26 代码级深度检查结论制定。  
> 目标：修复已确认 Bug、补齐配置阻塞、扩展验证脚本、完成端到端测试，交付可灰度的微信小程序版本。

---

## 一、范围与里程碑

| 里程碑 | 内容 | 退出标准 |
|---|---|---|
| **M1 修 Bug**（1.5 d） | 修 P0 Bug + 删除 PC 组件依赖 | 真机三条主流程跑通，无报错 |
| **M2 工具加固**（0.5 d） | 扩展 verify 脚本覆盖率 | `npm run verify` 能拦住 #1/#3 类回归 |
| **M3 配置发布**（0.5 d） | 填 appid、切生产 API、HTTPS 白名单 | 体验版上传成功 |
| **M4 系统测试**（1 d） | 真机走 P0/P1 测试用例 | 见第六节验收清单 |
| **M5 灰度上线**（0.5 d） | 提交审核 → 灰度 10% | 24h 无 P0 反馈 |

总计约 4 人日。

---

## 二、P0 修复任务（必须在 M1 内完成）

### T1 修通知已读接口路径
- **文件**：[utils/api.js:143](../utils/api.js)
- **改动**：`post(\`/api/sys/notice/read/${id}\`)` → `post(\`/api/sys/notice/${id}/read\`)`
- **影响**：[pages/index/index.vue:193](../pages/index/index.vue)、[pages/workbench/index.vue:145](../pages/workbench/index.vue)
- **验证**：登录 → 工作台/消息页点系统通知 → 后端 `sys_notice_user.read_status=1`

### T2 重写考勤打卡拍照分支
- **文件**：[pages/attendance/clock.vue:211-225](../pages/attendance/clock.vue)
- **方案**：拆为两步上传，统一走 `utils/request.js`
  1. `uploadFile('/api/sys/file/upload', photoFile.path)` 拿到 fileUrl
  2. `clockAttendance({...formData, photoUrl: fileUrl})`
- **删除**：`uni.uploadFile({ url: '/api/attendance/clock' ... })` 整段
- **后端确认**：`AppAttendanceController.clock` 是否接收 `photoUrl` 字段；不接收则补 DTO 字段（同步 [pengcheng-api/.../AppAttendanceController.java](../../pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/controller/AppAttendanceController.java)）

### T3 替换 Naive UI 组件
- **文件**：[pages/attendance/clock.vue:41,55-61](../pages/attendance/clock.vue)
- **替换**：
  - `<n-button>` → `<u-button>`（uview-plus）或 `<button>`（小程序原生）
  - `<n-modal>` → `uni.showModal({...})` 或 `<u-modal>`
- **回归**：用 `npm run verify`（扩展后）扫描确保无残留

### T4 修复 TabBar Badge 异常崩溃
- **文件**：[App.vue:36,41,42](../App.vue)
- **改动**：`uni.removeTabBarBadge({...}).catch(...)` → `try { uni.removeTabBarBadge({...}) } catch(e) {}` 或显式 `success/fail` 回调
- **理由**：uni-app 这两个 API 在多端不返回 Promise

### T5 修文档与登录实现的偏差
- **文件**：[QUICK-START.md:113-117](../QUICK-START.md)
- **改动**：删除 `admin/admin123` 测试登录段，改为「使用真实手机号 + 短信验证码」或「微信授权登录」流程

---

## 三、P1 增强任务（M1-M2 内）

### T6 扩展 verify-app-api-mapping.js
- **文件**：[scripts/verify-app-api-mapping.js:22](../scripts/verify-app-api-mapping.js)
- **改动**：
  - 把扫描正则从 `/\/api\/app\/[A-Za-z0-9_/$?{}.-]*/g` 扩为 `/\/api\/[A-Za-z0-9_/$?{}.-]*/g`
  - 后端控制器目录从单一 `pengcheng-app-api` 扩到全部三个模块（admin-api / app-api / web-api），并把每个 controller 的 `@RequestMapping` 类路径合并 `@*Mapping` 方法路径
  - 区分 GET/POST/PUT/DELETE 方法对齐（避免 `/foo/{id}` GET 和 DELETE 重叠误判）
- **退出标准**：脚本能识别出 T1 类路径错配并 exit 1

### T7 扩展 verify-mobile-miniapp.js
- **文件**：[scripts/verify-mobile-miniapp.js](../scripts/verify-mobile-miniapp.js)
- **新增检查**：
  - PC 库组件误用：扫描 `<n-`、`<el-`、`<a-`、`<van-`（uniapp 用 vant-weapp 的命名空间不同）等开头的标签
  - manifest.json appid 是否为空（在打包/测试前才需要）
  - utils/config.js 默认值是否仍是 `localhost`（CI 时应警告）

### T8 完成语音消息（✅ V1.1 已完成，详见 8.1）
- **文件**：[pages/chat/index.vue](../pages/chat/index.vue)、[pages/group-chat/index.vue](../pages/group-chat/index.vue)、[utils/recorder.js](../utils/recorder.js)
- **方案**：`uni.startRecord` + `uni.stopRecord` → 上传到 `/api/sys/file/upload` → 发 `msgType=5` 消息（duration 独立字段）
- **后端**：`SysChatController.send` 与 `ChatGroupController.message` 均已支持 `msgType=5` + `duration`；V11 SQL 已加列
- **状态**：私聊 + 群聊均已上线，[V11__add_duration_to_chat_message.sql](../../sql/V11__add_duration_to_chat_message.sql) 已交付

---

## 四、P2 配置与发布（M3）

### T9 填 manifest.json appid
- 文件：[manifest.json:3,53](../manifest.json)
- 来源：微信公众平台 → 开发管理 → 开发设置（小程序 AppID）

### T10 切换生产 API/WSS
- 文件：[utils/config.js:7](../utils/config.js)
- 改 `DEFAULT_API_BASE_URL` 为 `https://<生产域名>`，确保 `getApiBaseUrl()` 在未设置 storage 时回落生产值
- 微信公众平台 → 服务器域名：把 `https://<域名>` 加入 `request合法域名`、`socket合法域名`、`uploadFile合法域名`

### T11 安装依赖与本地构建
- `cd pengcheng-uniapp && npm install`
- HBuilderX 打开本目录 → 运行到微信开发者工具 → 检查无编译警告

### T12 准备体验版
- HBuilderX → 发行 → 微信小程序-发行 → 上传体验版
- 在微信公众平台填写「体验版二维码」分发给 QA

---

## 五、测试计划（M4）

### 5.1 测试矩阵

| 维度 | 取值 |
|---|---|
| 端 | 微信小程序（必测）、H5（冒烟） |
| 机型 | iOS 17+/微信、Android 13+/微信、Android 10/微信（旧机） |
| 网络 | WiFi、4G、弱网（Charles 限速 100kbps）、断网恢复 |
| 账号角色 | 管理员、普通员工（区分 `pendingApprovalCount` 是否>0） |

### 5.2 P0 主流程测试用例

| ID | 模块 | 用例 | 期望 |
|---|---|---|---|
| TC-01 | 登录 | 微信授权登录 → 选头像/昵称 → 进入工作台 | tab 4 项可见，工作台 stats 有数据 |
| TC-02 | 登录 | 手机号 + 短信验证码登录 | 倒计时 60s 正常，登录成功 |
| TC-03 | 登录 | Token 过期访问任意页 | 自动跳回 `/pages/login/index` |
| TC-04 | 通知 | 工作台/消息页点系统通知 | **后端 read_status=1**（验 T1 修复） |
| TC-05 | 考勤 | 不拍照打卡 → 上班 → 下班 | 状态卡片显示两条时间 |
| TC-06 | 考勤 | **拍照打卡 → 上班**（验 T2/T3） | 选拍照→拍摄→上传成功→打卡成功 toast |
| TC-07 | 考勤 | 关闭定位权限 | 显示「请开启定位权限」，按钮 disabled |
| TC-08 | 考勤 | 扫码签到 | 扫到「PROJECT_xxx」二维码后签到成功 |
| TC-09 | 客户 | 报备 → 列表 → 详情 → 录入到访 → 录入成交 | 状态从「已报备」→「已到访」→「已成交」 |
| TC-10 | 申请 | 请假/调休/报销/垫佣/预付佣 5 个表单 | 提交后跳列表，状态「待审批」 |
| TC-11 | 审批 | 待审批列表 → 详情 → 通过/驳回 | 列表分类计数正确，操作后该项消失 |
| TC-12 | 聊天 | 私聊 → 文字、图片消息 | WebSocket 实时收到对方消息，badge 更新 |
| TC-13 | 群聊 | 创建群 → 发消息 → 群设置 → 退群 | 全流程无报错 |
| TC-14 | AI | 营销文案生成 + 对话 | 后端正常返回，复制可用 |
| TC-15 | 我的 | 修改头像/昵称、改密码、黑名单 | 持久化生效 |

### 5.3 P1 边界与稳定性

| ID | 用例 | 期望 |
|---|---|---|
| TC-20 | 弱网下打卡提交（关网） | 进入 `pending_submissions` 缓存，恢复网络后提示重新提交 |
| TC-21 | WebSocket 断线（飞行模式） | 客户端按 1.5x 退避重连，恢复后心跳正常 |
| TC-22 | TabBar Badge 在 H5 端 | **不抛 `Cannot read properties of undefined`**（验 T4） |
| TC-23 | API 加密响应 | 后端 `/api/crypto/config` 返回 enabled=true 时，列表数据自动解密 |
| TC-24 | 401 自动重登 | 强制使 token 失效，触发 `/api/sys/notice/my`，应跳登录页 |
| TC-25 | 安全区适配 | iPhone 14 Pro / Android 全面屏，固定底部不遮挡 |

### 5.4 自动化校验

每次提交前 / CI 流水线运行：

```bash
cd pengcheng-uniapp
npm run verify   # = verify:miniapp + verify:api（M2 后已扩展）
```

退出码非 0 则阻断合并。

---

## 六、发布前验收清单

代码：
- [ ] T1-T5 全部通过 code review，无 PC 库残留组件
- [ ] `npm run verify`（扩展后）退出 0
- [ ] [doc/APP-API-MAPPING.md](APP-API-MAPPING.md)（如存在）与实际 controller 一致

配置：
- [ ] [manifest.json](../manifest.json) `appid` + `mp-weixin.appid` 已填
- [ ] [utils/config.js](../utils/config.js) 默认地址为生产 HTTPS
- [ ] 微信公众平台已配置三类合法域名（request/socket/uploadFile）
- [ ] HBuilderX 云端证书有效

测试：
- [ ] TC-01 ~ TC-15 在 iOS/Android 微信端各跑一遍
- [ ] TC-20 ~ TC-25 在弱网/异常场景测试通过
- [ ] 体验版分发给 ≥3 名内部员工试用 24h 无 P0 反馈

文档：
- [ ] [QUICK-START.md](../QUICK-START.md) 登录方式描述与实际一致（T5）
- [ ] README 注明 V1.1 已含语音消息与消息撤回（详见第八节 8.1 + 第九节 9.1/9.2）

---

## 七、风险与回滚

| 风险 | 概率 | 缓解 |
|---|---|---|
| 拍照上传与 `AppAttendanceController` DTO 字段不匹配 | 中 | T2 实施时同步检查 controller 入参，必要时一起改 |
| WebSocket 在 iOS 微信后台被强杀重连失败 | 中 | 已实现 1.5x 退避 + 最多 10 次，配合 `App.onShow` 重新触发 `wsClient.connect()` |
| 加密配置首次加载失败导致用户看到加密串 | 低 | `request.js` 已 fallback 返回原始数据，不会白屏 |
| 灰度后大量用户标记已读失败的历史脏数据 | 低 | T1 修复后跑一次 `UPDATE sys_notice_user SET read_status=1 WHERE...` 数据修补脚本（如必要） |

回滚策略：体验版/灰度版有问题 → 微信小程序后台「版本回退」到上一个发布版；后端无 schema 变更，回滚零成本。

---

## 八、版本演进

### 8.1 V1.1 已完成

V1.0 → V1.1 迭代期间已交付以下能力（按工程主线分组）：

- **拍照打卡 photoUrl 持久化（T2 端到端）**：[V10__add_photo_url_to_attendance_record.sql](../../sql/V10__add_photo_url_to_attendance_record.sql) + [pages/attendance/clock.vue](../pages/attendance/clock.vue)；后端 `AppClockDTO` / `AttendanceRecord` 增 `photoUrl` 字段，前端走两步上传（先 `/api/sys/file/upload` 拿 URL，再随打卡接口透传）。
- **photoUrl UI 闭环**：[pages/attendance/clock.vue](../pages/attendance/clock.vue) 状态卡片显示当日打卡缩略图；月历视图在含 `photoUrl` 的日期格上显示相机徽章，点击可放大查看。
- **扫码签到 photoUrl（Track G）**：[V12__add_photo_url_to_sign_in_record.sql](../../sql/V12__add_photo_url_to_sign_in_record.sql) + 扫码签到页与拍照打卡对称的两步上传链路，`sign_in_record.photo_url` 落库。
- **photoUrl 孤儿清理（Track H）**：[utils/api.js:150](../utils/api.js) 暴露 `DELETE /api/sys/file/by-url`，前端在 `onUnload` / 重拍前 / 上传后业务接口失败时调用，避免 COS 中产生孤儿文件。
- **语音消息（T8 + Track E）**：[V11__add_duration_to_chat_message.sql](../../sql/V11__add_duration_to_chat_message.sql) + [utils/recorder.js](../utils/recorder.js)；私聊 + 群聊统一 `msgType=5`，`duration` 字段独立透传（不再走历史的 `#dur=` URL 编码方案）。
- **消息撤回（Track J）**：私聊 [POST /api/sys/chat/recall/{msgId}](../utils/api.js)、群聊 [POST /api/chat/group/{groupId}/recall/{msgId}](../utils/api.js)；统一以 `msgType=99` 占位；2 分钟时限；群主与管理员（role≥1）豁免；`msgType=4` 系统消息禁止撤回；WebSocket 推送 `type=recall` / `type=groupRecall`。详见第九节 9.2。
- **打卡兼容性（T3）**：[pages/attendance/clock.vue](../pages/attendance/clock.vue) 已删除 PC 库的 `<n-button>` / `<n-modal>` 误用，全部替换为 uni-app 原生组件 + `uni.showModal`。
- **会话预览 formatPreview**：[pages/index/index.vue](../pages/index/index.vue) 的会话列表 lastMessage 渲染为 `[图片]` / `[文件]` / `[语音]` / `[消息已撤回]`，覆盖所有非文本 `msgType`。
- **verify 脚本扩展**：[scripts/verify-mobile-miniapp.js](../scripts/verify-mobile-miniapp.js) 与 [scripts/verify-app-api-mapping.js](../scripts/verify-app-api-mapping.js) 已扫描全部 `/api/*`、三个 controller 模块（admin-api / app-api / web-api）以及 PC 库组件命名空间（`<n-` / `<el-` / `<a-` / `<van-`）；新增 `VERIFY_RELEASE=1` 发布前 readiness 模式（appid 与生产 API 校验）。
- **E2E 骨架（Track I）**：[test/e2e/cases](../test/e2e/cases) 已落地 9 条骨架（TC-01/02/03/04/05/06/09/12 + recall），其中不依赖真实摄像头/录音的 mock 部分可独立运行。
- **WebSocket 鉴权改 ticket（Track K）**：[utils/websocket.js](../utils/websocket.js) 已切到一次性 ticket 模式 — 每次连接（含重连）先调 `GET /api/auth/ws-ticket` 拿 32 字符随机串（Redis TTL 300s，消费即作废），再以 `?ticket=` 建立 WebSocket。后端 `WebSocketHandshakeInterceptor` 同时保留 `?token=` 兼容分支（已 `@Deprecated`，标 `// TODO: V1.2 删除`）作灰度过渡。
- **schema 一致性 verify（Track L）**：[scripts/verify-schema-consistency.js](../scripts/verify-schema-consistency.js) 扫描 89 个 `@TableName` 实体（120 张 SQL 表）比对字段，能拦下「实体加字段但 migration 漏写」类回归；已纳入 `npm run verify` 流水线。
- **CI 集成（Track M）**：[.github/workflows/ci.yml](../../.github/workflows/ci.yml) 三 job 并行（frontend-verify / backend-compile / schema-consistency），push 到 main/develop 与 PR 入 main 时自动跑；[.github/pull_request_template.md](../../.github/pull_request_template.md) 提供 PR 自检清单。

### 8.2 V1.2 候选

按优先级排序，进入下个迭代评估：

1. **删除 WebSocket token 兼容分支**：Track K 留下的 `WebSocketHandshakeInterceptor#legacyTokenAuth` 灰度兼容代码，确认全量客户端切到 ticket 后移除（建议 V1.1 上线 ≥4 周后执行）。
2. **群聊功能补全**：消息搜索、离线消息拉取（`getOfflineMessages`）。
3. **群成员管理 UI**：添加/移除成员、设置管理员、转让群主、解散群（接口已就绪，仅缺 UI 闭环）。
4. **真实支付**：`createPaymentOrder` 已暴露但未接 UI，需在工作台或申请单详情页打通。
5. **工作台动态化**：按角色权限渲染快捷入口（详见 [MENU-AND-BACKEND.md](MENU-AND-BACKEND.md) 第三节）。
6. **客户管理增强**：文件附件、跟进记录、客户标签。

---

## 九、消息系统约定

> 本节为前后端共同的消息字段契约，新增功能或新增 `msgType` 前必须先核对本节并同步更新。

### 9.1 msgType 占位表

下表为当前 V1.1 已落地的全部 `msgType` 语义，前端模板渲染分支与后端 `SysChatMessage` / `ChatGroupMessage` 实体语义保持一致：

| msgType | 语义 | 适用场景 | content 字段含义 | 备注 |
|---|---|---|---|---|
| 1 | 文本 | 私聊 / 群聊 | 纯文本字符串 | 默认类型 |
| 2 | 图片 | 私聊 / 群聊 | 图片 URL（COS / 文件服务） | 通过 `/api/sys/file/upload` 上传 |
| 3 | 文件 | 私聊（暂未在群聊使用） | 文件 URL | 群聊文件下版迭代再补 |
| 4 | 系统消息 | **仅群聊**（入群 / 退群 / 改公告 / 改群名等） | 系统提示文字 | **禁止撤回**；前端居中渲染 |
| 5 | 语音 | 私聊 / 群聊 | 音频 URL | `duration` 字段独立透传（V11 SQL），不再走 `#dur=` 编码 |
| 99 | 撤回占位 | 私聊 / 群聊 | "你撤回了一条消息" / "对方撤回了一条消息" / "<昵称> 撤回了一条消息" | `recalled=true`；不可再次撤回 |

⚠️ **保留位规则**：

- 新增 `msgType` 时**绝不复用** 4 / 5 / 99（已被现有逻辑占用，复用会导致渲染分支误判 / 历史数据语义破坏）。
- 建议从 6 起用，避开 99 之后留作未来「合并消息 / 转发消息 / 引用回复」等系统占位类型。
- 新增 `msgType` 必须同步更新本表、前端两个会话页（[pages/chat/index.vue](../pages/chat/index.vue) / [pages/group-chat/index.vue](../pages/group-chat/index.vue)）的渲染分支以及 [pages/index/index.vue](../pages/index/index.vue) `formatPreview()`。

### 9.2 消息撤回规则

**接口路径**：

- 私聊：`POST /api/sys/chat/recall/{msgId}` — [utils/api.js:85](../utils/api.js)
- 群聊：`POST /api/chat/group/{groupId}/recall/{msgId}` — [utils/api.js:135](../utils/api.js)

**业务规则**：

- **时限**：消息发送后 2 分钟内可撤回。超时撤回接口返回业务错误。
- **权限豁免**：群聊中群主与管理员（`role ≥ 1`）不受 2 分钟限制，且**可撤回他人消息**（私聊不存在该豁免）。
- **禁止撤回**：群聊中 `msgType=4` 系统消息不允许撤回（接口直接拒绝）。
- **WebSocket 推送类型**：
  - 私聊：`type=recall`，payload 含 `msgId / senderId / receiverId`
  - 群聊：`type=groupRecall`，payload 含 `msgId / senderId / groupId`
  - 客户端在 [utils/websocket.js](../utils/websocket.js) 中分发 `recall` / `groupRecall` 事件，由会话页 handler 接管。

**前端占位渲染**：

撤回成功后，前端把消息原地替换为：

```js
{ ...msg, msgType: 99, content: '你撤回了一条消息' /* 或 '对方撤回了一条消息' / '<昵称> 撤回了一条消息' */, recalled: true }
```

会话列表（[pages/index/index.vue](../pages/index/index.vue) `formatPreview()`）相应渲染为 `[消息已撤回]`。

### 9.3 photoUrl 字段约定

**当前使用**：

- `attendance_record.photo_url`：拍照打卡，[V10__add_photo_url_to_attendance_record.sql](../../sql/V10__add_photo_url_to_attendance_record.sql)
- `sign_in_record.photo_url`：扫码签到，[V12__add_photo_url_to_sign_in_record.sql](../../sql/V12__add_photo_url_to_sign_in_record.sql)

**上传规范**：前端走**两步上传**

1. `POST /api/sys/file/upload` 上传图片，拿到 `photoUrl`
2. 业务接口（打卡 / 扫码签到）的 DTO 中携带 `photoUrl` 字段透传

**孤儿清理**：

- 接口：`DELETE /api/sys/file/by-url?url=<encoded>` — [utils/api.js:150](../utils/api.js)
- 触发时机：
  - 业务接口提交失败但图片已上传
  - 用户在打卡页 `onUnload` 时未提交（已上传但未落库）
  - 用户重拍照片（旧的需先清理）
- 已成功落库的 `photoUrl` 不再调用清理接口（避免误删生产数据）。
