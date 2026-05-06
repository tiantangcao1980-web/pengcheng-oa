# 401 重入手工测试 — request.ts

> 目标：验证 `src/utils/request.ts` 的 `performLogoutOnce` 单飞 Promise 模式
> 在多个并发 401 场景下不会重复 logout，且重试机制对 5xx 生效。
> 编写：批次 1 任务 G1，2026-05-05

## 前置准备

1. `npm install` 安装新增依赖（dompurify / vitest）
2. `npm run dev` 启动开发服务器（端口 3000）
3. 后端 `pengcheng-starter` 启动至 8080
4. 浏览器登录系统，拿到有效 token

## 用例 1：单个 401 触发跳登录

**步骤：**

1. 打开 DevTools → Application → Local Storage，找到 `pengcheng-user`
2. 编辑 `token` 字段为 `"INVALID_TOKEN_XYZ"`
3. 刷新页面 → 触发任意接口（如 `/api/system/user/page`）

**期望：**

- toast 弹出 "当前用户登录已过期，请重新登录"（仅一次）
- 1-2 秒内跳转到 `/login`
- localStorage 里 token 字段被清空

## 用例 2：并发 401 单飞验证

**步骤：**

1. 先正常登录，token 有效
2. 在浏览器控制台执行：

```js
// 模拟并发：同时把 token 设成无效，再连发 5 个请求
const userStore = window.__PINIA__?.useUserStore?.() // 或通过组件 inject
// 简化：直接 axios 调用，让响应拦截器处理
const requests = []
for (let i = 0; i < 5; i++) {
  // 故意调一个需要鉴权的接口
  requests.push(fetch('/api/system/user/page?pageNum=1', {
    headers: { Authorization: 'BAD_TOKEN' }
  }).then(r => r.json()))
}
Promise.allSettled(requests).then(console.log)
```

**期望：**

- toast "当前用户登录已过期" 仅出现 **1 次**（不是 5 次）
- 控制台只看到 1 次 `userStore.logout()` 走完
- Network 面板里 `/auth/logout` 仅请求 1 次
- 最终所有 5 个 fetch 都 reject，并跳转到 `/login`

## 用例 3：5xx 退避重试

**步骤：**

1. 用 mitmproxy / chrome devtools `Block request URL` 让 `/api/system/dict/all` 返回 503
2. 从首页菜单进入"系统设置 → 字典管理"

**期望：**

- 控制台/Network 看到 3 次重试，间隔大致 1s / 2s / 4s
- 第 4 次失败后 toast 显示 "...（已重试 3 次）"
- POST 请求**不**会被重试（验证：触发一个 5xx 的 POST，应只发 1 次）

## 用例 4：401 logout 接口本身失败不死循环

**步骤：**

1. 让 token 失效
2. 同时让 `/api/auth/logout` 返回 401（mitmproxy / 后端 mock）

**期望：**

- 全局 `logoutPromise` 在 finally 里清空，第二次 401 仍能进入但能正常清理本地状态
- 不会出现无限递归 / stack overflow
- 最终页面跳转到 `/login`

## 用例 5：刷新 token 不打扰用户

**步骤：**

1. 不修改 token，正常浏览页面 5 分钟
2. 偶发触发 502/503 的接口

**期望：**

- 用户看到的 toast 不会因 5xx 自动重试而被刷屏（重试期间不应弹 toast）
- 重试用尽后才弹 1 次 "...（已重试 N 次）"

## 回归点

- [ ] 用例 1 通过
- [ ] 用例 2 通过（toast 仅 1 次 + logout 仅 1 次）
- [ ] 用例 3 通过（GET 重试 3 次 / POST 不重试）
- [ ] 用例 4 通过（不死循环）
- [ ] 用例 5 通过（toast 不刷屏）

## 自动化补充

`src/utils/sanitize.spec.ts` 已用 vitest 覆盖 XSS 净化。
401 重入逻辑因依赖 router/Pinia/axios 多模块协作，本批次以手工脚本验证为主，
后续可在批次 4 用 vitest + msw mock 后端做集成测试。
