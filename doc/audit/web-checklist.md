# 任务 G · PC 前端 — 阶段 1 诊断清单

> 诊断范围：`pengcheng-ui/**`（仅诊断，不动业务代码）
> 时间：2026-05-04
> 分支：`audit/G-web`
> 现状测量：`npm run typecheck` exit 0（仅 1 条 tsconfig 警告） / `npm run build` 7.71s + 2 个超大 chunk

---

## 1. tsconfig.json — 类型严格度（P0）

文件：`pengcheng-ui/tsconfig.json`

| 选项 | 当前值 | 期望值 |
|---|---|---|
| `strict` | **false** | true |
| `noImplicitAny` | (随 strict) **false** | true |
| `strictNullChecks` | (随 strict) **false** | true |
| `noUnusedLocals` | false | true（建议） |
| `noUnusedParameters` | false | true（建议） |
| `noFallthroughCasesInSwitch` | true | 保持 |
| `moduleResolution` | `bundler` | 保持 |
| `resolveJsonModule` | true | **冲突点**：和 `bundler` 解析策略产生 TS5070 警告 |

### typecheck 实测

- 当前 `npm run typecheck`：exit 0，错误数 = **0**
- 警告数 = **1**：`TS5070: Option '--resolveJsonModule' cannot be specified without 'node' module resolution strategy.`
- 之所以 0 错是因 `strict: false`。打开 `strict: true` 后预计大量错误（参考下文 any 计数 398 次）

### 修复路径（阶段 2）

1. 维持 `moduleResolution: bundler`，删 `resolveJsonModule: true`（vite 自带 JSON 导入能力，不依赖 ts 解析）
2. 分两步开严：先 `noImplicitAny` + `strictNullChecks`，再开 `strict: true`
3. 集中清理 `as any`、`(window as any).echarts` 这类逃生口

---

## 2. src/utils/request.ts — 401 / 重试 / 错误码（P0）

文件：`pengcheng-ui/src/utils/request.ts:115-200`

### 2.1 401 并发竞态（**已确认**）

第 135-172 行：

```ts
let isLoggingOut = false                       // 模块级单例 boolean
...
if (res.code === 401 && !isLoggingOut && !isLogoutRequest) {
  isLoggingOut = true
  window.$message?.error('当前用户登录已过期，请重新登录')
  const userStore = useUserStore()
  await userStore.logout()
  isLoggingOut = false                          // ← 立刻复位
  return Promise.reject(new Error('登录已过期'))
}
```

问题：
- 多个请求同时返回 401 时，因 `await userStore.logout()` 是异步，**第 1 个进入临界区后 isLoggingOut 在 await 期间为 true，第 2/3 个会被吞掉**（其实这是当前正确的"防抖"），但 toast 第 1 条显示后立即弹出错误（短暂）；问题是 `isLoggingOut = false` 紧跟 await 之后，**logout 可能尚未触发跳转完成**，下一拨 401 又能再次进入 → 重复 logout。
- `isLoggingOut` 仅守 401，逻辑没有 token 刷新（V3.2 需要补 refreshToken 或单飞 + 队列）。
- `userStore.logout()` 内部会调 `authApi.logout()`，若该请求也返回 401 → 在响应拦截器再次进入临界区（内部已有 `isLogoutRequest` 跳过，OK），但**没有处理 logout 网络失败（catch 内 // 忽略）**。

### 2.2 重试缺失

- 没有指数退避，没有 5xx 重试，没有 ECONNABORTED 超时重试
- 30s `timeout: 30000` 是兜底，但弱网下应可配置 + 重试

### 2.3 错误码统一

- 仅判 `res.code === 200` / `res.code === 401`，**完全没有与后端 `BizErrorCode` 字典对齐**（任务 A 关联）
- 错误 toast 直接 `res.message`，多语言/可读化无能力
- 没有 `err.response.status` 的 4xx/5xx 分桶处理

### 2.4 修复路径

1. 用 `let logoutPromise: Promise<void> | null = null` 替换 boolean，请求队列化等待
2. 在 logout 成功 + router 跳转完成的 finally 里复位
3. 补 `withRetry(config, { times: 2, backoff: 'exp' })` 包装层，针对幂等 GET / 5xx
4. 与 `BizErrorCode` 联动建 `src/constants/errorCode.ts`，统一 toast 文案

---

## 3. Pinia 状态边界（P1）

| Store | 持久化 | 持久化字段 | 风险 |
|---|---|---|---|
| `stores/user.ts` | ✅ | `['token']` | OK，仅持久化 token；但 user/roles/permissions/menus 重启依赖 router 守卫拉取 |
| `stores/theme.ts` | ❌（手动 localStorage） | - | OK |
| `stores/site.ts` | ? | - | 待查 |
| `stores/tabs.ts` | ? | - | 待查 |
| `stores/message.ts` | ? | - | 含 WebSocket 实例，应不持久化 |

### user.ts 退出登录清理

`stores/user.ts:39-62` — `logout()` 已清空 token / user / roles / permissions / menus，并 `resetRouter()`，**整体清理充分**。但：

- `messageStore.disconnect()` / WebSocket 关闭逻辑未在 logout 链路触发
- `tabsStore` 未清空 → 下个用户登录会看到上一个用户的页签历史
- `localStorage` 中 theme 等无敏感数据，OK

### 修复路径（阶段 2）

1. logout 时联动 `messageStore.disconnect()` + `tabsStore.reset()`
2. 加 `pinia-plugin-persistedstate` 的 `serializer.serialize` 黑名单注释，防止后续误持久化敏感字段

---

## 4. router 守卫 + 按钮级权限（P1）

文件：`pengcheng-ui/src/router/index.ts`

- ✅ 路由全 `() => import(...)` 懒加载，OK
- ✅ `beforeEach` 守卫覆盖 token 缺失 / 用户信息缺失场景
- ⚠️ 守卫对 401 已通过 `userStore.logout()` 兜底，但**未处理 `getInfo()` 失败的精细场景**（网络错 vs 鉴权错都走 logout）
- ❌ **完全没有按钮级权限指令**（grep `v-permission|v-hasPermi` 0 结果）
- ❌ 模板里没有调用 `userStore.hasPermission(...)` 或类似封装；`hasPermission` 已在 store 中定义但**没有任何调用方**

### 修复路径

1. 新增 `src/directives/permission.ts`：`v-permission="'realty:customer:edit'"`，无权限时 `el.parentNode.removeChild(el)` 或 `el.disabled = true`
2. 在 `main.ts` 全局注册
3. 各 CRUD 页面按钮逐步迁移（建议从 system/user system/role 起）

---

## 5. XSS 风险点（P0/P1）

### 5.1 v-html 使用清单（**8 处全部裸渲染，无任何 DOMPurify/sanitize-html**）

| 文件 | 行 | 内容来源 | 风险等级 |
|---|---|---|---|
| `components/RichTextEditor.vue` | 14 | `item.icon`（应是常量 SVG） | 低 |
| `components/GlobalSearch.vue` | 50, 51 | `highlightKeyword(...)` 用户搜索词 | **高** — 关键词是用户输入直接拼 `<mark>` |
| `views/realty/templates/index.vue` | 55 | `renderedResult`（marked 渲染后端 AI 文本） | **高** — AI 返回 HTML/MD 未净化 |
| `views/message/notice/index.vue` | 134 | `detailData.content` 后端通知正文 | **极高** — 系统通知含富文本，编辑端没拦截 |
| `views/message/chat/components/MessageBubble.vue` | 19 | `renderContent(message.content)` 用户消息 | **极高** — 群聊消息互发 |
| `views/ai/chat/index.vue` | 50 | `renderMarkdown(msg.content)` AI 回复 | **高** — marked 不开 sanitizer |
| `views/doc/index.vue` | 93 | `renderedContent` 文档正文 | **高** |

依赖侧：`package.json` 含 `marked@^17.0.3`、`@tiptap/starter-kit`、`@tiptap/vue-3`，但 src 内**完全没有 Tiptap 引用**（grep 0）；`marked` 默认不净化。

### 5.2 修复路径

1. 安装 `dompurify` + `@types/dompurify`，封装 `src/utils/sanitize.ts`
2. 所有 v-html 经 `sanitizeHtml(html)`
3. `marked` 配置 `marked.use({ sanitizer: ... })` 或在渲染层包一层
4. 评估是否需要保留 Tiptap 依赖（未使用，建议任务 G 阶段 2 直接 `npm uninstall`）

---

## 6. ECharts / xterm.js 销毁清理（P1）

| 文件 | echarts.init/Terminal | onUnmounted dispose | 状态 |
|---|---|---|---|
| `views/monitor/server/index.vue` | echarts | ✅ 151-154 | OK |
| `views/monitor/server-manager/index.vue` | xterm | ✅ 489, 510 | OK |
| `views/realty/alliance/AllianceManage.vue` | echarts | ✅ 450-452 | OK |
| `views/realty/stats/DashboardPage.vue` | echarts | ✅ 197-199 | OK |
| `views/smarttable/index.vue` | echarts (`(window as any).echarts`) | ❌ **未发现 dispose** | **泄漏** |
| `views/realty/analysis/index.vue` | echarts × 4 实例 | ❌ **未发现 dispose** | **泄漏** |
| `views/realty/quality/index.vue` | echarts × 2 实例 | ❌ **未发现 dispose** | **泄漏** |
| `views/project/detail.vue` | echarts (gantt) | ❌ **未发现 dispose** | **泄漏** |

### 修复路径

1. 4 个泄漏文件统一加 `onUnmounted(() => { chartA?.dispose(); chartB?.dispose(); ... })`
2. 同步加 `window.removeEventListener('resize', ...)`（如有 resize 监听）
3. `smarttable/index.vue:565` 的 `(window as any).echarts` 改成 `import('echarts')` 动态导入

---

## 7. AI 三页面与后端契约（P1，**WP-S6-B 现状不完整**）

`src/api/` 已有：
- `aiExperiment.ts` — 实验 / 评估
- `aiKnowledge.ts` — 上传/列出/删除/查询文档
- `aiMcp.ts` — listTools/execute/enable/disable
- `aiSkills.ts` — list/enable/disable/stats

实际页面调用情况：

| 页面 | 期望使用 | 实际使用 | 状态 |
|---|---|---|---|
| `views/ai/experiment/AiExperiment.vue` | `aiExperimentApi` | ✅ `aiExperimentApi`（grep 命中） | OK |
| `views/ai/knowledge/AiKnowledge.vue` | `aiKnowledgeApi` | ❌ **`realtyApi` + `AiKnowledgeDocRecord` 来自 `@/api/realty`** | **BUG，未切到新 API** |
| `views/ai/skills/index.vue` | `aiSkillsApi` | ❌ 直接用 `request({url: '/ai/skills/...'})` 内联 | 未走包装层（行为可能等价，但绕开 type） |
| `views/ai/mcp/index.vue` | `aiMcpApi` | ❌ 直接用 `request({url: '/mcp/tools/...'})` 内联 | 同上 |

### 后端契约需联动任务 E 验证

- `aiSkillsApi` URL 是 `/ai/skills/list` —— 走 axios `baseURL: /api` → 实际命中 `/api/ai/skills/list`，对照 [AiSkillController]
- `aiMcpApi` URL 是 `/mcp/tools` —— 同样会被加 `/api` 前缀变成 `/api/mcp/tools`，需后端确认
- `aiKnowledgeApi.uploadDocument` URL 是 `/admin/ai/knowledge/upload`，与 skills/mcp 风格不一致 —— **跨模块抛单到任务 E**

### 修复路径

1. `AiKnowledge.vue` 改用 `aiKnowledgeApi`（删 `realtyApi` 依赖）
2. `AiSkills`、`AiMcp` 视图用 `aiSkillsApi` / `aiMcpApi` 替换内联 `request`
3. 与任务 E 对齐 URL 前缀（`/ai/...` vs `/admin/ai/...` vs `/mcp/...`）

---

## 8. views/meeting/MeetingCalendar.vue（与 G-web.md 描述偏离）

**实测：本文件没有 `TODO` / `FIXME` 注释**（grep 0），所有 API 调用都已接 `meetingApi`：

- `loadMonthMeetings` → `meetingApi.getMonthMeetings(year, month)`（行 404）
- `loadDayMeetings` → `meetingApi.getDayMeetings(date)`（行 413）
- `openMeetingDetail` → `meetingApi.getMeetingDetail(id)`（行 495）
- `submitMeeting` → `meetingApi.createMeeting/updateMeeting`（行 558-561）
- `cancelMeeting` → `meetingApi.cancelMeeting`（行 579）
- `saveMinutes` → `meetingApi.saveMinutes`（行 592）
- `loadReminderConfig` / `saveReminderConfig` → `meetingApi.getReminderConfig/saveReminderConfig`

仅留 1 处占位：
- 行 604 `handleFileUpload` 仅 `message.info('上传完成，会议文件关联待接入文件服务')` —— **未真正调用文件服务 API**

### 与 G-web.md "8 个 TODO" 的差异

提示词标定为 8 个 TODO，但当前代码已被前序提交补全大部分。**建议将"MeetingCalendar 8 个 TODO"任务收敛为：**
1. 行 604 文件上传接 OSS / 后端文件服务（联动任务 F）
2. 行 622 `userApi.page({pageSize: 100})` 一次性取 100 个用户做参与人下拉 —— 数据量大需改成搜索/分页
3. `_from` 等编辑器告警可忽略

---

## 9. 统一 Copilot FAB（V4.0 MVP §闭环④，P1）

grep `Copilot|FAB|FloatButton`：**0 命中**

- `layout/index.vue` 没有挂载浮动 AI 入口
- 仅在路由 `/ai/chat` 提供整页式 AI 助手
- V4.0 PRD 要求"每页右下角 Copilot 入口"，**当前缺失**

### 修复路径（阶段 2）

1. 新建 `src/components/CopilotFab.vue` —— 右下角悬浮按钮 + Drawer 形态聊天面板
2. 挂载在 `layout/index.vue` 顶层（与 ProfileModal 同层）
3. 复用 `views/ai/chat` 已有的对话流，包成 `<CopilotChat />` 子组件被 Drawer 引用
4. 通过 `route.meta.copilotContext` 传当前页面上下文（客户/项目/会议 ID）

---

## 10. 全局 any / @ts-ignore（P1）

| 指标 | 数量 |
|---|---|
| `: any` / `as any` / `<any>` / `any[]` 出现次数 | **398** |
| `@ts-ignore` / `@ts-expect-error` / `@ts-nocheck` | **0** |

> 398 处 `any` 是 strict 关闭的天然产物。开 strict 时不会立刻爆 398 个错（许多是显式标注），但联动 `noImplicitAny` 后会显现"未标注函数参数"的真实漏洞。

### 修复路径

1. 阶段 2 不必清零，重点清理：
   - `request.ts` 内 `let cryptoConfigCache: CryptoConfig | null = null` 周边
   - `meeting.ts` 中所有 `as any` 包装的请求（行 69-101，`as any` 只是绕 RequestConfig 的额外字段）
   - `(window as any).echarts` —— 改成 ESM 导入
2. `api/*.ts` 应规范返回类型

---

## 11. chunk 拆分方案（P2）

### 现状（PROGRESS.md 0.2 节实测）

- `index-VRTBO-mA.js` **1.59MB**
- `index-C4rnF_7Z.js` **1.13MB**
- vite 警告阈值 500KB

### 主因

- `main.ts:18` 全量 `app.use(naive)` → naive-ui 整库进 bundle（≈700KB+）
- 8 个 echarts 调用点中，4 处用 `import * as echarts from 'echarts'`（静态导入），4 处用 `import('echarts')`（动态）—— **静态那 4 处把 echarts 整体打进同一 chunk**
- xterm + addon-fit
- @vicons/ionicons5 通过具名导入但 49 个文件都引，tree-shaking 不彻底
- `tiptap` 依赖装了但 src 未用，**死依赖**

### 修复路径（vite.config.ts）

```ts
build: {
  rollupOptions: {
    output: {
      manualChunks: {
        'naive': ['naive-ui'],
        'echarts': ['echarts'],
        'xterm': ['@xterm/xterm', '@xterm/addon-fit'],
        'editor': ['marked'],     // 若保留 tiptap，单分一 chunk
        'icons': ['@vicons/ionicons5']
      }
    }
  },
  chunkSizeWarningLimit: 800
}
```

补充：
1. naive-ui 改"按需引入"（写 `naive-ui/es` 子路径或用 vite 自动注册插件）
2. 4 处静态 echarts 导入改成 `import('echarts')`
3. `npm uninstall @tiptap/starter-kit @tiptap/vue-3`（src 未用）
4. 评估 jsencrypt 是否真在用（grep 验证）

### 12. build outDir 落到 starter（P2）

`vite.config.ts:14` —— `outDir: '../pengcheng-starter/.../static'` —— Day 0 已 git restore 处理；建议任务 G 阶段 2 与任务 0 协商：
- 方案 A：保持当前（前后端一体部署）+ 在 `.gitignore` 加 `pengcheng-starter/.../static/assets/`
- 方案 B：分离前端独立构建产物到 `pengcheng-ui/dist`，CD 阶段拷贝

---

## 12. 跨模块抛单（前端发现的后端契约不一致）

| 编号 | 发现于 | 后端归属 | 描述 |
|---|---|---|---|
| G→E-1 | `aiKnowledge.ts` 用 `/admin/ai/knowledge/*`，`aiSkills.ts` 用 `/ai/skills/*`，`aiMcp.ts` 用 `/mcp/tools/*` | 任务 E | URL 前缀风格不统一，建议后端收敛到 `/admin/ai/...` |
| G→F-1 | `MeetingCalendar.vue:604` 文件上传未接服务 | 任务 F | 提供 `/admin/file/upload` + `meeting_file` 关联表写入接口 |
| G→A-1 | request.ts 错误码与后端 `BizErrorCode` 字典未对齐 | 任务 A | 输出常量包 / 文档供前端 `errorCode.ts` 镜像 |
| G→F-2 | `MeetingCalendar.vue` 参与人下拉一次取 100 用户 | 任务 F | 提供搜索/分页型 `userApi.searchByKeyword(kw)` |

---

## 13. 优先级汇总

### P0（阶段 2 必做）
1. tsconfig 开 strict（先 noImplicitAny + strictNullChecks，再 strict）+ 清 TS5070 警告
2. request.ts 401 并发竞态修复（`logoutPromise` 替换 boolean）
3. v-html XSS 净化（DOMPurify）— 8 处全部覆盖
4. echarts/xterm 4 处泄漏（smarttable / analysis / quality / project/detail）补 dispose

### P1
5. AI 三页面切换到 aiKnowledgeApi / aiSkillsApi / aiMcpApi 包装层
6. 统一 Copilot FAB 组件（V4.0 MVP）
7. 按钮级权限指令 v-permission + 全局错误 Toast 与 BizErrorCode 对齐
8. logout 链路联动 messageStore.disconnect + tabsStore.reset
9. MeetingCalendar 文件上传 + 参与人搜索（联动任务 F）

### P2
10. vite manualChunks 拆 naive / echarts / xterm，删 tiptap 死依赖
11. 设计 token 收敛（CSS 变量化，详见 `web-designdna.md`）
12. build outDir 与 git ignore 策略（联动任务 0）
