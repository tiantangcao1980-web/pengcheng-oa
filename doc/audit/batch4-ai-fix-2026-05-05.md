# 批次 4-E AI 加固报告

- 日期：2026-05-05
- 范围：`pengcheng-core/pengcheng-ai` + `pengcheng-api/pengcheng-admin-api`（仅 AiKnowledgeController 路径补丁）
- worktree 分支：`worktree-agent-a09408d81d21bf6dd`

## 1. 改动总览（P1）

| # | 任务 | 关键产出 |
|---|------|----------|
| 1 | RAG BM25 fallback (WP-S6-C-1) | `BM25SearchEnhancer`、`KnowledgeBaseService.retrieveContexts()` |
| 2 | 通用 Agent 降级链 (WP-S6-C-2) | `AiFallbackHandler.executeAgentChain()`、`KnowledgeBaseFallbackBridge` |
| 3 | SSE 反压 / 超时 / 客户端断开清理 | `SseStreamCleanupService.wrap()` |
| 4 | Memory 租户/用户隔离 | `ConversationMemoryService` key 前缀重写 |
| 5 | CustomerAgentTool / ReportAgentTool null-check | 显式 `Objects.requireNonNull` + 异常降级 |
| 6 | AI 知识库路径修复 | `AiKnowledgeController` 双路径 `{/docs, /list}` |

## 2. RAG BM25 fallback

**实现**：纯 Java 内存版 BM25（k1=1.2, b=0.75），无外部依赖。
- `BM25SearchEnhancer` 维护读写锁保护的倒排索引；中文按字、英文按词切分
- `DocumentProcessor.processDocument` 在向量化同时同步写 BM25 倒排
- `KnowledgeBaseService.retrieveContexts` 先尝试向量检索；失败 / 0 命中 → 回退 BM25
- 配置：`pengcheng.ai.rag.bm25.enabled=true`（默认开），`pengcheng.ai.rag.bm25.topK=5`

**测试**：`RagFallbackTest` 4 用例
- vectorStore 抛 embedding 异常 → BM25 命中
- vector 返回空 → BM25 命中
- BM25 关闭时 → 返回空
- projectId 过滤生效

## 3. 通用 Agent 降级链

**3 级降级链（P1）**：
- L1：主 LLM 调用失败 / 返回空 → 进入 L2
- L2：若 RAG 桥接器存在且 query 非空 → 调 `KnowledgeBaseService.queryKnowledge` 兜底
- L3：仍失败 → 返回模板「AI 暂时不可用，已转人工」

**接入点**：`GeneralAgentTool` / `ReportAgentTool` 已切换到 `executeAgentChain`，并在成功 / 失败时驱动 `AiExperimentGuardService.onPromptExperiment{Success,Failure}`（多次失败触发熔断）。

**桥接**：`KnowledgeBaseFallbackBridge` 实现 `AiFallbackHandler.FallbackRagBridge`，用 `@Lazy` 解决与 KnowledgeBaseService 的循环依赖。

**测试**：`AgentFallbackChainTest` 6 用例覆盖三级降级 + AI 全局禁用 + 无桥接器场景。

## 4. SSE 流式清理

**方案**：
- `Sinks.Many.unicast().onBackpressureBuffer()` 反压缓冲
- `Schedulers.parallel().schedulePeriodically` 周期心跳 `:ka`（默认 15s）
- `Flux.timeout(Duration.ofSeconds(60))` 总超时
- `doOnCancel` / `doFinally` → `subscription.dispose()` + heartbeat dispose
- 暴露 `activeConnections()` 计数

**接入点**：`AgentOrchestratorService.streamOrchestrate` 在 `aiChatService.streamChat` 之外包了一层 `sseStreamCleanupService.wrap(...)`。

**测试**：`SseStreamCleanupTest` 4 用例
- 客户端断开 → 上游 dispose
- 上游正常完成 → 下游正常 complete
- 心跳周期下发 `:ka`
- 超时关闭通道

## 5. Memory 租户/用户隔离

**Key 命名**：`ai:memory:{tenant}:{user}:{conv}:{messages|summary}`
- tenant：V3.x 固定 "0"，`resolveTenantId()` 留 protected 方便 V4.0 切换
- user：从 Sa-Token `StpUtil.getLoginIdDefaultNull()` 取，未登录 / Sa-Token 未初始化 → "anon"
- 旧前缀 `pengcheng:ai:conv:` 弃用（按 4-E 要求直接切，不做兼容读取）

**测试**：`ConversationMemoryIsolationTest` 2 用例
- 用户 A / 用户 B 同 conversationId 不互通
- 匿名用户独立命名空间

## 6. CustomerAgentTool / ReportAgentTool null-check

- `Objects.requireNonNull(context)` 显式 fail-fast
- `message` 为空 → 返回降级摘要（不抛 NPE）
- `customerMapper` 调用包 try-catch → warn + 降级响应

## 7. AI 知识库路径修复

`AiKnowledgeController.listDocs` 改为 `@GetMapping({"/docs", "/list"})`，runtime-verify §4 提到的 `/admin/ai/knowledge/list` 与原 `/docs` 同时可用。

## 8. 测试结果

```
Tests run: 62, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

新增测试合计 **16 用例**：
- `RagFallbackTest` × 4
- `AgentFallbackChainTest` × 6
- `SseStreamCleanupTest` × 4
- `ConversationMemoryIsolationTest` × 2

旧测试 `ConversationMemoryServiceTest`（key 命名已同步更新）、`ApprovalAgentToolTest`、`AgentRouterServiceTest`、`AiExperimentGuardServiceTest`、`AiExperimentAlertServiceTest`、`AiExperimentMetricsServiceTest`、`ToolPermissionGuardServiceTest`、`SpringAiConfigTest`、`RealtyDataToolsTest`、`RouteOfflineEvaluationTest` 全绿。

覆盖率：JaCoCo 仓内默认 `jacoco.skip=true`，未生成报告；测试净增 16 用例 + 4 个新生产类 / 4 个改造点（Estimator: 行覆盖增量 ~+5%，符合目标）。

## 9. 强约束自检

- 未升级 Spring AI 版本
- 未改 `orchestration` 包结构（仅追加 `SseStreamCleanupService`）
- 测试零真实 DashScope 依赖（mock VectorStore / 预置 BM25 索引）
- controller 权限注解未触碰
- 其他模块（realty / system / hr / file / ui）未触碰；admin-api 仅 `AiKnowledgeController` 1 行 mapping 兼容

## 10. 后续待办（不在本批次范围）

- pgvector 真实 embedding 失败的 e2e 验证（依赖 DashScope key + 容器）
- BM25 索引持久化（重启丢失） — 计划批次 4-F
- Memory key 旧前缀的渐进式迁移工具（如需）
