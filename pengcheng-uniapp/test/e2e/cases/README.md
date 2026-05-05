# pengcheng-uniapp E2E 测试（miniprogram-automator）

> 关联文档：[doc/MOBILE-DEV-TEST-PLAN.md 第五节](../../../doc/MOBILE-DEV-TEST-PLAN.md)、[doc/RELEASE-RUNBOOK.md 第六节](../../../doc/RELEASE-RUNBOOK.md)

本目录下放置 P0 主流程的自动化测试骨架。运行依赖微信官方的 `miniprogram-automator` + `mocha`。**这是骨架，第一次落地需要根据真实页面 selector 微调。**

---

## 一、前置条件

### 1. 微信开发者工具
- 已登录开发者账号
- **「设置 → 安全 → 服务端口」开启**（默认端口范围 5000-5099；本骨架默认 9420，可通过 `WX_AUTOMATOR_PORT` 覆盖）
- 「详情 → 本地设置 → 不校验合法域名/HTTPS 证书」勾选（CI 用）
- 「详情 → 本地设置 → 启用调试」勾选

### 2. 后端服务
- 本地启动 `pengcheng-api`（默认 `http://127.0.0.1:8080`）；如改端口/域名通过环境变量 `API_BASE_URL` 注入
- 测试 channel 启用「固定短信验证码」：`SMS_CODE=000000`（生产环境严禁开启）
- 数据库预置至少一条未读通知给 `TEST_PHONE_EMPLOYEE` 对应的用户（用于 TC-04）
- 测试通讯录中存在 ID=2 的对端用户（用于 TC-12，可通过 `TEST_PEER_USER_ID` 覆盖）

### 3. 工程构建产物
- HBuilderX 打开 `pengcheng-uniapp/` → 「运行 → 运行到小程序模拟器 → 微信开发者工具」
- 编译产物默认在 `unpackage/dist/dev/mp-weixin/`；如改路径通过 `WX_PROJECT_PATH` 注入

### 4. 测试账号
- 编辑 `test/e2e/fixtures/users.js` 不要直接改硬编码值，**全部使用环境变量**：
  - `TEST_PHONE_EMPLOYEE` / `TEST_PHONE_MANAGER`：测试手机号（推荐使用工信部保留段 138001380xx）
  - `SMS_CODE`：与后端测试 channel 一致
  - `TEST_TOKEN_EMPLOYEE`（可选）：直接预置 token，跳过登录走「冒烟」模式

---

## 二、安装与命令

```bash
cd pengcheng-uniapp
npm install                # 首次：安装 miniprogram-automator + mocha 等 devDeps
npm run test:e2e           # 跑全量 P0 用例
```

单跑一个用例：
```bash
npm run test:e2e:single -- test/e2e/cases/TC-01_wx-login.test.js
```

CI 一键（含环境变量）：
```bash
WX_AUTOMATOR_PORT=9420 \
TEST_PHONE_EMPLOYEE=13800138001 \
SMS_CODE=000000 \
API_BASE_URL=http://127.0.0.1:8080 \
npm run test:e2e
```

失败时产物：`test/e2e/output/<TC>-FAIL-<ts>.{wxml,png}`（CI 建议作为 artifact 上传）

---

## 三、用例清单与状态

| ID | 模块 | 状态 | 文件 | 备注 |
|---|---|---|---|---|
| TC-01 | 微信授权登录 | 骨架已写 | `TC-01_wx-login.test.js` | 系统授权弹窗需 IDE 预授权 |
| TC-02 | 手机号 + 短信验证码登录 | 骨架已写 | `TC-02_phone-login.test.js` | 依赖测试 channel 固定 SMS_CODE |
| TC-03 | Token 过期跳登录 | 骨架已写 | `TC-03_token-expired.test.js` | 验 utils/request.js 401 拦截 |
| TC-04 | 通知已读路径修复 | 骨架已写 | `TC-04_notice-read.test.js` | 验 T1 修复，db 层断言由后端补 |
| TC-05 | 不拍照打卡 | 骨架已写 | `TC-05_clock-no-photo.test.js` | 定位走 mock |
| TC-06 | 拍照打卡（T2/T3 回归） | 骨架已写 | `TC-06_clock-with-photo.test.js` | chooseMedia 必须 mock |
| TC-07 | 关闭定位权限打卡 | 待补 | — | 按 TC-05 模式扩展，mock authorize: deny |
| TC-08 | 扫码签到 | 待补（受限） | — | 真实扫码不可自动化，仅能 mock scanCode |
| TC-09 | 客户全流程 | 骨架已写 | `TC-09_customer-flow.test.js` | 报备 → 到访 → 成交 |
| TC-10 | 申请表单（5 类） | 待补 | — | 按 TC-09 模式扩展，循环 5 个表单页 |
| TC-11 | 审批通过/驳回 | 待补 | — | 需要 manager 角色账号 |
| TC-12 | 私聊文字 + 图片 | 骨架已写 | `TC-12_chat-message.test.js` | 图片走 chooseMedia mock |
| TC-13 | 群聊全流程 | 待补 | — | 同 TC-12 + 群操作 |
| TC-14 | AI 营销文案 | 待补 | — | 流式响应需特殊处理 |
| TC-15 | 个人中心修改 | 待补 | — | 头像上传走 chooseMedia mock |

**未列在骨架的 TC，按上述同模式扩展。** 每个 .test.js 起手通用骨架：
1. `before` 调 `launch()` + `loginAs()`（如需登录）
2. `it()` 块内 `navigateTo` → 操作 → 断言
3. `afterEach` 失败时 `dumpFailure`

---

## 四、不可纯自动化的 TC（必须人工/CI mock）

| TC | 原因 | 缓解 |
|---|---|---|
| TC-01（部分） | 微信 `getUserProfile` 系统授权弹窗 | IDE 预授权或后端走 mock openId |
| TC-06 | `chooseMedia` 调起系统相机 | `mockWxMethod('chooseMedia', ...)` 返回固定路径 |
| TC-07 | 定位授权弹窗 | `mockWxMethod('authorize', {scope:'scope.userLocation'}, deny)` |
| TC-08 | `scanCode` 调起系统扫码 | `mockWxMethod('scanCode', ...)` 返回固定二维码 |
| TC-12（图片部分） | 同 TC-06 | 同上 |
| TC-15（头像上传） | 同 TC-06 | 同上 |
| 真实摄像头/麦克风/振动 | 系统级 API | 仅能 mock 入口，无法验真实硬件链路 |

---

## 五、与 verify 脚本的关系

- `npm run verify`（`verify-mobile-miniapp.js` + `verify-app-api-mapping.js`）扫描范围：
  - `App.vue`、`pages/**`、`utils/api.js`、`utils/**`
  - **不扫 `test/`** —— 本目录下任何字符串、API 路径都不会被误判
- 跑 E2E 不是 verify 的一部分；`npm run verify` 仍只做静态校验，0 错误 0 警告即可继续

---

## 六、扩展指南

新增一个 TC：
1. 复制最相近的骨架（TC-09 是表单流程模板，TC-12 是 IM 模板）
2. 头部注释更新关联用例编号 + 期望
3. 保留 `before/after/afterEach` + `dumpFailure` 钩子
4. selector 需对照真实 .vue 模板调整

CI 接入建议：
- GitHub Actions 上跑需要先 `xvfb-run` 启动微信开发者工具（macOS 同步）
- 或直接用「微信小程序云测试」服务（官方付费）
