# MasterLife uniapp 移动端诊断清单（批次 4-H）

> 目标：覆盖 H5 / 微信小程序 / 原生 APP 多端的"真正能跑、能上线"的体验底线。

## 一、入口与导航
- [x] tabBar 4 项（工作台/消息/通讯录/我的）已配置
- [x] 已注册的页面与 `pages/*` 实际文件 1:1 对齐（`verify:miniapp` 校验）
- [x] 未配置的硬编码 `localhost:port` 资源（`verify:miniapp` 校验）
- [x] 财务 P0 三页面（commission / receivable / project）已新增并注册到 pages.json

## 二、网络层
- [x] `utils/request.js` 统一拦截 401 → 跳登录
- [x] `utils/api.js` 集中收口，禁止页面里直接 `uni.request`
- [x] App / Admin 端 API 分组清晰（/api/app vs /api/admin）
- [x] `verify:api` 检查 31/31 通过
- [ ] 后端 401 fallback 文案（前端已 toast，后端可扩展友好 message）

## 三、长连接
- [x] `utils/websocket.js` 唯一 WS 客户端（**严禁删除**）
- [ ] WS 心跳 / 重连策略需补单测

## 四、安全
- [x] Token 存 storage 并在请求头 Authorization 透传
- [x] 客户手机号在前端不解密，依赖后端 mask
- [ ] 小程序受限场景下加 token 过期检查（V4.1）
- [x] 不在前端做敏感字段加密 → 由后端 + HTTPS 兜底

## 五、视口 / 安全区
- [x] 所有 100vh 同时写 100dvh（verify 已通过）
- [x] 所有 fixed-bottom 区块带 `env(safe-area-inset-bottom)`

## 六、AI 模块（V4.0 Copilot）
- [x] /api/app/ai/chat 接通
- [x] /api/app/ai/copywriting 接通
- [x] 历史会话本地缓存 + 切换
- [x] 客户分析联动入口
- [x] 流式响应（uniapp 兼容降级：分块 typeWriter）
- [ ] 后端 SSE 端点上线后切真流式（待 batch-3 / V4.1）

## 七、财务模块（P0 完工项）
- [x] 佣金列表（status / period 筛选）
- [x] 佣金详情（含审批节点 + 变更日志 + 通过/驳回）
- [x] 应收列表（含逾期 badge + 统计 bar）
- [x] 应收详情（登记到账）
- [x] 项目列表 / 详情 + 当前佣金规则 / 历史版本
- [x] 成交确认页（`/pages/dealConfirm/index?id=X`）

## 八、原生 APP（仅方案，未实施）
- [ ] HBuilderX 云打包流水线 → 见 `doc/audit/uniapp-app-pipeline.md`
- [ ] iOS 证书 / Android keystore 落地
- [ ] CI 自动出 apk / ipa（V4.1+）

## 九、待办（V4.1）
1. 真 SSE / WS 流式 AI（接 /api/admin/ai/chat/stream）
2. 客户分析卡片化（结构化 displayType=card）
3. 佣金详情 PDF 凭证下载
4. 离线提交队列指数退避
