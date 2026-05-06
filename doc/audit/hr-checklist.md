# 任务 D · HR 与绩效 — 阶段 1 诊断清单

> 日期：2026-05-04
> 分支：`audit/D-hr`
> 范围：`pengcheng-core/pengcheng-hr/**` + `pengcheng-api/.../controller/hr/**`
> 状态：仅诊断，未改业务代码

---

## 0. 路径勘误（与 prompt/PROGRESS 不一致，需统筹同步）

| prompt 描述 | 实际现状 |
|---|---|
| 「考勤打卡时间硬编码 9:00/18:00 在 realty/attendance」 | 实际在 [`pengcheng-core/pengcheng-hr/.../attendance/service/impl/AttendanceServiceImpl.java`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/service/impl/AttendanceServiceImpl.java) 第 42-43 行；按 `HR-AND-PERFORMANCE-DESIGN.md` §1.1 假勤已迁入 `hr.attendance` 包，归属本任务 D，**不再是 realty 子任务**。班次表设计仍可与任务 B 的销售考勤报表数据消费方协调。 |
| 「pengcheng-ui/src/views/realty/attendance」 | 前端目录确实仍叫 `realty/attendance`（路径未跟着后端迁移），属任务 G 命名同步，不影响本任务后端。 |

---

## 1. hr_employee_profile / hr_employee_change（入职/离职/调岗/调薪）

### 1.1 业务完整性

- [x] 表结构覆盖 PRD 字段：`hr_employee_profile`（10 字段）、`hr_employee_change`（前后部门/岗位+原因+附件+状态）— 见 [V22__hr_and_performance.sql](../../pengcheng-starter/src/main/resources/db/migration/V22__hr_and_performance.sql)。
- [x] 异动类型常量齐全：`TYPE_JOIN/LEAVE/TRANSFER/SALARY/OTHER` — 见 [`EmployeeChange.java`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/employee/entity/EmployeeChange.java)。
- [ ] **缺**：调薪类型缺薪资字段（before_salary / after_salary / currency），当前调薪只能写到 `reason` — **P1 补字段**。
- [ ] **缺**：异动审批联动字段（`approval_id` 关联 `pengcheng-realty/.../approval`），目前 `setEffective` 直接生效，没有审批前置 — **P1 接审批流**。

### 1.2 状态机校验

- [x] 状态常量定义：`STATUS_DRAFT(1)` / `STATUS_EFFECTIVE(2)`。
- [ ] **缺**：[`EmployeeChangeServiceImpl.setEffective`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/employee/service/impl/EmployeeChangeServiceImpl.java#L50) 只判 `已生效则 return`，**未禁止**任何来源状态向 `DRAFT` 反向 / 跳过审批；缺 `STATUS_REJECTED / CANCELLED`，无法表达「已驳回 / 已撤销」。**P1：补完整状态机 + 单测**。
- [ ] **缺**：调岗异动生效时只设 `is_quit`（仅离职分支），**未同步** `sys_user_post.post_id` / `sys_user.dept_id`，after_dept_id / after_post_id 实际写库后无人消费 — **P0 补调岗生效逻辑**。
- [ ] **缺**：入职 (TYPE_JOIN) 生效时未做 `sys_user.is_quit=0` 复位也未触发 `hr_employee_profile.join_date` 自动同步 — **P1**。
- [ ] **缺**：离职生效后没有反向校验（如已离职再次离职、未来日期生效），事务保护范围只覆盖单表 — **P1 补幂等 + 日期校验**。

---

## 2. hr_kpi_* 表

### 2.1 考核周期 `hr_kpi_period`

- [x] 字段齐：年/季/月/起止日期 + 状态 + 周期类型 — V22。
- [ ] **缺**：周期重叠校验（同 year+month 创建多条），[`KpiPeriodServiceImpl.create`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/performance/service/impl/KpiPeriodServiceImpl.java#L34) 只校验非空，没查重 — **P1**。
- [ ] **缺**：状态机：`未开始(1) → 考核中(2) → 已结束(3)` 仅靠手动改字段，没有 `start/finish/cancel` 服务方法，也没有「已结束后再次写 score 应拒绝」校验 — **P1**。

### 2.2 KPI 指标模板 `hr_kpi_template`

- [x] 字段齐：name/code/category/weight/data_source/formula/sort_order/status — V22。
- [x] 预置 4 条模板（签约套数/金额/出勤率/质量综合分）— V22 第 118-122 行。
- [ ] **缺**：`weight` 单字段是模板级 0-100，但**没有任何「同一周期同 category 权重合计 = 100」的校验**，[`KpiTemplateServiceImpl.create/update`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/performance/service/impl/KpiTemplateServiceImpl.java#L44) 完全开放写入 — **P1：补 `validateWeightSum(periodId, category)`**。
- [ ] **缺**：`code` 唯一约束只在 DB 级（UNIQUE KEY uk_code），Service 层未做友好提示 — **P2**。

### 2.3 考核记录 `hr_kpi_score`

- [x] 唯一索引 `(period_id, user_id, template_id)` 防重 — V22。
- [x] [`KpiScoreServiceImpl.saveOrUpdate`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/performance/service/impl/KpiScoreServiceImpl.java#L42) 对 `weighted_score = score * weight / 100` 做了 HALF_UP 处理。
- [ ] **缺**：`saveBatch` 未做事务回滚保护（已加 `@Transactional` 但 Service 层已存在调度异常时部分写入风险）— **P1**。
- [ ] **缺**：周期已 `STATUS_ENDED(3)` 时禁止写 score 的前置校验 — **P1**。

---

## 3. 360 绩效权重配置（√ 已实现，但要前端配合）

| 维度 | 现状 |
|---|---|
| 后端校验合计=1 | ✅ [`KpiReview360Service.updateWeightConfig`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/performance/service/KpiReview360Service.java#L341) 已校验 `Math.abs(sum - 1.0) > 0.001` 抛异常 |
| 配置持久化 | ✅ 通过 `sys_config_group(group_code='kpi360Config')` JSON 存储；V33 已初始化默认 0.1/0.4/0.3/0.2 |
| 默认回退 | ✅ 解析失败回退默认权重，记录 error 日志 |
| **缺** 评分维度可配置性 | ❌ 当前 4 维度（self/manager/peer/subordinate）**写死**在常量 `REVIEW_TYPE_*` + DTO 字段；不能配置「跳过下级评」「加客户评 / 跨部门评」等扩展维度 — **P2 重构为维度表 `hr_kpi_review_dimension`** |
| **缺** 单测 | ⚠ 仅 [`KpiReview360ServiceTest`](../../pengcheng-core/pengcheng-hr/src/test/java/com/pengcheng/hr/performance/service/KpiReview360ServiceTest.java) 覆盖 createReviewTasks，**没有 `Kpi360WeightValidationTest`** 验证合计 != 1 拒绝路径 — **P0 阶段 3 必补** |
| **缺** 前端 UI | ❌ 配置页全部缺，前端调不到 `/admin/hr/kpi/review/360/config` — **抛 spawn_task 给任务 G** |

---

## 4. 考勤 Excel 导入（WP-S6-D-1）— 缺

- ❌ 全仓 `grep -r "EasyExcel"` 命中 0 处；`pom.xml` 无 `easyexcel` 依赖。
- ❌ `AttendanceController` 无 `@PostMapping("/import")` 类端点。
- ❌ 无 `AttendanceImportService` / `AttendanceImportListener` / 失败行 DTO。
- **设计要点（阶段 2 P0）**：
  1. 引入 `com.alibaba:easyexcel:3.3.x`（或 `fastexcel` 替代）。
  2. 模板字段：工号、姓名、日期、上班时间、下班时间、备注；以工号反查 `sys_user.id` + `hr_employee_profile.employee_no`。
  3. `AttendanceImportListener` 收集失败行（行号 + 原始数据 + 错误码），返回 `ImportResultVO{ totalRows, successRows, failedRows: List<RowError> }`。
  4. 单测：`AttendanceImportServiceTest` 覆盖：成功 / 部分失败 / 全失败 / 重复行（period+user 唯一冲突）/ 字段越界（时间格式错误）。
  5. 大文件流式读取，`@Async` + 任务表跟踪进度（可选 V4）。

---

## 5. 月度考勤报表导出（WP-S6-D-2）— 缺

- ❌ 当前 [`AttendanceController.monthlySummary`](../../pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/hr/AttendanceController.java#L53) 只返回单人 JSON，无 Excel 导出。
- ❌ 无 `/admin/attendance/monthly/export` 端点。
- **设计要点（阶段 2 P0）**：
  1. 新端点 `GET /admin/attendance/monthly/export?year=&month=&deptId=`，返回 `application/vnd.openxmlformats`。
  2. 列：工号、姓名、部门、应出勤、实出勤、迟到次数、早退次数、请假天数、加班小时、备注。
  3. 数据源：`AttendanceServiceImpl.getMonthlySummary` 批量化（当前是单 user 循环，对部门级会 N 次查询，**需要新增 `listMonthlySummary(deptId, year, month)`**）。
  4. 联动 `@DataScope`：导出受当前用户部门权限约束（见第 8 节）。
  5. 联动 `hr_shift`（见第 9 节），「应出勤」需要按班次 + 节假日表计算。

---

## 6. 考勤异常批量更正（WP-S6-D-3）— 缺

- ❌ 无批量更正端点；当前只能单条 `clockIn/clockOut` 创建/覆盖。
- ❌ 无更正审计字段：`AttendanceRecord` 表缺 `correction_reason`、`corrected_by`、`corrected_time`，无法满足合规追溯。
- **设计要点（阶段 2 P1）**：
  1. 新增 DDL：`ALTER TABLE hr_attendance_record ADD COLUMN correction_reason VARCHAR(500), corrected_by BIGINT, corrected_time DATETIME;`（新 Flyway V43）。
  2. 端点 `POST /admin/attendance/correct/batch`，body：`List<{ recordId, newClockInTime?, newClockOutTime?, newStatus?, reason }>`。
  3. 强制要求 `reason` 非空，写入 `correction_reason`+`corrected_by=当前用户`。
  4. 权限：`hr:attendance:correct`，**仅 HR 主管可用**；事务回滚整批失败。
  5. 联动审批：单条更正可走「补卡审批」(已存在 `CompensateRequest`)；批量更正建议要求二级审批后由系统应用。
  6. 单测覆盖：原始迟到→正常 / 状态保持一致只改时间 / 关联请假冲突拒绝 / 越权用户拒绝。

---

## 7. 绩效结果批量导出（WP-S6-D-5）— 缺

- ❌ 无 `/admin/hr/kpi/scores/export` 端点。
- ❌ `KpiScoreService` 无 `listByPeriod(periodId)` 全量查询方法（当前只有 `listByPeriodAndUser` 单人）。
- **设计要点（阶段 2 P2）**：
  1. 新增 Service：`exportPeriodScores(periodId, deptId?)` 返回扁平结构 `List<KpiScoreExportRow{periodName, userName, dept, templateName, target, actual, score, weighted, comment}>`。
  2. 联动 360：可选合并列「自评/上级/同事/下级/最终分/等级」从 `KpiReview360ResultVO` 读取。
  3. 端点：`GET /admin/hr/kpi/scores/export?periodId=&deptId=`，权限 `hr:kpi:export`。
  4. `@DataScope` 限定按 dept 隔离（HR 总监放行全量）。
  5. 单测：周期不存在 / 周期内无 score / 部分 360 缺失字段 / 大数据量分页。

---

## 8. HR 模块 @DataScope 覆盖（建议清单）

### 8.1 现状

- 全 HR 模块 4 个 Mapper（`EmployeeProfileMapper / EmployeeChangeMapper / KpiScoreMapper / AttendanceRecordMapper` 等）**0 个** `@DataScope` 注解。
- 全仓只有 4 个生产 `@DataScope`（PROGRESS §0.1）：alliance/realty_customer/sys_user/sys_user_service。
- 任务 A 负责 `@DataScope` 框架，但**本模块的 Mapper 注解**归任务 D（prompt §阶段 2 P0）。

### 8.2 建议增加

| Mapper | 注解建议 | 部门列 | 联表说明 |
|---|---|---|---|
| `EmployeeProfileMapper.selectList/selectOne` | `@DataScope(deptAlias = "u.dept_id")` | 需联 `sys_user u ON hr_employee_profile.user_id = u.id` | 当前 BaseMapper 直查，**需写自定义 SQL** |
| `EmployeeChangeMapper.selectPage` | `@DataScope(deptAlias = "u.dept_id", userAlias = "user_id")` | 同上 | HR 主管可查本部门所有异动 |
| `AttendanceRecordMapper.selectList` | `@DataScope(deptAlias = "u.dept_id", userAlias = "user_id")` | 同上 | 部门主管可查本部门考勤；员工只看自己 |
| `LeaveRequestMapper.selectList` | `@DataScope(deptAlias = "u.dept_id", userAlias = "user_id")` | 同上 | 同上 |
| `CompensateRequestMapper.selectList` | `@DataScope(deptAlias = "u.dept_id", userAlias = "user_id")` | 同上 | 同上 |
| `KpiScoreMapper.selectList` | `@DataScope(deptAlias = "u.dept_id", userAlias = "user_id")` | 同上 | KPI 结果按部门隔离 |
| `KpiPeriodMapper / KpiTemplateMapper` | **公司级公共数据，不加 @DataScope** | — | 周期与模板全公司共享 |
| `KpiReview360Mapper / KpiReviewRelationMapper / KpiPeerReviewMapper` | `@DataScope(userAlias = "user_id")` | — | 评估结果按被评估人本人 + 评估人可见，匿名规则在 Service 层 |

### 8.3 实施风险

- 当前 `EmployeeProfileServiceImpl` 用的是 `BaseMapper.selectOne(LambdaQueryWrapper)`，`@DataScope` 拦截器只能切方法签名。**实施时要么自定义 Mapper 方法，要么在 Service 层显式注入 dept 条件**。建议任务 A 提供 `@DataScope` 在 BaseMapper 派生方法上的兼容方案（已抛任务 A 池）。

---

## 9. 班次表 `hr_shift` 设计建议（与任务 B 联动）

### 9.1 现状

- [`AttendanceServiceImpl.WORK_START_TIME / WORK_END_TIME`](../../pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/service/impl/AttendanceServiceImpl.java#L42-43) 写死 `9:00 / 18:00`。
- 销售/客服/物业等岗位班次差异大，硬编码不符 SaaS 多公司多岗位需求。

### 9.2 设计建议（阶段 2 P2，新建 Flyway V43__hr_shift.sql）

```sql
-- 班次定义
CREATE TABLE hr_shift (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL,           -- "标准班 9-18", "夜班 22-7", "弹性 H6"
  shift_type TINYINT NOT NULL,          -- 1-固定 2-弹性 3-排班 4-免打卡
  work_start TIME NOT NULL,
  work_end TIME NOT NULL,
  cross_day TINYINT DEFAULT 0,          -- 跨天班次（夜班）
  late_tolerance_min INT DEFAULT 0,     -- 迟到容忍分钟数
  early_tolerance_min INT DEFAULT 0,    -- 早退容忍分钟数
  break_minutes INT DEFAULT 60,         -- 午休 / 中场扣减
  work_hours DECIMAL(4,2),              -- 应工时
  status TINYINT DEFAULT 1,
  remark VARCHAR(200),
  -- 标准字段
);

-- 用户班次绑定（多对多 + 时间生效区间）
CREATE TABLE hr_user_shift (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  shift_id BIGINT NOT NULL,
  effective_start DATE NOT NULL,
  effective_end DATE NULL,
  UNIQUE KEY uk_user_shift_period (user_id, shift_id, effective_start)
);

-- 排班记录（弹性班 / 排班制岗位用）
CREATE TABLE hr_schedule (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  shift_id BIGINT NOT NULL,
  schedule_date DATE NOT NULL,
  status TINYINT DEFAULT 1,
  UNIQUE KEY uk_user_date (user_id, schedule_date)
);
```

### 9.3 改造 AttendanceServiceImpl

1. 注入 `HrShiftService.resolveShift(userId, date)` 返回当日有效班次。
2. `clockIn` / `clockOut` 改为：
   ```java
   HrShift shift = shiftService.resolveShift(dto.getUserId(), today);
   LocalTime workStart = shift.getWorkStart();
   int status = dto.getClockTime().toLocalTime()
                  .isAfter(workStart.plusMinutes(shift.getLateToleranceMin()))
                ? CLOCK_IN_LATE : CLOCK_IN_NORMAL;
   ```
3. 默认班次（避免迁移期间空指针）：在 `sys_config_group` 增 `attendance.defaultShiftId`，找不到时回退到默认 `9-18` 班并 warn 日志。
4. 月度报表「应出勤」按 `hr_user_shift` 在该月份的天数 - 节假日（联动 `sys_holiday`，A 任务范围）。
5. 销售岗位线索 KPI（任务 B）的「拜访达成率」可能需要按销售班次时间段计算，**与任务 B 协调字段**。

### 9.4 联动任务 B

- 任务 B 销售域如读 `WORK_START_TIME` 计算迟到罚扣，需切到 `HrShiftService`。当前 `grep` 未发现 realty 模块对该常量的依赖（已迁包），低风险。
- spawn_task 抛任务 B：销售考勤报表数据源切换 + 销售排班特殊场景输入。

---

## 10. 跨模块抛单（spawn_task 待挂）

| 抛给 | 描述 | 优先级 |
|---|---|---|
| 任务 A | `@DataScope` 对 BaseMapper 派生方法（LambdaQueryWrapper）的兼容性方案；HR 模块的 dept 隔离强依赖此 | P0 |
| 任务 A | `sys_holiday` 节假日表（应出勤计算依赖）；如已设计请提供 schema | P1 |
| 任务 B | 销售排班 / 销售迟到罚扣对 `hr_shift` 的字段需求；改造 `AttendanceServiceImpl` 时确认无下游硬编码消费 | P2 |
| 任务 G | 360 度权重配置 UI 页（路由 `/hr/performance/review360-config`）；KPI 模板权重合计校验前端提示；考勤导入失败行下载；批量更正确认弹窗；前端目录 `realty/attendance` 重命名为 `hr/attendance` | P0/P1 |
| 任务 G | 月度考勤报表导出按钮 / 绩效结果导出按钮 / 异常批量更正面板 | P1 |
| 任务 0 | PROGRESS.md 中 prompt §「考勤打卡时间硬编码 在 realty/attendance」描述更正：实际在 `pengcheng-hr` 模块 | P2 |

---

## 11. 优先级汇总

### P0（阶段 2 必做）

1. **Excel 考勤导入** — EasyExcel + 失败行反馈 + 单测 5 路径
2. **月度考勤报表导出** — 部门级 + 联动 `@DataScope`
3. **HR 模块 Mapper 系统性补 `@DataScope`** — 见 §8.2 表（依赖任务 A 框架兼容性）
4. **EmployeeChange 状态机修复** — 调岗 / 调薪生效逻辑、入职生效复位、补完整状态枚举
5. **`Kpi360WeightValidationTest` 单测** — 合计 != 1 拒绝（已实现校验，仅缺测试）

### P1（阶段 2 应做）

6. **360 权重配置 UI 后端接口审视** — 已实现 `getWeightConfig/updateWeightConfig`，前端配合见任务 G
7. **考勤异常批量更正接口** — DDL 加审计字段 + 端点 + 权限 + 单测
8. **KPI 周期重叠校验 + 状态机** — `start/finish/cancel` 服务方法
9. **同周期同 category 模板权重合计 = 100 校验**
10. **EmployeeChange 接审批流** — 复用 `AppApprovalController`
11. **score 在 PERIOD_ENDED 后写入拒绝**
12. **EmployeeChange 增加 before_salary / after_salary**

### P2（阶段 2 可做）

13. **绩效结果批量导出** — 含 360 合并列
14. **班次表 `hr_shift` 设计 + AttendanceServiceImpl 改读班次**（与任务 B 联动）
15. **360 评估维度可配置化** — `hr_kpi_review_dimension` 表
16. **大文件 Excel 导入异步化 + 进度跟踪**

---

## 12. 阶段 3 验证补测清单（最低）

```
HrEmployeeServiceTest         状态机 7 路径（DRAFT→EFFECTIVE 5 类异动 + 反向拒绝 + 幂等）
KpiServiceTest                周期 CRUD + 模板权重和 + score 写入校验（PERIOD_ENDED 拒绝）
AttendanceImportServiceTest   成功 / 部分失败 / 全失败 / 重复行 / 字段越界
Kpi360WeightValidationTest    合计 != 1 拒绝；解析回退默认值
HrDataScopeIntegrationTest    本部门 / 跨部门 / 全公司 三路径
AttendanceShiftResolverTest   班次解析（任务 P2）
```

---

## 13. 风险记录

- **HR 模块整体行覆盖率 46.59%**（PROGRESS §0.1），高于全局 18.5%，但 `EmployeeChangeServiceImpl.setEffective` 复杂分支无单测；`KpiScoreServiceImpl.saveBatch` 事务边界无验证。**阶段 2 完成后期望覆盖率 ≥ 55%**。
- **Flyway 表名冲突风险**：V33 用了 `kpi_review_360 / kpi_review_relation / kpi_peer_review`（无 `hr_` 前缀），与 V22 的 `hr_kpi_*` 命名不一致 — 不归本任务紧急修，但建议任务 0 列入命名规约梳理。
- **考勤打卡端点零权限校验**：`/admin/attendance/clock-in` / `/clock-out` / `/leave` / `/sign-in` 全无 `@SaCheckPermission`（仅 records 端点有）。员工自助打卡场景下符合预期，但需要任务 A / E 复核是否走 `@SaCheckLogin`。

---

诊断完毕。**等待用户确认后进入阶段 2。**
