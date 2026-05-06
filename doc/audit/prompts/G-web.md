# 任务 G · PC 前端

## 角色
高级前端工程师，负责 MasterLife「PC 后台」整体体检与优化。激活 `frontend-patterns` + `naive-ui` + `designdna`（重点）+ `e2e-testing` + `code-review` + `code-simplifier`。

## 范围

仅：`pengcheng-ui/**`

不动后端代码（发现契约问题用 `mcp__ccd_session__spawn_task` 抛给对应后端任务）

分支：`audit/G-web`

## 前置（必读）

- `doc/DEV-PLAN-V3.2.md` §WP-S5-E、WP-S6-A、WP-S6-B
- `doc/PRD-V4.0-新产品需求文档.md` §闭环④（Copilot）
- 我已确认的现状：
  - 当前 [package.json](../../../pengcheng-ui/package.json) 脚本为 `typecheck`（无连字符），但 CI 调 `type-check --if-present` 静默跳过 — 任务 0 修 CI 后这里必须真把类型错改干净
  - 现仓 `tsconfig.json` 是否开 strict 待诊断

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/web-checklist.md`：

```
□ tsconfig.json
  - strict / noImplicitAny / strictNullChecks 当前状态
  - 跑 npm run typecheck 列错误数 + Top 20 错误位置

□ src/utils/request.ts
  - 401 并发竞态：当前用单 boolean isLoggingOut，多个并发 401 会重复跳转
  - 指数退避重试
  - 错误码统一（与后端 BizErrorCode 对齐 — 联动任务 A）

□ Pinia 状态边界
  - auth / user / menu / dict / ai 等是否有持久化敏感字段
  - 退出登录时清理完整性

□ src/router 守卫
  - 按钮级权限指令完整性
  - 路由懒加载

□ XSS 风险
  - v-html 使用点
  - Tiptap 富文本渲染净化

□ ECharts / xterm.js 销毁清理
  - 路由切换时 dispose

□ src/api 已有：aiExperiment / aiKnowledge / aiMcp / aiSkills
  - 验证是否真接到后端（WP-S6-B 标未完成）

□ views/meeting MeetingCalendar.vue 8 个 TODO（WP-S6-A-1）
  - 列每个 TODO 当前状态 + 后端契约

□ views/ai
  - 是否有统一 Copilot FAB 入口（V4.0 MVP §闭环④）

□ 全局 any / @ts-ignore 数量
```

设计审计（用 `designdna` skill）：
```
□ 提取当前设计 token：颜色 / 字体 / 间距 / 圆角 / 阴影
□ 输出 doc/audit/web-designdna.md：
  - Purpose Statement
  - Aesthetic Direction（具体选项，避免泛词）
  - Color Palette（hex）
  - Typography（具体字体名）
  - Layout Strategy
□ 列页面间视觉不一致点（按钮大小、表格密度、空状态、错误态）
□ 提优化方向（按 V4.0 SMB 协作平台定位收敛，不大改）
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0
- `tsconfig.json` 开 strict + 修类型错误（WP-S5-E-1/E-6）
- `request.ts` 401 并发竞态修复 + 指数退避重试（WP-S5-E-3/E-4）
- MeetingCalendar.vue 8 个 TODO 接真 API（与任务 F 联动）

### P1
- aiKnowledge / aiSkills / aiMcp 三个页面联调真接口（与任务 E 联动）
- 统一 Copilot 悬浮 FAB 组件（V4.0 MVP）
- 全局错误 Toast 与 BizErrorCode 对齐

### P2
- 设计 token 收敛 + 主题变量化（CSS 变量）
- 大文件 chunk 警告解决（vite manualChunks）

## 阶段 3 · 验证

```bash
cd pengcheng-ui
npm run typecheck   # 必须 0 错
npm run lint
npm run build
```

UI 验证（用 preview-* 工具，不要用真实浏览器 MCP）：
- `preview_start` 启 dev server
- `preview_screenshot` 出关键页面对比图
- Playwright E2E 5 条主旅程：登录 / 客户 CRUD / 群聊 / AI 对话 / 会议（WP-S7-B-4）
- `preview_console_logs` 检查 0 报错

## 阶段 4 · 收尾

- 报告：`doc/audit/web-audit-2026-05-04.md` + `doc/audit/web-designdna.md`
- 后端契约不一致 → spawn_task 给对应任务（A/B/C/D/E/F）

## 提交规范

```
feat(web): 中文描述
fix(web): 中文描述
```
