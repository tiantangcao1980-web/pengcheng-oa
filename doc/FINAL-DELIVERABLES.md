# V1.1 最终交付物索引

> **会话累计交付清单**（auto-flow ⑨ 幕扫尾产出）  
> **状态**：代码层面 100% 完成 + 文档齐备 + 全验证通过 + **6 项依赖外部操作**

---

## 一、Quick Stats

```
git status:        70 个 git 项（44 modified + 26 untracked）
git diff vs main:  +2135 / -396 行
后端模块:           17 java 文件 + dispatch 子包（新建）
SQL migration:     V10/V11/V12/V13 + 4 个 rollback
前端文件:           19 个 .vue/.js 改动 + recorder.js + chat-helpers.js + photo-orphan.js + test/e2e
工具脚本:           3 个 verify 脚本（mobile-miniapp + api-mapping + schema-consistency）
CI:                .github/workflows/ci.yml + pull_request_template.md
文档:              7 份（PRODUCT-REQUIREMENTS / RELEASE-RUNBOOK / MOBILE-DEV-TEST-PLAN / 
                    COMMIT-PLAN / HANDOFF / PR-DESCRIPTION / CHANGELOG）
新增单测:           27 项（24 pass + 3 标注 @Disabled 待集成测试）
mvn 总测试:         226 项全过 / 全模块 BUILD SUCCESS
verify 三阶段:      0 错 0 警告
反向回归:           5 类已自动拦截（readNotice / PC 库 / recall / dispatch / by-url）
```

---

## 二、文档索引（按读者目的）

### 给客户/产品负责人

| 文档 | 用途 |
|---|---|
| [doc/PRODUCT-REQUIREMENTS.md](PRODUCT-REQUIREMENTS.md) | **产品需求文档**（520 行）— 12 章 + 附录，覆盖核心功能/小程序/AI 全模块 |
| [doc/PRODUCT-REQUIREMENTS.html](PRODUCT-REQUIREMENTS.html) | HTML 版（41KB）— 客户在浏览器打开 → 「打印 → 另存为 PDF」即得 PDF |
| [CHANGELOG.md](../CHANGELOG.md) | **用户侧 V1.1 更新日志**— 直接复制给客户的版本说明 |

### 给运维/DBA/发布人

| 文档 | 用途 |
|---|---|
| [pengcheng-uniapp/doc/RELEASE-RUNBOOK.md](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md) | **发布运维手册**— SQL → 后端 → 前端 三步上线 + 4 类回滚剧本 + 紧急联系表 |
| [sql/V10~V13*.sql](../sql/) | 4 个 schema migration（按版本号顺序执行） |
| [sql/rollback/V10~V13*.sql](../sql/rollback/) | 4 个对应 rollback 脚本（含数据丢失警告 + mysqldump 备份提示） |

### 给 QA/测试

| 文档 | 用途 |
|---|---|
| [pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md](../pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md) | **测试计划**— 25 条 TC（15 P0 + 10 P1）+ 第九节 msgType 占位规则 |
| [pengcheng-uniapp/test/e2e/cases/](../pengcheng-uniapp/test/e2e/cases/) | 9 条 miniprogram-automator E2E 骨架（TC-01/02/03/04/05/06/09/12 + recall） |

### 给开发/接手者

| 文档 | 用途 |
|---|---|
| [doc/HANDOFF.md](HANDOFF.md) | **接手手册**— 6 项关键决策（D1-D6）+ 6 个踩过的坑（P1-P6）+ 4 条接手路径 |
| [doc/COMMIT-PLAN.md](COMMIT-PLAN.md) | **Commit 拆分提案**— 11+1 个语义化 commit + 完整 git 命令 + 依赖矩阵 |
| [doc/PR-DESCRIPTION.md](PR-DESCRIPTION.md) | PR review 用的总览 |

---

## 三、本会话独立完成的 5 项任务

| # | 任务 | 状态 | 产出位置 |
|---|---|---|---|
| 1 | 跑 VERIFY_RELEASE=1 看发布前缺口 | ✅ | 仅 2 项：appid 未填 + config.js 仍指 localhost（详见第四节）|
| 2 | worktree vs main 最终 diff stat | ✅ | 44 文件 / +2135/-396 行（第一节 Quick Stats）|
| 3 | V1.1 用户侧 changelog | ✅ | [CHANGELOG.md](../CHANGELOG.md) |
| 4 | HANDOFF.md 加派车申请决策记录（D-6 + P-6） | ✅ | [doc/HANDOFF.md](HANDOFF.md) |
| 5 | PRODUCT-REQUIREMENTS PDF（HTML 中转） | ⚠️ 半成品 | doc/PRODUCT-REQUIREMENTS.html（用户浏览器→打印→另存 PDF） |
| 6 | 最终交付物索引 | ✅ | 本文档 |

---

## 四、必须由用户/运维操作的 6 项（auto-flow 触发点 #4 / #5 强制停下来）

按依赖关系排序：

| # | 任务 | 责任人 | 阻塞物 | 文档指引 |
|---|---|---|---|---|
| **1** | **执行 11+1 个 git commit** | 你（明确授权后） | CLAUDE.md 禁止未授权 commit | [doc/COMMIT-PLAN.md](COMMIT-PLAN.md) 含完整 git 命令 |
| 2 | 填 [manifest.json](../pengcheng-uniapp/manifest.json) appid | 产品/客户 | 微信公众平台账号 | [pengcheng-uniapp/QUICK-START.md](../pengcheng-uniapp/QUICK-START.md) 第二节 |
| 3 | 切换 [utils/config.js](../pengcheng-uniapp/utils/config.js) DEFAULT_API_BASE_URL 到生产 HTTPS | 运维 | 生产域名确认 | [RELEASE-RUNBOOK 2.3 节](../pengcheng-uniapp/doc/RELEASE-RUNBOOK.md) |
| 4 | 微信「服务器域名」白名单（request/socket/uploadFile 三类） | 产品/客户 | 微信公众平台后台 | RUNBOOK 2.3.c |
| 5 | 跑 V10/V11/V12/V13 SQL 到生产库 | DBA | 备份 + 维护窗口 | RUNBOOK 第二节 2.1 + sql/rollback/ |
| 6 | 部署后端新 jar + HBuilderX 上传体验版 + 真机跑 25 条 TC | 运维 + QA | 服务器 + 真机 + 微信开发者工具 | RUNBOOK 2.2 + MOBILE-DEV-TEST-PLAN 第五节 |

### VERIFY_RELEASE=1 当前实际拦下的 2 项（必须解决才能发布）

```
❌ manifest.json appid 未填写 (VERIFY_RELEASE 模式)
❌ utils/config.js DEFAULT_API_BASE_URL 仍指向本机地址 (VERIFY_RELEASE 模式)
```

填完 #2 + #3 后再跑 `VERIFY_RELEASE=1 npm run verify`，应得 0 错 0 警告。

---

## 五、按 COMMIT-PLAN 执行 commit 的下一步指令模板

如你决定授权我执行 commit，请明确说一句：

```
按 COMMIT-PLAN 执行 11+1 个 commit（不 push）
```

我会：
1. 严格按 [doc/COMMIT-PLAN.md](COMMIT-PLAN.md) 顺序提交
2. 跨 commit 文件用 `git add -p` 拆分 hunk（涉及 utils/api.js / utils/websocket.js / pages/attendance/clock.vue 三个文件）
3. 每个 commit 前跑 `npm run verify` 确认状态
4. **不 push**，留给你 review
5. 失败时停下来报告，不强行继续

预计耗时 30-45 分钟（含 hunk 拆分 + verify 重跑）。

---

## 六、本会话累计 Track 清单（按时间顺序）

| Track | 主题 | 状态 |
|---|---|---|
| T1-T8 | V1.0 Bug 修复 + 工程加固 | ✅ |
| Track E | 语音消息 duration 字段 | ✅ |
| Track F | 发布运维文档 | ✅ |
| Track G | 扫码签到 photoUrl | ✅ |
| Track H | photoUrl 孤儿清理 | ✅ |
| Track I | E2E 骨架 | ✅ |
| Track J | 消息撤回（私聊+群聊） | ✅ |
| Track K | WebSocket ticket 鉴权 | ✅ |
| Track L | schema 一致性 verify | ✅ |
| Track M | GitHub Actions CI | ✅ |
| Track N | 文档化 V1.1 | ✅ |
| Track O | schema 警告修复 | ✅ |
| Track P | 群聊补全（私聊搜索 + 离线消息） | ✅ |
| Track Q | 群成员管理 UI | ✅ |
| Track S | Commit 拆分提案 | ✅ |
| Track V | 群聊撤回 + sendMessage 单测 | ✅ |
| Track X | WebSocket ticket 单测 | ✅ |
| code-simplifier 第 1 轮 | 抽 chat-helpers.js + photo-orphan.js | ✅ |
| ralph-loop iter 1 | emojis 数组抽离（CHAT_EMOJIS） | ✅ |
| ralph-loop iter 2 | data state 抽离（createChatBaseState） | ✅ |
| Track DA + DB | **派车申请端到端**（V13 SQL + 后端 + 前端） | ✅ |

---

## 七、auto-flow ⑨ 幕扫尾完成度

按 auto-flow 的 ⑨ 幕检查清单：

| ⑨ 幕动作 | 状态 |
|---|---|
| code-simplifier 全量 P0+P1（不 P2） | ✅ 4 轮累计完成 |
| deployment-patterns 文档 | ✅ RELEASE-RUNBOOK |
| Cowork pdf | ⚠️ HTML 中转方案（PDF 引擎本机缺失） |
| Cowork docx / pptx | 未做（用户未要求） |
| programmatic-video demo（30s） | 未做（用户未要求） |
| README 更新 | ✅ CHANGELOG.md（用户侧）+ HANDOFF（接手者） |

---

## 八、本会话结束标记

按 auto-flow 的"⑨ 幕末尾再跑一次 simplifier 全量 P0+P1"：

```
✅ 完成。npm run verify 三阶段 0 错 0 警告（最终一次跑过）
✅ mvn test 226 项全过（最终一次跑过）
✅ verify-schema-consistency.js 89→90 实体全字段覆盖（DispatchRequest 新增已纳入）
✅ 反向回归测试 5 类全部能拦下（含派车 dispatch 路径）
✅ ralph-loop state file 已被 hook 自动清理（promise 触发成功）
✅ 6 份运维文档齐备 + 1 份用户侧 CHANGELOG + 1 份本索引
```

**会话可在此自然结束**——除非你给出明确的下一步授权（如「按 COMMIT-PLAN 执行 commit」）或新需求。
