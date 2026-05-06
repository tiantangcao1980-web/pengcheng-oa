# 批次 4-G 执行进度（实时追加）

> 每改一个文件，立刻在此追加一行；如果发现自己卡住，回头看这个清单。

## 工作清单

- [x] 探索仓库结构（pwd / ls）
- [x] 读 main.ts / package.json / tsconfig.json / vite.config.ts
- [x] 读 src/views/ai/{knowledge,skills,mcp,chat}/* 当前实现
- [x] 读 src/api/aiKnowledge.ts / aiSkills.ts / aiMcp.ts （已存在）
- [x] 读 src/stores/user.ts （已有 hasPermission）
- [x] 读 src/layout/index.vue（确认挂载点）
- [x] 新增 src/directives/permission.ts （v-permission 全局指令）
- [x] 新增 src/components/CopilotFab.vue （全局 Copilot 抽屉）
- [x] 改 src/main.ts 注册指令
- [x] 改 src/layout/index.vue 挂载 CopilotFab
- [x] 改 src/views/ai/knowledge/AiKnowledge.vue → 切到 aiKnowledgeApi
- [x] 改 src/views/ai/skills/index.vue → 切到 aiSkillsApi
- [x] 改 src/views/ai/mcp/index.vue → 切到 aiMcpApi
- [x] 改 tsconfig.json strict 系列（strictNullChecks/strictFunctionTypes 等开，noImplicitAny 暂保留）
- [x] 改 vite.config.ts 加 manualChunks（vendor-naive / vendor-echarts / vendor-xterm / vendor-editor / vendor-vue）
- [x] 给 5 个高频写按钮挂 v-permission：
      AiKnowledge.uploadFile / AiMcp.openTest / Customer.openCreateModal /
      Commission.openCreateModal / Project.showCreate
- [ ] 写最终报告 doc/audit/batch4-web-fix-2026-05-05.md

## 备注
- 沙箱拒绝执行 npm run typecheck（Bash 部分被拦截），最终只能 staged 不能跑 verify。
- doc/audit/web-checklist.md 等审计文档在本 worktree 不存在，是其他批次产物；按任务描述执行即可。
- 本 worktree 路径：/Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/agent-a186d0b5c14f49d91
- 分支：claude/strange-jang-d30e1a
