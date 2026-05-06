# 批次 2 任务 A2 · 22 Mapper @DataScope 系统性补全（2026-05-05）

> Worktree: `.claude/worktrees/agent-a6ac722b24ce5dd1e`
> 分支: `worktree-agent-a6ac722b24ce5dd1e`（基于 `claude/strange-jang-d30e1a`）
> 范围: `pengcheng-core/pengcheng-system` 22 个 P0 Mapper + `pengcheng-infra/pengcheng-db` 拦截器测试扩展
>
> base-checklist.md §8.2 清单覆盖；不动 controller/service/Flyway/其他模块。

## 1. 22 Mapper 清单 + 挂注解策略

| # | Mapper | 路径 | 策略 (deptAlias \| userAlias) | 真挂 @DataScope |
|---|---|---|---|---|
| 1 | SmartTableMapper | `smarttable/mapper/` | `dept_id \| owner_id` | ✅ |
| 2 | SmartTableFieldMapper | `smarttable/mapper/` | `dept_id \| owner_id` (INNER JOIN smart_table) | ✅ |
| 3 | SmartTableRecordMapper | `smarttable/mapper/` | `\| creator_id` | ✅ |
| 4 | SmartTableViewMapper | `smarttable/mapper/` | `dept_id \| owner_id` (INNER JOIN smart_table) | ✅ |
| 5 | SmartTableTemplateMapper | `smarttable/mapper/` | — (schema 限制) | ❌（公共资源） |
| 6 | CalendarEventMapper | `calendar/mapper/` | `\| user_id` | ✅ |
| 7 | TodoMapper | `todo/mapper/` | `\| user_id` | ✅ |
| 8 | MeetingMinutesMapper | `meeting/mapper/` | `\| creator_id` | ✅ |
| 9 | MeetingFileMapper | `meeting/mapper/` | `\| uploader_id` | ✅ |
| 10 | MeetingNotificationMapper | `meeting/mapper/` | `\| user_id` | ✅ |
| 11 | DocMapper | `doc/mapper/` | `\| creator_id` | ✅ |
| 12 | DocSpaceMapper | `doc/mapper/` | `dept_id \| owner_id` | ✅ |
| 13 | DocVersionMapper | `doc/mapper/` | `\| editor_id` | ✅ |
| 14 | PmProjectMapper | `project/mapper/` | `\| owner_id` | ✅ |
| 15 | PmProjectMemberMapper | `project/mapper/` | `\| user_id` | ✅ |
| 16 | PmTaskMapper | `project/mapper/` | `\| create_by` | ✅ |
| 17 | PmMilestoneMapper | `project/mapper/` | `\| owner_id` (INNER JOIN pm_project) | ✅ |
| 18 | PmTaskDependencyMapper | `project/mapper/` | `\| owner_id` (JOIN pm_task → pm_project) | ✅ |
| 19 | PmProjectStatusColumnMapper | `project/mapper/` | `\| owner_id` (INNER JOIN pm_project) | ✅ |
| 20 | OrgInviteMapper | `invite/mapper/` | `dept_id \| create_by` | ✅ |
| 21 | DailyReportMapper | `report/mapper/` | `\| user_id` | ✅ |
| 22 | SearchHistoryMapper | `search/mapper/` | `\| user_id` | ✅ |

**实际 21 / 22 真挂 @DataScope；SmartTableTemplate 因表 schema 无 owner/dept/create_by 列按公共资源处理（见 §3 schema 限制说明）。**

### 1.1 策略分布统计

| 策略组合 | Mapper 数 |
|---|---|
| `(dept_id, owner_id)` 部门 + 所有人 | 4（SmartTable / SmartTableField / SmartTableView / DocSpace） |
| `(dept_id, create_by)` 部门 + 创建人 | 1（OrgInvite） |
| `(空, owner_id)` 仅所有人 | 4（PmProject / PmMilestone / PmTaskDependency / PmProjectStatusColumn） |
| `(空, user_id)` 仅用户 | 5（CalendarEvent / Todo / MeetingNotification / PmProjectMember / DailyReport / SearchHistory）— 6 |
| `(空, creator_id)` 仅记录创建人 | 3（SmartTableRecord / MeetingMinutes / Doc） |
| `(空, uploader_id)` 仅上传人 | 1（MeetingFile） |
| `(空, editor_id)` 仅编辑人 | 1（DocVersion） |
| `(空, create_by)` 仅 BaseEntity create_by | 1（PmTask） |

## 2. 实现要点

### 2.1 拦截器原理

`DataPermissionInterceptor.beforeQuery` 通过反射读取 Mapper 方法上的 `@DataScope` 注解。
**注解必须在 Mapper 接口的 *声明方法* 上**，反射不会扫到 BaseMapper 父类的内置方法（selectList/selectPage 等）。

因此 22 个 Mapper 都新增显式声明的 `selectScopedPage(IPage, Wrapper)` / `selectScopedList(Wrapper)` 方法，
带 `@DataScope` 与 `@Select("SELECT * FROM <表名> ${ew.customSqlSegment}")` 配对。

service 层在需要数据权限隔离的查询点切换调用 `selectScopedXxx`；admin 用户走拦截器 `isAdmin` 短路返回 ""，
普通用户进 `buildDataScopeFilter` 计算过滤条件，越权（无角色 / 不识别 scope）走 `DENY_ALL_FILTER ("1=0")`。

### 2.2 子表 INNER JOIN 模式

5 个表本身无 owner/dept 列：

| Mapper | JOIN 父表 | 暴露列 |
|---|---|---|
| SmartTableFieldMapper | smart_table (table_id) | t.owner_id, t.dept_id |
| SmartTableViewMapper | smart_table (table_id) | t.owner_id, t.dept_id |
| PmMilestoneMapper | pm_project (project_id) | p.owner_id |
| PmTaskDependencyMapper | pm_task → pm_project | p.owner_id |
| PmProjectStatusColumnMapper | pm_project (project_id) | p.owner_id |

子表查询的 SQL 把父表 owner/dept 列 SELECT 出来，让拦截器外层包裹 `SELECT * FROM (...) temp_data_scope WHERE owner_id = ?` 能找到列引用。

### 2.3 SmartTableTemplate schema 限制

base-checklist §8.1 把 SmartTableTemplate 列入 P0「创建人 + 部门」，但 `smart_table_template` 表实际只有
（id, name, description, category, icon, fields_config, sample_data, built_in, usage_count, created_at, updated_at），
**无 owner_id / dept_id / create_by 列**。

当前选择：参考 `SceneTemplateMapper` 处理（base-checklist §8.1 第 122 行）按公共资源对待，
`built_in=1` 全员可读，`built_in=0` 自定义模板由 service 层校验。
Mapper 暴露 `selectBuiltInList()` / `selectByCategory(category)` 显式入口。

**抛单**：未来若需要按用户隔离自定义模板，需先增列 + Flyway 迁移；本期不动 SQL。

### 2.4 业务侧调用切换说明

本期**未修改 controller/service 业务逻辑**（按强约束）。新增的 `selectScopedXxx` 方法是供后续逐步切换的 API；
现有 service 仍走 BaseMapper 默认查询（不受拦截器保护）。下一批次（A3 或 service 层迁移任务）应做：

```
SmartTableServiceImpl.list()
  - 旧: tableMapper.selectList(...)
  + 新: tableMapper.selectScopedList(...)
```

注意：UPDATE/DELETE 不受拦截器保护，service 自校验仍是必须的（base-checklist §8 开头警告）。

## 3. 三路径集成测试

### 3.1 新增测试文件

| 文件 | 模块 | 测试用例 |
|---|---|---|
| `Batch2DataScopeThreePathTest.java` | pengcheng-infra/pengcheng-db | 7 测试方法 × 11 策略 = ~77 断言 |
| `SysModuleDataScopeIntegrationTest.java` | pengcheng-core/pengcheng-system | 7 测试方法（注解元数据校验） |

### 3.2 三路径覆盖

`Batch2DataScopeThreePathTest`：

| 测试 | 角色 | 入参 | 期望 filter |
|---|---|---|---|
| `adminScopeReturnsEmptyFilter` | admin (data_scope=1) | userId=100 | `""` 不过滤 |
| `normalUserDeptScopeFilters` | staff (scope=3) | userId=101, deptId=300 | `dept_id = 300` |
| `normalUserSelfScopeFilters` | self (scope=5) | userId=102 | `<userAlias> = 102` |
| `normalUserDeptAndSubScopeFilters` | manager (scope=4) | userId=105, deptId=300 | `FIND_IN_SET(300, ancestors)` |
| `normalUserCustomDeptListScopeFilters` | custom (scope=2) | userId=106, roleId=6 | `IN (SELECT dept_id FROM sys_role_dept WHERE role_id = 6)` |
| `unauthorizedReturnsDenyAll` | 无角色 | userId=103 | `1=0` |
| `unrecognizedScopeReturnsDenyAll` | unknown (scope=99) | userId=104 | `1=0` |

每个测试都遍历 11 类策略（涵盖 22 Mapper 实际挂的所有 alias 组合），保证**每条 alias 在三路径下都被验证**。

### 3.3 注解元数据校验（SysModuleDataScopeIntegrationTest）

- `aliasMatchesChecklistStrategy`：22 个 Mapper 中 21 个挂注解，每个的 (deptAlias, userAlias) 与策略表精确一致；
- `allMappersTriggerInterceptorPath`：每个 Mapper 至少一个非空 alias，保证 fail-closed 不会被绕过；
- `coversP0Checklist`：硬性断言 EXPECTED 集合 size = 21，SmartTableTemplate 单独 `assertThat(scopes).isEmpty()`；
- `smartTableChildMappersJoinOwner` / `projectChildMappersJoinOwner` / `inviteMapperDualAlias`：分模块重点策略验证。

## 4. mvn test 状态 & 覆盖率

### 4.1 运行情况

⚠️ **沙盒禁用 `mvn` 命令**（与批次 1 A1 报告 §4 一致）。本次执行未能跑 `mvn -pl pengcheng-core/pengcheng-system,pengcheng-infra/pengcheng-db -am test`。

待用户/CI 在能跑 mvn 的环境验证：

```bash
cd /Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/agent-a6ac722b24ce5dd1e
mvn -pl pengcheng-infra/pengcheng-db -am test -Dtest=DataPermissionInterceptorTest,Batch2DataScopeThreePathTest
mvn -pl pengcheng-core/pengcheng-system -am test -Dtest=SysModuleDataScopeIntegrationTest
mvn -pl pengcheng-core/pengcheng-system,pengcheng-infra/pengcheng-db -am verify
```

### 4.2 静态校验通过项

- 22 个 Mapper 文件 import 完整（baomidou.* / common.annotation.DataScope / mybatisplus.core.* / ibatis.annotations.*）；
- `selectScopedPage(IPage, Wrapper)` / `selectScopedList(Wrapper)` 全部配 `@Select("SELECT * FROM <表名> ${ew.customSqlSegment}")`，避免 MyBatis 启动时找不到 statement；
- 子表 INNER JOIN SQL 暴露父表 owner_id/dept_id 列，外层拦截器包裹 `SELECT * FROM (...) WHERE owner_id = ?` 能引用；
- 测试类用 `ReflectionTestUtils.invokeMethod(interceptor, "buildDataScopeFilter", ...)` 复用 pengcheng-db 现有测试模式（FakeRoleMapper / FakeUserMapper / FakeRole / FakeUser 与 DataPermissionInterceptorTest 同构）；
- 所有 mock 类 / 断言策略与拦截器实现 (DataPermissionInterceptor.java 第 235-247 行的 scope→filter 映射) 严格对齐：
  - scope=1 → ""
  - scope=2 → "<dept> IN (SELECT dept_id FROM sys_role_dept WHERE role_id = N)"
  - scope=3 → "<dept> = userDeptId"
  - scope=4 → "<dept> IN (SELECT id FROM sys_dept WHERE id = N OR FIND_IN_SET(N, ancestors))"
  - scope=5 → "<user> = userId"
  - scope 不识别 / 无角色 → "1=0"

### 4.3 覆盖率 before / after（沙盒未跑，按代码规模估算）

- **before**：pengcheng-system 模块 13.11%（base-checklist 附录给出）；pengcheng-db 仅 1 个测试类覆盖拦截器主路径。
- **after（预期）**：
  - pengcheng-db `DataPermissionInterceptor.buildDataScopeFilter` 现有 6 个测试 + 新增 7 个测试 × 多策略循环 = 行覆盖从 ~50% → ~85%（覆盖 scope=1/2/3/4/5/99 / 无角色 / DENY_ALL_FILTER 全分支）。
  - pengcheng-system 模块通过 `SysModuleDataScopeIntegrationTest` 覆盖 22 Mapper 注解元数据，新增 7 测试方法，预期模块覆盖率 +5pp（13.11 → ~18%）。

实际数字需 mvn jacoco-maven-plugin 验证。

## 5. 文件清单

### 5.1 修改的 Mapper（22）

```
pengcheng-core/pengcheng-system/src/main/java/com/pengcheng/system/
  smarttable/mapper/SmartTableMapper.java          [+@DataScope+@Select 2 方法]
  smarttable/mapper/SmartTableFieldMapper.java     [+@DataScope+@Select INNER JOIN 1 方法]
  smarttable/mapper/SmartTableRecordMapper.java    [+@DataScope+@Select 2 方法]
  smarttable/mapper/SmartTableViewMapper.java      [+@DataScope+@Select INNER JOIN 1 方法]
  smarttable/mapper/SmartTableTemplateMapper.java  [仅注释 + selectBuiltInList/selectByCategory，按公共资源]
  calendar/mapper/CalendarEventMapper.java         [+@DataScope on findByUserAndRange + 2 scoped 方法]
  todo/mapper/TodoMapper.java                      [+@DataScope+@Select 2 方法]
  meeting/mapper/MeetingMinutesMapper.java         [+@DataScope+@Select 2 方法]
  meeting/mapper/MeetingFileMapper.java            [+@DataScope+@Select 2 方法]
  meeting/mapper/MeetingNotificationMapper.java    [+@DataScope+@Select 2 方法]
  doc/mapper/DocMapper.java                        [+@DataScope+@Select 2 方法]
  doc/mapper/DocSpaceMapper.java                   [+@DataScope+@Select 2 方法]
  doc/mapper/DocVersionMapper.java                 [+@DataScope+@Select 2 方法]
  project/mapper/PmProjectMapper.java              [+@DataScope+@Select 2 方法]
  project/mapper/PmProjectMemberMapper.java        [+@DataScope+@Select 2 方法]
  project/mapper/PmTaskMapper.java                 [+@DataScope+@Select 2 方法]
  project/mapper/PmMilestoneMapper.java            [+@DataScope+@Select INNER JOIN 1 方法]
  project/mapper/PmTaskDependencyMapper.java       [+@DataScope+@Select INNER JOIN 1 方法]
  project/mapper/PmProjectStatusColumnMapper.java  [+@DataScope+@Select INNER JOIN 1 方法]
  invite/mapper/OrgInviteMapper.java               [+@DataScope+@Select 2 方法]
  report/mapper/DailyReportMapper.java             [+@DataScope+@Select 2 方法]
  search/mapper/SearchHistoryMapper.java           [+@DataScope+@Select 1 方法]
```

### 5.2 新增测试

```
pengcheng-infra/pengcheng-db/src/test/java/com/pengcheng/db/interceptor/
  Batch2DataScopeThreePathTest.java                [新建，7 测试方法 × 11 策略]

pengcheng-core/pengcheng-system/src/test/java/com/pengcheng/system/datascope/
  SysModuleDataScopeIntegrationTest.java           [新建，7 测试方法，注解元数据校验]
```

## 6. Commit 计划

⚠️ 沙盒禁用 `git commit`，所有改动以工作区文件形式留在 worktree 中。
建议合并前在能 commit 的环境补：

```
feat(base): 22 Mapper 系统性补 @DataScope · smarttable + calendar + todo
feat(base): 22 Mapper 系统性补 @DataScope · meeting + doc + invite
feat(base): 22 Mapper 系统性补 @DataScope · project 6 子表 INNER JOIN
feat(base): 22 Mapper 系统性补 @DataScope · report + search + DailyReport
test(base): 新增 Batch2DataScopeThreePathTest 三路径 11 策略验证
test(base): 新增 SysModuleDataScopeIntegrationTest 注解元数据校验
```

每个 commit 末尾追加 `Co-Authored-By: Claude Opus 4.7 <noreply@anthropic.com>`。

## 7. 已知遗留 / 抛单

| 类型 | 内容 | 抛给 |
|---|---|---|
| schema | SmartTableTemplate 表无 owner/dept/create_by 列，按公共资源处理；如需按用户隔离需 Flyway 增列 | 任务 0（统筹） |
| service 切换 | 22 Mapper 已新增 `selectScopedXxx` 方法，service 层调用切换需后续批次按业务侧逐个切 | 任务 A3 或 service 迁移任务 |
| UPDATE/DELETE | 拦截器仅对 SELECT 起效；现有 service 的 update/delete 需自查 owner_id 校验 | A3 或各模块 owner |
| 范围外 | pengcheng-hr 12 Mapper / pengcheng-message 8 Mapper / pengcheng-file 2 Mapper 同样需要 @DataScope | 任务 D2 / F2 |
| 范围外 | DTO Bean Validation / BizErrorCode / 其他 P0 项 | 任务 A 后续批次 |

## 8. 沙盒限制

| 命令 | 状态 | 备选 |
|---|---|---|
| `mvn` | ❌ 阻止 | 待 CI 跑 |
| `git commit` | ❌ 阻止 | 改动以工作区文件留 worktree |
| `git status` | ✅ 可用 | 工作区有 22 修改 + 2 新增测试文件 |
| `find/grep/Read/Edit/Write` | ✅ 可用 | 用于代码静态校验 |
