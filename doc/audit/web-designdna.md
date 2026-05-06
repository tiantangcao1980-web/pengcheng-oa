# 任务 G · PC 前端 — 设计审计 (Design DNA)

> 范围：`pengcheng-ui/**`
> 时间：2026-05-04
> 方法：基于 Google Stitch DESIGN.md / designdna 框架 + 实测 token 提取
> 约束：按 V4.0 SMB 协作平台定位收敛，**不大改**，主目标是统一与去模板化

---

## 1. Purpose Statement

MasterLife PC 后台是面向 **小型房产中介+联盟商团队（10-200 人）** 的协作中枢，集"客户/项目/财务/会议/AI 助手"于一处。它**不是** Salesforce/Lark/钉钉的克隆体，而是给一线置业顾问与运营管理者用的"轻量、快、AI-first"工作台。

设计的首要目标：让一个销售在打开网页 3 秒内就知道"今天该做什么"，并在 1 次点击内进入主流任务（拨打/录入/会议）。

---

## 2. Aesthetic Direction

不是泛指的"现代简约"。从现有代码读出的**实际倾向**与**目标方向**：

### 2.1 当前实际倾向（实测）

- **Naive UI 默认风**：圆角中等 (4-8px)、绿色主色 `#18a058`、表格密度偏宽
- **暗色模式做了大量样式覆盖**（styles/index.scss 行 16-509，500 行覆盖），存在大量 `!important`，说明 token 体系没建立
- **侧边栏有"暗色 / 亮色"两套主题**（layout/index.vue），通过 class 切换
- **按钮 type="primary"** 大量使用，但 size 不统一（small/medium 混用）

### 2.2 目标方向（推荐 — Linear × Notion × Tencent 文档 三者交集）

| 维度 | 选项 | 取舍 |
|---|---|---|
| 信息密度 | **中高密度（接近 Linear / Vercel Dashboard）** | SMB 一线销售在小屏笔记本上工作，不要 Apple HIG 的呼吸感太大 |
| 视觉调性 | **理性 / 工具感 / 不喧哗**，反对花哨渐变 | 与"AI 助手 FAB"形成对照，工具区克制，AI 区可以略亮 |
| 动效 | 微动效（150-200ms 过渡） | 路由切换 fade，TabBar 切换无 spring |
| 角色对比 | 销售一线 vs 管理后台 vs AI 区 | 三个色调上略有暖/冷分区（详见 §6） |

**避免词**："magical"、"playful"、"AI-native gradient"、"glass-morphism"、"3D depth"。

---

## 3. Color Palette（实测 + 收敛建议）

### 3.1 实测当前调色板（从 styles/index.scss + layout/index.vue 提取）

| 用途 | 当前 hex | 出现频率 |
|---|---|---|
| 主色（按钮 / 链接 / 激活态） | `#18a058`（naive 默认绿）/ `#60a5fa`（暗色） / `#2563eb`（消息气泡） | 三色混用 |
| 浅色背景 | `#F3F4F6` | 主要页面背景 |
| 浅色卡片 | `#FFFFFF` | n-card |
| 深色背景 | `#101014` | dark-theme body |
| 深色卡片 | `#18181c` | dark-theme card |
| 深色一级文字 | `#1F2937` | light text |
| 深色二级文字 | `#374151` / `#6B7280` | hint |
| 暗色一级文字 | `#ffffffd1` | 81% 白 |
| 暗色二级文字 | `#a1a1aa` / `#71717a` | hint |
| 边框 | `#E5E7EB`（亮）/ `#3f3f46`（暗） | 一致 |
| 状态-成功 | `#22c55e` / `#18a058` | 两个绿不统一 |
| 状态-警告 | `#f59e0b`（推断） | tag warning |
| 状态-错误 | naive 默认红 | 未自定义 |
| 状态-信息 | `#2563eb` | 蓝 |

> 当前调色板**最大问题**：主色绿 `#18a058`、链接蓝 `#2563eb`、激活蓝 `#60a5fa`、成功绿 `#22c55e` 同时存在，主色身份模糊。

### 3.2 收敛建议（不大改前提下）

**核心：把"主色 = 绿"改为"主色 = 深蓝/靛蓝"，更符合协作 SaaS 的稳重定位**

```
--brand-primary:        #2563EB   /* 主操作 / 链接 / 激活态 */
--brand-primary-hover:  #1D4ED8
--brand-primary-active: #1E40AF
--brand-primary-soft:   #DBEAFE   /* 卡片高亮底 */

--accent-ai:            #8B5CF6   /* AI / Copilot 专属紫，区分工具 vs AI */
--accent-ai-soft:       #EDE9FE

--state-success:        #16A34A
--state-warning:        #F59E0B
--state-danger:         #DC2626
--state-info:           #0EA5E9

--bg-app-light:         #F8FAFC   /* 替换 #F3F4F6，更冷一档 */
--bg-app-dark:          #0B0F19   /* 替换 #101014，更深 */
--bg-card-light:        #FFFFFF
--bg-card-dark:         #111827

--text-1-light:         #0F172A
--text-2-light:         #475569
--text-3-light:         #94A3B8
--text-1-dark:          #F1F5F9
--text-2-dark:          #94A3B8
--text-3-dark:          #64748B

--border-light:         #E2E8F0
--border-dark:          #1F2937
```

> 实施方式：放在 `src/styles/tokens.scss`，naive-ui 通过 `n-config-provider :theme-overrides` 注入主色，避免直接改 naive 内部 CSS。

---

## 4. Typography（具体字体名）

### 4.1 实测当前

`styles/index.scss:9`:

```scss
font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Oxygen, Ubuntu, Cantarell, sans-serif;
```

- ✅ 西文用 Inter（合理）
- ❌ **完全没有中文字体声明** —— 中文走系统默认（macOS 走 PingFang / Windows 走微软雅黑），跨端字重不一致
- ❌ 没有等宽字体（终端、代码块场景需要）
- ❌ 字号没有 token，散落在各组件 inline style

### 4.2 推荐字体栈

```scss
// 文本
--font-sans: 'Inter', 'PingFang SC', 'HarmonyOS Sans SC', 'Microsoft YaHei UI',
             -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
// 等宽（终端 / 代码 / 数字对齐）
--font-mono: 'JetBrains Mono', 'SF Mono', Menlo, Consolas, 'Source Code Pro', monospace;
// 数字（金额表格强烈推荐 tabular-nums）
font-feature-settings: "tnum" 1, "cv11" 1;

// 字号 scale（Tailwind 风）
--text-xs:   12px / 16px;   // 表格次级
--text-sm:   13px / 20px;   // 表格主体（替换默认 14）
--text-base: 14px / 22px;   // 正文
--text-lg:   16px / 24px;   // 卡片标题
--text-xl:   18px / 28px;   // 页面标题
--text-2xl:  22px / 32px;   // 仪表盘大数
--text-3xl:  28px / 36px;   // 欢迎页
```

理由：
- 协作 SaaS 表格密度建议主体 13px（Linear/Vercel 都是），现在 naive 默认 14px 偏大
- `tnum` (tabular-nums) 让金额/编号表格列宽稳定
- 中文 PingFang SC + HarmonyOS Sans SC 双兜底（华为机器无 PingFang）

---

## 5. Layout Strategy

### 5.1 当前布局

- 三种 sider 模式：左/右/顶（layout/index.vue 行 124-158）
- 默认左侧 240px、collapse 64px
- TabBar（v-if="themeStore.showTabs"）类 IDE 标签
- 内容区 padding 由各页面自管（多数 `padding: 20px`）

### 5.2 建议

**保持三模式，但收敛默认 + 加 dense 表格类**：

| 元素 | 现状 | 建议 |
|---|---|---|
| 默认 sider 宽度 | 240px | **保留 240px**，但文字字号 13px（节省纵向） |
| collapse 宽度 | 64px | 保留 |
| 内容区 padding | 20px | **改成 16px**，桌面信息密度提升 |
| 表格密度 | naive 默认 (medium) | **改 small**，padding 8 12 |
| 卡片间距 | 16px | 保留 |
| 圆角 token | 4-8px 散落 | 收敛到 `--radius-sm: 4px / --radius-md: 8px / --radius-lg: 12px` |
| 阴影 token | 1 套散落 | 收敛 `--shadow-sm/md/lg/xl` |

### 5.3 信息架构层级（Header / Sider / Tab / Content / Copilot FAB）

```
+--------------------------------+----------------------+
| logo  | breadcrumb /搜索 主题 通知 头像 |
+--------+-----------------------+----------------------+
|        |  TabBar (可关)                                |
| sider  +-----------------------+----------------------+
| 240px  |                                              |
|        |   Content (padding 16)                       |
|        |                                              |
|        |                                ┌───┐ Copilot │
|        |                                │ ✦ │  FAB   │
+--------+--------------------------------└───┘---------+
```

Copilot FAB（**当前缺失**）应在 Content 右下角悬浮，z-index 高于 Content 但低于 Modal。

---

## 6. 视觉分区（Tool / Domain / AI）

| 区域 | 模块 | 主色调 | 卡片风格 |
|---|---|---|---|
| 工具 | system / monitor / log / tool | 中性灰 + brand-primary 蓝 | 信息密度高，表格为主 |
| 业务 | realty / hr / org / finance | brand-primary 蓝 + 状态色 | 看板 + 表格混排 |
| 协作 | message / meeting / doc / project / smart-table / todo | 蓝色 + 暖色 accent | 对话/列表/卡片 |
| AI | ai/* + 全局 Copilot FAB | accent-ai 紫 + 渐变（仅 FAB 与 AI 主入口） | 强调对话流 |

> 这种分区不靠"换主题"，仅靠卡片右上角的小色块 / 图标主色 / FAB 颜色来区分，避免视觉割裂。

---

## 7. 页面间视觉不一致点（实测）

| 不一致项 | 现状 | 建议 |
|---|---|---|
| 按钮 size | system/user 用 `size="small"`、realty/customer 部分用 default、Layout 顶栏混用 | 全局统一 `size="small"`（除主操作 CTA） |
| 表格密度 | naive 默认 medium，部分页面 inline 改 small | 全部 small；通过 ConfigProvider 改默认 |
| 主色 | `#18a058` (naive)、`#2563eb` (chat 自我消息)、`#60a5fa` (暗色激活) | 收敛到 `--brand-primary: #2563EB` |
| Toast / Message | 全局通过 `window.$message`，部分用 `useMessage()` 局部 | 统一 `window.$message`，封装 `notify(code, ...)` 与 BizErrorCode 联动 |
| 空状态 | 各页 `n-empty`（30 个文件），文案五花八门："暂无数据"/"暂无待办"/"暂无通知"/"未找到匹配菜单" | 建文案库 `src/constants/emptyText.ts` |
| 错误状态 | 没有统一错误页骨架 | 加 `src/components/EmptyState.vue` 包 n-empty + 操作引导 |
| 加载状态 | n-spin 层级混乱（page 级 / 组件级 / 按钮级混用） | 表格用 `:loading` prop，按钮用 `:loading`，页面用 skeleton 而非 spin |
| 暗色覆盖 | 500 行 `!important` 暴力覆盖 | naive `n-config-provider :theme-overrides` 注入暗色 token |
| 圆角 | naive 默认 3px，自定义元素 4/6/8/12 各种都有 | 收敛 sm 4 / md 8 / lg 12 |
| 阴影 | 自定义 `0 1px 3px 0 rgb(0 0 0 / 0.1)` 等多版本 | 收敛 token 4 档 |
| 字体 | 没有中文字体栈 | 加 PingFang SC / HarmonyOS Sans SC |
| 数字对齐 | 金额表无 tabular-nums | 表格列加 `font-feature-settings: 'tnum'` |
| 头像形态 | 顶栏 round small, 消息 round small, 联系人各种尺寸 | 收敛 24/32/40 三档 |

---

## 8. 优化方向（按 V4.0 SMB 协作平台定位收敛，不大改）

### 8.1 Phase 1（阶段 2 P2，可与代码同 PR 出）

1. 新建 `src/styles/tokens.scss` —— 颜色 / 字号 / 圆角 / 阴影 / 间距全 CSS 变量
2. `App.vue` 顶层包 `<n-config-provider :theme-overrides="themeOverrides">`，把 brand-primary 蓝注入 naive
3. 表格统一 `size="small"`（在 ConfigProvider 注入）
4. 按钮统一 `size="small"`（除登录页 CTA 外）
5. 字体栈加中文 PingFang SC + HarmonyOS Sans SC
6. 把 `styles/index.scss` 500 行 dark `!important` 替换为 token-based override（只保留必要的）

### 8.2 Phase 2（不在本审计阶段）

1. Copilot FAB 组件（紫色 accent-ai）
2. AI 区（/ai/*）头部加 accent-ai 渐变 banner，与工具区视觉分隔
3. EmptyState / ErrorBoundary 组件库化
4. 表格列预设：金额（tabular-nums + 右对齐）、状态（tag + 颜色映射）

### 8.3 不做的事

- ❌ 不引入新 UI 框架（保留 naive-ui）
- ❌ 不做大范围视觉重做（不动登录页插画 / 不动仪表盘卡片排版）
- ❌ 不引入 tailwindcss（与 naive scss 风格冲突，token 化已足够）
- ❌ 不做"AI-native gradient" 那种网红风（与 SMB 用户严肃工作场景冲突）

---

## 9. 一句话总结

当前 UI 是"naive-ui 默认风 + 暗色暴力覆盖 + 各页面自管"的混合产物，缺一套**实质性的 token 体系**与**主色身份**。建议把主色从绿收到蓝（`#2563EB`），AI 区独立紫（`#8B5CF6`），中文字体栈补齐，表格/按钮统一 small，写一套 `tokens.scss` + naive ConfigProvider 注入 —— 这一组改动可在阶段 2 P2 内完成，**视觉提升大、风险低、不破坏现有页面**。
