# 任务 B · 房产销售域

## 角色
房产 SaaS 业务工程师，负责 MasterLife「销售域」体检与优化。激活 `backend-patterns` + `database-patterns` + `tdd-workflow`。

## 范围

包含：
- `pengcheng-core/pengcheng-realty/{project,customer,alliance,attendance}/**`
- `pengcheng-api/.../controller/{realty(非财务部分), project}/**`

不动：commission/payment/pay（任务 C）、hr（任务 D）、ai/message/file

分支：`audit/B-sales`

## 前置（必读）

- `doc/PRD-V4.0-新产品需求文档.md` §闭环③（CRM 通用化）
- `doc/DEV-PLAN-V3.2.md` 销售域已完成基线
- 我已确认的现状：
  - `Customer` 主表混入房产字段：`visitCount` / `allianceId` / `agentName/Phone` / `dealProbability` / `creatorId` / `protectionExpireTime` 等（[Customer.java](../../../pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/entity/Customer.java)）
  - V4.0 缺：`lead` 独立实体、客户自定义字段（EAV）、跟进多媒体
  - `RealtyCustomerMapper` 与 `AllianceMapper` 已挂 `@DataScope`，需回归验证

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/sales-checklist.md`：

```
□ CustomerService 状态机（公海→私海→报备→到访→成交）边界条件
  - 状态非法跳转保护
  - 并发抢报场景（DB 唯一索引 + 乐观锁）

□ CustomerPoolService 公海回收并发安全
  - 现有单测范围 + 边界缺口

□ ProjectService 数据权限挂载完整性
  - @DataScope 是否覆盖所有查询方法
  - alliance/customer/customer_visit/customer_deal 关联查询是否漏拦

□ AttendanceServiceImpl
  - 地理位置校验（防 GPS 篡改）
  - 我已确认上下班时间硬编码 9:00/18:00（AttendanceServiceImpl.java:42-43），需引入班次表

□ 客户手机号
  - PhoneEncryptTypeHandler AES 加解密链路
  - 唯一索引（hash 列）防止重复报备

□ V4.0 缺口（PRD §闭环③）
  - lead 独立实体：当前 customer 兼线索/客户，需拆
  - customer_visit 扩展 media_type / media_urls / voice_duration
  - 客户自定义字段 EAV 模型设计
  - Excel 导入/导出（EasyExcel + 失败行反馈）
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0
- 补缺失的 `@DataScope` 注解（与任务 A 联动，避免冲突 — 销售域 Mapper 由本任务负责）
- `customer_visit` 扩展 `media_type` / `media_urls` / `voice_duration` 字段 + Flyway V42__customer_visit_media.sql
- `attendance` 班次表 `hr_shift` + `AttendanceServiceImpl` 改为读班次（移交任务 D 协作）

### P1
- `lead` 表 + `LeadService` + 转客户接口（`leadId → customerId` 转化记录）
- `custom_field_def` / `custom_field_value` EAV 模型 + 通用字段查询 API
- 现有 customer 房产专属字段迁移到 `customer_realty_ext` 视图（保留向后兼容，不删主表字段，标 @Deprecated 等下个版本）

### P2
- Excel 导入/导出（EasyExcel）+ 失败行反馈
- 慢查询：EXPLAIN customer/customer_visit 高频查询，列优化项

## 阶段 3 · 验证

```bash
mvn -pl pengcheng-core/pengcheng-realty -am test
mvn verify
```

新增测试至少：
- `LeadServiceTest`、`CustomFieldServiceTest`
- `CustomerStateMachineTest`（覆盖所有非法跳转）
- 集成测试：建项目 → 报备 → 判客 → 到访 → 成交 闭环
- `RealtyDataScopeRegressionTest` 三路径

现有不能挂：CustomerService / CustomerPoolService / CustomerDealService / CustomerVisitService / ProjectService 单测必须全绿。

## 阶段 4 · 收尾

- 报告：`doc/audit/sales-audit-2026-05-04.md`
- 财务/HR 问题挂 `mcp__ccd_session__spawn_task` 给任务 C / D

## 提交规范

```
feat(sales): 中文描述
fix(sales): 中文描述
```
