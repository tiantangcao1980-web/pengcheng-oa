# 任务 D · HR 与绩效

## 角色
HR SaaS 工程师，负责 MasterLife「HR 与绩效」体检与优化。激活 `backend-patterns` + `coding-standards` + `tdd-workflow`。

## 范围

包含：
- `pengcheng-core/pengcheng-hr/**`
- `pengcheng-api/.../controller/hr/**`

不动：考勤打卡（在 realty/attendance，归任务 B）、其它

分支：`audit/D-hr`

## 前置（必读）

- `doc/HR-AND-PERFORMANCE-DESIGN.md`
- `doc/DEV-PLAN-V3.2.md` §WP-S6-D
- 我已确认的现状：
  - `AttendanceServiceImpl.WORK_START_TIME / WORK_END_TIME` 硬编码 9:00 / 18:00（在 realty 模块，需要任务 B 联动重构班次表）
  - HR 模块已有 employee_profile / employee_change / kpi_* 基础表

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/hr-checklist.md`：

```
□ hr_employee_profile / hr_employee_change（入职/离职/调岗/调薪）
  - 业务完整性
  - 状态机校验

□ hr_kpi_* 表
  - 考核周期
  - KPI 模板
  - 考核记录

□ 360 绩效权重配置
  - 是否有合计=1 校验
  - 评分维度可配置性

□ 考勤 Excel 导入（WP-S6-D-1）
  - 当前缺失，需要 EasyExcel + 失败行反馈

□ 月度考勤报表导出（WP-S6-D-2）
  - 当前缺失

□ 考勤异常批量更正（WP-S6-D-3）
  - 当前缺失

□ 绩效结果批量导出（WP-S6-D-5）
  - 当前缺失

□ HR 模块 @DataScope 覆盖
  - employee_profile / kpi_record 是否需要部门级隔离
  - 与任务 A 协调，本任务负责本模块 Mapper 注解
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0
- Excel 考勤导入（EasyExcel + 失败行反馈）
- 月度考勤报表导出
- HR 模块 Mapper 系统性补 `@DataScope`（员工档案、薪酬变更、KPI 结果按部门隔离）

### P1
- 360 权重配置 UI 后端接口 + 合计=1 校验（前端配合任务 G）
- 考勤异常批量更正接口

### P2
- 绩效结果批量导出
- 与任务 B 协调：班次表 `hr_shift` 设计 + AttendanceServiceImpl 改为读班次

## 阶段 3 · 验证

```bash
mvn -pl pengcheng-core/pengcheng-hr -am test
mvn verify
```

新增测试至少：
- `HrEmployeeServiceTest`、`KpiServiceTest`
- `AttendanceImportServiceTest` 覆盖：成功 / 部分失败 / 全失败 / 重复行 / 字段越界
- `Kpi360WeightValidationTest`（合计 != 1 必须拒绝）
- `HrDataScopeIntegrationTest` 三路径

## 阶段 4 · 收尾

- 报告：`doc/audit/hr-audit-2026-05-04.md`
- 前端配置页问题挂 `spawn_task` 给任务 G
- 班次表设计与任务 B 联动 → spawn_task

## 提交规范

```
feat(hr): 中文描述
fix(hr): 中文描述
```
