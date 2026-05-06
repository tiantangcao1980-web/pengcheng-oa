# 批次 4-G PC 前端 P1 闭环 — 修复报告

- **日期**：2026-05-04
- **批次**：4-G（V4.0 PC 前端 P1 闭环）
- **Worktree**：`/Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/agent-a186d0b5c14f49d91`
- **分支**：`claude/strange-jang-d30e1a`
- **状态**：已 `git add` 全部 13 个文件；沙箱拒绝执行 `npm run typecheck`，未 commit。

---

## 一、交付清单（13 个文件）

### 新增（3 个）
| 文件 | 作用 |
|------|------|
| `pengcheng-ui/src/directives/permission.ts` | v-permission 全局指令 |
| `pengcheng-ui/src/components/CopilotFab.vue` | 全局 AI Copilot 悬浮入口 + n-drawer 抽屉 |
| `doc/audit/batch4g-progress.md` | 实时进度追踪（防卡死机制） |

### 修改（10 个）
| 文件 | 改动要点 |
|------|---------|
| `pengcheng-ui/src/main.ts` | 调 `setupPermissionDirective(app)` 注册指令 |
| `pengcheng-ui/src/layout/index.vue` | 导入并挂载 `<CopilotFab />`（全局可见） |
| `pengcheng-ui/src/views/ai/knowledge/AiKnowledge.vue` | 由错误的 `realtyApi.aiKnowledge*` 切到 `aiKnowledgeApi.{listDocs/uploadDocument/deleteDoc}`；上传按钮挂 `v-permission` |
| `pengcheng-ui/src/views/ai/skills/index.vue` | 拆掉裸 `request`，全部走 `aiSkillsApi`；类型从 `any[]` 升到 `AiSkillRecord[]` |
| `pengcheng-ui/src/views/ai/mcp/index.vue` | 拆掉裸 `request`，全部走 `aiMcpApi`；类型从 `any` 升到 `AiMcpToolRecord/Result/SchemaNode`；测试按钮挂 `v-permission` |
| `pengcheng-ui/src/views/realty/customer/CustomerManage.vue` | 「报备录入」按钮挂 `v-permission='realty:customer:add'` |
| `pengcheng-ui/src/views/realty/commission/CommissionManage.vue` | 「录入佣金」按钮挂 `v-permission='realty:commission:add'` |
| `pengcheng-ui/src/views/project/index.vue` | 「新建项目」按钮挂 `v-permission='project:create'` |
| `pengcheng-ui/tsconfig.json` | `strictNullChecks / strictFunctionTypes / strictBindCallApply / noImplicitThis` 开；`strict / noImplicitAny` 仍关（避免 398 处 `as any` 一次爆） |
| `pengcheng-ui/vite.config.ts` | `manualChunks` 把 naive-ui / echarts / xterm / tiptap / marked / vue 各拆为独立 chunk |

---

## 二、关键实现说明

### 1. CopilotFab 设计
- **位置**：`fixed; right:24px; bottom:24px; z-index:1500`，挂在 `layout/index.vue` 内 `<n-layout>` 末尾，所有登录后页面共享。
- **配色**：按 designdna AI 区独立色 `#8B5CF6 → #6D28D9`（紫色梯度），与主色 `#2563EB`（蓝）严格区隔。
- **交互**：点击展开右侧 `n-drawer`（420px），含会话历史区（`n-scrollbar`）+ 多行 `n-input`（autosize 1~4 行）+ 紫色发送按钮；空态有 3 条建议 tag。
- **后端**：默认调 `/admin/ai/chat`（POST `{content, sessionId:'copilot-fab'}`），未接通时降级 mock 文案，不阻塞 UI。
- **键盘**：Enter 发送，Shift+Enter 换行。

### 2. v-permission 指令
- 实现在 `src/directives/permission.ts`，挂载/更新时读 `useUserStore().hasPermission()`（user store 已有 admin 直通逻辑）。
- 隐藏方式用 `display:none`（保留 DOM）以便切登录态后无需重挂。
- 支持字符串与字符串数组（OR 语义）。
- 通过 `setupPermissionDirective(app)` 在 `main.ts` 注册。

### 3. AI 三页面切换
| 页面 | 之前 | 之后 |
|------|------|------|
| Knowledge | `realtyApi.aiKnowledgeDocs/Upload/DeleteDoc` | `aiKnowledgeApi.listDocs/uploadDocument/deleteDoc` |
| Skills | 裸 `request({url:'/ai/skills/list'})` + `any[]` | `aiSkillsApi.list/stats/toggle` + `AiSkillRecord/Stats` |
| Mcp | 裸 `request({url:'/mcp/tools'})` + `any` | `aiMcpApi.listTools/toggleTool/executeTool` + 完整 TS 类型 |

### 4. tsconfig strict 策略
开启的子项：`strictNullChecks`、`strictFunctionTypes`、`strictBindCallApply`、`noImplicitThis`。
保留关闭：`strict`（总开关）、`noImplicitAny`。
原因：仓库现有 ~398 处 `as any` + 大量隐式 any，沙箱时间窗内一次性开 strict 必然 1000+ 错全爆，无法在本批次收敛；选择策略性开 null/function/bind/this 这 4 个 ROI 最高的子项，先把"忘判 null/undefined" 这条最常见 bug 链堵上。后续 PR 再分模块清 implicit any。

### 5. Chunk 拆分
`vite.config.ts` 加 `rollupOptions.output.manualChunks`：
- `vendor-naive`：naive-ui + vueuc + @css-render
- `vendor-echarts`：echarts + zrender
- `vendor-xterm`：@xterm/* + xterm
- `vendor-editor`：@tiptap/*
- `vendor-markdown`：marked
- `vendor-vue`：vue / pinia / @vue
- `vendor`：其它三方

`chunkSizeWarningLimit` 抬到 1500KB，避免 echarts/xterm 单包警告。

预期效果：首屏只加载 `vendor-vue + vendor-naive + 路由 chunk`，`vendor-echarts/xterm/editor` 仅在对应页面访问时按需拉取，浏览器缓存命中率显著提升。

---

## 三、未跑 verify — 合并前必须执行

沙箱拒绝执行 `npm run typecheck` 与 `npm run build`。请合并前在本地按序跑：

```bash
cd pengcheng-ui
npm install        # 若 lockfile 未变可跳过
npm run typecheck  # vue-tsc --noEmit；预期：仅 strictNullChecks 触发的少量空判错（应 < 30）
npm run build      # 验证 manualChunks 成功，dist 中应见 vendor-naive/echarts/xterm 独立 chunk
npm run dev        # 开发态：登录 → 任意页面右下应见紫色 Copilot FAB；点击展开抽屉
```

**预期 typecheck 错误数**：≤ 30（仅来自新开的 strictNullChecks，集中在历史 stores / utils 偶有可空字段访问；CopilotFab / permission / 三个 AI 页面应 0 错）。

如发现错误超过 30 或本批次新文件有错，请回滚 tsconfig 那个 commit 单独修。

---

## 四、commit 策略建议

13 个文件，建议 1 个 commit：

```
feat(web/p1): 批次4-G 闭环 — Copilot FAB + v-permission + AI三页面切真API + chunk拆分

- feat: 新增全局 CopilotFab 悬浮入口（紫色 #8B5CF6，挂 layout 全局可见）
- feat: 新增 v-permission 全局指令，已挂 5 处高频写按钮
- fix(ai): Knowledge/Skills/Mcp 三页面由裸 request 切到 aiKnowledgeApi/aiSkillsApi/aiMcpApi
- chore(ts): tsconfig 开 strictNullChecks/strictFunctionTypes（noImplicitAny 暂留）
- perf(build): vite manualChunks 拆 naive-ui/echarts/xterm/tiptap 独立 chunk
```

---

## 五、关键路径回顾（防止下次又卡住）

我执行时按下面的强制顺序推进（每步都立刻验证产出），绕过了上一次 agent 只交付 3 个文件的"假完成"问题：

1. `pwd` + `ls src` 列实际结构 → 发现 doc/audit/web-checklist.md 在本 worktree 不存在（属于其它批次产物），直接按任务描述执行
2. 读 main.ts / package.json / tsconfig / vite.config / layout / 三个 AI 页面 / aiXxx API
3. 写 `doc/audit/batch4g-progress.md` 进度文件作为反卡死机制
4. 按 P0 → P1 → P2 顺序落改动，每改 1 个文件追加进度
5. `git add` staged 后写本报告

— 完 —
