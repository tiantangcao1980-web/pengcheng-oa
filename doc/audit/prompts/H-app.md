# 任务 H · 移动端小程序

## 角色
UniApp + 小程序工程师，负责 MasterLife「移动端」体检与优化。激活 `uniapp` + `miniprogram-development` + `designdna` + `frontend-patterns` + `code-simplifier`。

## 范围

仅：`pengcheng-uniapp/**`

不动后端

分支：`audit/H-app`

## 绝对不删

- `utils/websocket.js`（V3.2 已纠错，是唯一 WS 客户端，App.vue + 7 个页面在用）

## 前置（必读）

- `doc/DEV-PLAN-V3.2.md` §WP-S6-F
- `doc/PRD-V4.0-新产品需求文档.md` §闭环⑤（移动端）
- `doc/APP-API-MAPPING.md`

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/uniapp-checklist.md`：

```
□ pages 当前覆盖
  - login / index / workbench / chat / group-chat / contacts / group / customer / attendance / ai / approval / apply / profile

□ manifest.json 多端配置
  - app-plus / mp-weixin / mp-alipay / mp-baidu / mp-toutiao
  - 当前实际只跑 mp-weixin
  - 列出多端兼容差异

□ utils/api.js
  - 是否补齐财务模块 API（WP-S6-F-4）

□ 微信小程序登录流程
  - 是否符合 auth-wechat 规范
  - cloud function 获取 OPENID

□ crypto-js 用法
  - 是否在前端做了不该做的敏感加密（前端加密只是混淆，不能替代后端）

□ 本地存储敏感信息
  - grep uni.setStorage 列敏感字段
  - token 是否走 secureStorage

□ 性能
  - 长列表（虚拟滚动）
  - 分包加载
  - 图片懒加载

□ pages/ai 完成度
  - V4.0 PRD 标 70%，列具体缺口
```

设计审计（用 `designdna` skill）：
```
□ 提取小程序设计 token，写 doc/audit/uniapp-designdna.md
□ 与 PC 端 web-designdna.md 对照，列一致 / 不一致项
□ 移动端友好度（手指点击区 ≥44pt、滑动反馈、空状态、错误态）
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能（WP-S6-F）

### P0
- pages/commission/list + detail
- pages/receivable/list + detail + overdue

### P1
- pages/project/list + detail
- 成交确认移动端页面 + 推送提醒
- pages/ai 补齐与 PC 端 Copilot 一致的对话体验

### P2
- 原生 APP 打包流水线探索（V4.0 MVP §闭环⑤）— 仅出方案不实施，写到报告

## 阶段 3 · 验证

```bash
cd pengcheng-uniapp
npm run verify         # 现有 31/31 接口映射检查
npm run build:h5
# 微信开发者工具 mp-weixin build（CLI 触发，参考 CLAUDE.md）
```

新增测试至少：
- `utils/api.js` 关键工具函数单测
- `utils/auth.js` 单测
- 真机截图对比（如可），保存到 `doc/audit/uniapp-screenshots/`

## 约束（硬性）

- **不删 `utils/websocket.js`**
- 前端不做敏感加密（手机号、身份证、密码等加密由后端 + HTTPS 兜底）
- 本地存储 token 走 secureStorage（小程序受限的话至少加过期检查）

## 阶段 4 · 收尾

- 报告：`doc/audit/uniapp-audit-2026-05-04.md` + `doc/audit/uniapp-designdna.md`
- 后端契约不一致（如财务接口缺）→ spawn_task 给任务 C
- AI 对话差异 → spawn_task 给任务 E

## 提交规范

```
feat(app): 中文描述
fix(app): 中文描述
```
