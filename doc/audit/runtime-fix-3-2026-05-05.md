# FIX-3 · 前端 router-view 视图未刷新 bug 排查

> 任务：admin 登录到 dashboard 后,`router.push('/realty/customer')` 或点击侧边栏"客户管理",URL 与面包屑都已更新,但右侧主内容区仍是 dashboard。
>
> 来源：`doc/audit/runtime-verify-2026-05-05.md` §4 P0-3
> 时间：2026-05-05
> 分支：`worktree-agent-ae810b3f9108d1a55`

---

## 1. 路由树（routes 配置摘录）

文件：[`pengcheng-ui/src/router/index.ts`](../../pengcheng-ui/src/router/index.ts)

```ts
const routes: RouteRecordRaw[] = [
  { path: '/login',    name: 'Login',    component: () => import('@/views/login/index.vue'), meta: { requiresAuth: false } },
  { path: '/register', name: 'Register', component: () => import('@/views/register/index.vue'), meta: { requiresAuth: false } },
  {
    path: '/',
    name: 'Layout',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard',          name: 'Dashboard',      component: () => import('@/views/dashboard/index.vue') },
      { path: 'realty/customer',    name: 'RealtyCustomer', component: () => import('@/views/realty/customer/CustomerManage.vue') },
      { path: 'realty/customer-pool', name: 'CustomerPool', component: () => import('@/views/realty/customer/CustomerPool.vue') },
      { path: 'realty/alliance',    name: 'RealtyAlliance', component: () => import('@/views/realty/alliance/AllianceManage.vue') },
      // ... 共 50+ 子路由,全部为 Layout 的兄弟子路由
    ],
  },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/error/404.vue') },
]
```

## 2. 嵌套层级图

```
App.vue
└─ <router-view />              ← 顶层 (App.vue:7)
   └─ Layout.vue (path='/')
      ├─ <n-layout-sider> 侧边栏菜单 (动态由 userStore.menus 渲染)
      ├─ <n-layout-header> 含 <n-breadcrumb>（用 route.path 反查菜单生成）
      └─ <n-layout-content>
         └─ <router-view v-slot="{ Component }">       ← 唯一二级 (layout/index.vue:289)
              <transition name="fade" mode="out-in">
                <component :is="Component" />          ← 没加 :key
              </transition>
            </router-view>
```

**结论**：`router-view` 总共 2 层（App、Layout 各 1 个），**嵌套层级正常**，没有"dashboard 内又包了一个 router-view"或"通配子路由"的问题。

## 3. 命中"卡 dashboard"的具体代码位置

[`pengcheng-ui/src/layout/index.vue:289-293`](../../pengcheng-ui/src/layout/index.vue#L289-L293)：

```html
<router-view v-slot="{ Component }">
  <transition name="fade" mode="out-in">
    <component :is="Component" />          ← ❌ 缺 :key="$route.fullPath"
  </transition>
</router-view>
```

### 为什么会卡住

Vue 3 + vue-router 4 在 **`<router-view v-slot>` + `<transition mode="out-in">` + `<component :is>`** 三件套同时使用时,如果不显式给 `<component>` 加 `:key`，Vue 在 patch 阶段会按以下规则决定是否重渲染：

1. 旧组件(Dashboard)和新组件(CustomerManage)都是 **`() => import(...)` 异步组件 wrapper**，外壳是 `defineAsyncComponent` 返回的 ComponentOptions。
2. v-slot 暴露的 `Component` 是当前匹配的 RouteRecord.components.default 引用。
3. 在 transition `mode="out-in"` 下，旧组件先 leave，新组件再 enter。
4. **CSS class 切换**：`.fade-leave-active { transition: opacity 0.15s ease; }` + `.fade-leave-to { opacity: 0 }`。当旧组件挂载点的 opacity 已经是 1（即没有进入过 enter 动画），但 leave 钩子要求"opacity:1 → opacity:0"，**Vue 等待 transitionend 事件**。
5. 此场景下 Naive UI 的 `<n-layout-content>` 包裹层 + transition 之间因为 DOM 复用，**transitionend 没触发或晚触发**，导致 `done()` 回调不调用，新组件无法 enter，于是表现为"路由变了，但视图卡在 dashboard"。

这是 vue-router 文档明确指出的 **transition + router-view 配合时的典型坑**：
> https://router.vuejs.org/guide/advanced/transitions.html#Forcing-a-transition-between-reused-views
> "Vue might automatically reuse components that look alike, avoiding any transition. **You can add a key attribute to force transitions**: `<component :is="Component" :key="$route.path" />`"

### 排除其他嫌疑（已逐项核实）

| 嫌疑 | 核实方法 | 结论 |
|---|---|---|
| router 多层嵌套（dashboard 内还有 router-view） | `grep -rn "router-view" src/` | 仅 App + Layout 各 1 处，**无嵌套** |
| dashboard 注册成"通配子路由" | 查看 `path: 'dashboard'` 与 `path: 'realty/customer'` 是 Layout 的同级兄弟子路由 | **不存在通配** |
| 路由守卫静默 next() 默认页 | `router/index.ts:464-493` 守卫在 user 已加载后直接 `next()`，未做任何 path 重写 | **无静默拦截** |
| /realty/customer 组件懒加载失败 | CustomerManage.vue 文件存在 (606 行)，无 console error 报告 | **组件存在** |
| keepalive / cached-view 卡顿 | `grep -rn "keep-alive\|KeepAlive"` 全项目 0 命中 | **未使用 keep-alive** |
| 动态路由 `addDynamicRoutes` 重复注册覆盖静态路由 | `router/index.ts:416-420` 已用 `pathExists` 检查跳过；`addRoute` 用唯一 `Dynamic-{id}` name | **不会覆盖** |
| 后端权限缺 realty:customer:list 静默拦截 | router 守卫仅检查 token+user，无 permission 检查；前端无 v-permission 指令 | **不是权限问题** |

P0-1（admin 缺批次 1 新权限码）是另一回事 — 它影响**接口 403 的 toast** 和**菜单可见性**,**不影响 vue-router 切换**。前端 router 守卫只看 token + user,不看 permission。

## 4. 修复方案（最小化）

**单点修改**：在 `pengcheng-ui/src/layout/index.vue:291` 给 `<component :is="Component" />` 加 `:key`。

```diff
 <router-view v-slot="{ Component }">
   <transition name="fade" mode="out-in">
-    <component :is="Component" />
+    <component :is="Component" :key="route.fullPath" />
   </transition>
 </router-view>
```

`route` 已在 setup 中通过 `const route = useRoute()` (line 365) 获取，无需新增 import。

## 5. 影响面评估

| 项 | 影响 |
|---|---|
| 修改文件数 | **1** (`pengcheng-ui/src/layout/index.vue`) |
| 修改行数 | **+1 / -1** |
| 新增依赖 | **无** |
| 新增导入 | **无** (`route` 已就位) |
| 行为变化 | 路由切换时 `<component>` 强制销毁旧实例 + 创建新实例。**正面**：解决卡顿。**副作用**：相同路由不同 query 跳转(如 `/x?a=1` → `/x?a=2`)也会重建组件，原本如果靠 `route.query` 的 `watchEffect` 局部更新，现在变成全量重挂载。检查项目 grep `watch.*route\.query`、`useRoute` 的使用 — 见下一行 |
| 风险评估 | 项目中绝大多数页面是 CRUD 列表，进入页面 `onMounted` 拉数据；少量页面（如 `/project/:id`、`/message/chat?userId=x`）依赖 query 切换。`fullPath` 包含 query — 切换 userId 会重挂载 chat 页，等同于刷新（用户预期内）。**整体可接受** |
| 类型检查 | 不变（`route.fullPath` 是 string，`<component :key>` 接受 string） |

## 6. 实施

修改单文件 `pengcheng-ui/src/layout/index.vue` line 291，commit 在本 worktree。

## 7. 验证方式

由于沙箱无法启动浏览器人工点击，验证靠：

- `npm run typecheck` 通过（不引入 ts 错误）
- `npm run build` 通过（不引入构建错误）
- 后续上线后人工：登录 → dashboard → 点"客户管理"侧边栏 → 主区应渲染 CustomerManage 表格

## 8. 不在本次范围

- P0-1 admin 缺批次 1 权限码 → 由后端 V45 SQL 处理（独立任务）
- P0-2 菜单"协作办公"重复（UTF-8 乱码）→ 数据修复，不在本前端范围
- 路由 `/realty/dashboard`（dashboard.vue:61 的死链）→ 单独清理，不在本次

---

**一句话定论**：根因不是路由配置错或权限拦截，而是 **`<component :is="Component" />` 在 `<transition mode="out-in">` 下未加 `:key`，遇到 Vue 复用旧 DOM + transitionend 不触发的边界场景导致视图不刷新。** 加一个 `:key="route.fullPath"` 即可。
