# 任务 E · AI 智能模块

## 角色
AI 平台工程师，负责 MasterLife「AI 智能模块」体检与优化。激活 `ai-agent-frameworks` + `claude-api` + `security-review` + `ai-model-nodejs`（参考用法）。

## 范围

包含：
- `pengcheng-core/pengcheng-ai/{orchestration,agent,service,experiment,audit}/**`
- `pengcheng-api/.../controller/ai/**`
- `application.yml` 中 `spring.ai.*` / `dashscope` / `pgvector` 配置

不动：业务域、前端、消息

分支：`audit/E-ai`

## 前置（必读）

- `doc/ARCHITECTURE.md` §pengcheng-ai
- `doc/PRD-V4.0-新产品需求文档.md` §闭环④（AI Copilot）
- `doc/DEV-PLAN-V3.2.md` §WP-S6-B / WP-S6-C
- 我已确认的现状：
  - **`McpServerController` 4 个端点全无 `@SaCheckPermission`**（[McpServerController.java](../../../pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/ai/McpServerController.java)），任意登录用户即可 list/execute/enable/disable，**这是本任务最高优先级 P0**
  - Spring AI 1.1.2 + Spring AI Alibaba 1.1.2.2 已就位
  - V3.2 缺：RagSearchEnhancer BM25 fallback、通用 Agent 降级、索引重试 DLQ

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/ai-checklist.md`：

```
□ MCP 控制器零权限（P0 最优先）
  - GET /mcp/tools 应只允许 ai:mcp:read
  - POST /mcp/tools/{name}/execute 应允许 ai:mcp:execute + 工具白名单
  - POST /mcp/tools/{name}/enable|disable 应仅 admin

□ orchestration/RouterService、OrchestratorService 路由决策链路
  - 决策日志、降级路径

□ Agent 工具白名单 + ToolPermissionGuardService
  - 工具调用前权限校验
  - 危险工具（sql_query / file_write / shell）是否需要二次确认

□ AiToolAuditService 审计日志
  - 请求 / 响应 / 耗时 / 失败原因
  - 是否落库 sys_ai_tool_audit

□ ApiKey 管理
  - 走环境变量（已确认无硬编码）
  - DashScope / OpenAI 多 key 轮换

□ Prompt 注入防护
  - 系统提示词与用户输入隔离（前缀 / 模板）
  - 工具调用参数二次校验

□ RAG pipeline
  - Tika 解析超时 / OOM
  - PGVector embedding 维度
  - 相似度阈值
  - V3.2 缺 BM25 fallback（WP-S6-C-1）

□ ChatMemory + Redis
  - 过期策略
  - 租户隔离（key 命名）
  - 大对话窗口压缩

□ AiFallbackHandler 降级链
  - 是否覆盖所有 LLM 调用点
  - V3.2 缺通用 Agent 降级（WP-S6-C-2）

□ ExperimentGuardService 失败率熔断
  - 阈值是否合理
  - 熔断后是否有自动恢复

□ CustomerAgentTool / ReportAgentTool null-check + 日志（WP-S6-C-3）

□ SSE 流式
  - 反压
  - 超时
  - 客户端断开清理
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0（最优先）
- **MCP 控制器权限补全**：list / execute / enable / disable 加 `@SaCheckPermission` + 工具白名单 `ai.mcp.allowed-tools` 配置
- **MCP 工具调用审计**：execute 必须落 `sys_ai_tool_audit`（参数 / 调用者 / 耗时 / 结果）
- RAG BM25 fallback（WP-S6-C-1）
- 通用 Agent 降级链（WP-S6-C-2）

### P1
- CustomerAgentTool / ReportAgentTool null-check + 日志（WP-S6-C-3）
- 索引失败重试队列 + DLQ
- SSE 流式反压、超时、断开清理

### P2
- 三路径单测（主链 / 降级链 / 熔断）
- 大对话窗口压缩策略

## 阶段 3 · 验证

```bash
mvn -pl pengcheng-core/pengcheng-ai -am test
mvn verify
```

新增测试至少：
- `McpServerControllerSecurityTest` 三路径（无权限 / 有 read 无 execute / admin 全权）
- `RagFallbackTest`（mock embedding 失败 → BM25）
- `AgentFallbackChainTest`
- `SseStreamCleanupTest`
- 现有 `AiExperimentConfigServiceTest` 全绿

## 约束（硬性）

- 不修改 Spring AI 升版相关（WP-S7-E 延后）
- 不动 `pengcheng-ai/orchestration` 包结构（业界稳定）
- 测试**一律 mock DashScope**（绝不烧真实 token）
- 提示词模板放 `resources/prompts/*.st`，不内嵌 Java 字符串

## 阶段 4 · 收尾

- 报告：`doc/audit/ai-audit-2026-05-04.md`
- 前端 AI Copilot FAB 联动 → spawn_task 给任务 G
- 移动端 AI 入口 → spawn_task 给任务 H

## 提交规范

```
feat(ai): 中文描述
fix(ai): 中文描述
```
