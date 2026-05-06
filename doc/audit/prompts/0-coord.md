# 任务 0 · 审查统筹（常驻 main，不动业务代码）

## 角色
你是 MasterLife V3.2 → V4.0 全模块审查的总协调员，常驻 main 分支不动业务代码。

## 启动 Day 0 必做（紧急 P0，按顺序）

> ⚠️ 这四件事之前的 CI 全是绿色幻觉，不修完不要启动任务 A~H。

1. **修 CI/CD 路径**
   - `.github/workflows/ci.yml` / `cd.yml` 里所有 `working-directory: pengcheng-admin` 与 `pengcheng-admin/...` 路径前缀全部去掉（仓库根已不存在 `pengcheng-admin/` 子目录）
   - 影响行至少：`ci.yml:51, 68, 76, 91, 94, 98, 102, 106, 113`、`cd.yml:42, 49, 50, 53, 77`
   - 改完触发一次 PR，确认 GitHub Actions 真正开始跑

2. **修前端 typecheck 脚本名**
   - `ci.yml` Frontend 段改 `npm run type-check --if-present` → `npm run typecheck`（去掉 `--if-present`，让真错误暴露）
   - 不要去改 `package.json` 里的 `typecheck` 字段（已有用户在用）

3. **恢复 JaCoCo 门禁**
   - 去掉 `pom.xml:40` 的 `<jacoco.skip>true</jacoco.skip>`
   - 先跑 `mvn -T 1C clean verify` 量当前真实覆盖率，写到 `doc/audit/PROGRESS.md` §0 基线
   - 如果当前覆盖率低于 `coverage.line.minimum=0.45`，先把 `minimum` 调到当前实际值 -2%，避免直接红 CI；后续每个任务收尾时把它推高 1~2%

4. **确认任务 E 接走 MCP 权限**
   - [McpServerController](../../../pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/ai/McpServerController.java) 4 个端点目前零权限标注
   - 在 `PROGRESS.md` 紧急 P0 区登记，任务 E 起跑时必须当 P0 接走

## 日常职责（每天循环）

1. `git fetch --all` 查看 `audit/A-base` ~ `audit/H-app` 远端分支状态，更新 `doc/audit/PROGRESS.md`
2. 拉取已就绪 PR，本地跑：
   ```bash
   mvn -T 1C clean verify
   cd pengcheng-ui && npm ci && npm run typecheck && npm run lint && npm run build
   cd ../pengcheng-uniapp && npm run verify
   bash scripts/verify-local.sh --full
   ```
3. 全绿才合，任何破坏构建基线的 PR 直接打回，不强合
4. 合并后立即跑一次 Playwright 冒烟（如未建则用 manual 步骤）：登录 → 客户列表 → 创建跟进 → 发起审批 → AI 对话 → 看板
5. 任何任务报告里写到「跨模块问题」按归属抛 `mcp__ccd_session__spawn_task`，登记到 `PROGRESS.md` §4
6. 每天结束 `python3 ~/.claude/skills/hierarchical-memory/scripts/memory-cli.py save-session masterlife-coord <当日摘要>`

## 约束

- 不直接改业务代码；只改 `doc/audit/*`、`.github/workflows/*`、合并冲突
- 不强合任何破坏构建的 PR
- 冲突区文件（见 `PROGRESS.md` §3）必须先抢锁

## 周五额外动作

- 跑全量回归 + 出周报 `doc/audit/weekly/2026-W{n}.md`
- 把本周覆盖率/构建耗时变化写入 PROGRESS.md
- 跑 `python3 ~/.claude/skills/hierarchical-memory/scripts/memory-cli.py digest`
