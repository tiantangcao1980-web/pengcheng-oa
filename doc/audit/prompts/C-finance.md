# 任务 C · 房产财务域

## 角色
支付/结算工程师，负责 MasterLife「财务域」体检与优化。激活 `security-review` + `tdd-workflow` + `backend-patterns`。

## 范围

包含：
- `pengcheng-core/pengcheng-realty/{commission,payment}/**`
- `pengcheng-infra/pengcheng-pay/**`
- `pengcheng-api/.../controller/{realty(财务部分), pay}/**`

不动：销售/HR/AI/前端

分支：`audit/C-finance`

## 前置（必读）

- `doc/DEV-PLAN-V3.2.md` §WP-S5-B、WP-S6-G
- `doc/LOGIN-PAY-IMPLEMENTATION.md`
- 现有 `PaymentCallbackIdempotencyTest` 通过基线
- 现有 `CommissionCalculator` 单测覆盖 98.82%

## 阶段 1 · 诊断（不动手改）

输出 `doc/audit/finance-checklist.md`：

```
□ CommissionCalculator 现状 vs 五层计算链
  - 当前覆盖了哪几层（分账/跳点/补贴/扣费/税）
  - 缺哪几层、需要哪些表/字段

□ 月末自动结算 cron + 幂等重跑机制
  - 是否存在
  - 失败重跑是否会重复发放

□ 佣金审批流（业务员 → 主管 → 财务 → 放款）
  - 当前断层在哪一节点
  - 审批链可视化数据接口是否就绪

□ 应收三表（receivable_plan / receivable_record / receivable_alert）
  - 字段完整性
  - V39__seed_demo.sql 的 3 期分期 demo 数据能否触发逾期扫描

□ 微信支付 V3 / 支付宝签名校验
  - 签名失败处理
  - FeatureFlag 关闭态下不应被调用（启动期不连接、运行期 fail-fast）

□ 依赖版本
  - alipay-sdk-java 当前 4.39.79.ALL，是否锁到 4.40.272.ALL
  - 微信支付 SDK 版本

□ pay_notify_log 防重放、回调幂等
  - 现有 PaymentCallbackIdempotencyTest 范围
  - 是否覆盖双通道（微信 + 支付宝）

□ 金额字段类型审计
  - grep BigDecimal vs double/float
  - 列出所有类型不一致

□ pay.tolerance-amount 容差配置
  - 是否硬编码（WP-S6-G-8）
```

诊断完毕**等待用户确认**再进入阶段 2。

## 阶段 2 · 修复 & 补功能

### P0
- `alipay-sdk-java` 锁版本 4.40.272.ALL + 验签/防重放回归测试（FeatureFlag 关闭态下也必须能启动）
- 金额容差 `pay.tolerance-amount` 配置化（WP-S6-G-8）
- 所有金额字段类型校准为 `BigDecimal` + 显式 `RoundingMode`

### P1
- 佣金五层计算链补全（分账/跳点/补贴/扣费/税）+ 等价单测维持 ≥90% 行覆盖
- 佣金审批流 4 节点 + 审批链可视化数据接口

### P2
- 联盟商佣金对账表导出（EasyExcel）
- 月末自动结算补跑 + 幂等保护

## 阶段 3 · 验证

```bash
mvn -pl pengcheng-core/pengcheng-realty,pengcheng-infra/pengcheng-pay -am test
mvn verify   # commission 模块行覆盖必须 ≥90%
```

新增测试至少：
- `CommissionFiveLayerTest` 覆盖 5 层组合场景
- `OverdueScanTest` 用 V39 demo 数据触发
- 双通道回调幂等扩展（已有 PaymentCallbackIdempotencyTest 增加支付宝路径）
- TestContainers 跑微信+支付宝双通道（WP-S7-B-1）

## 约束（硬性）

- Feature Flag 关闭态下应用必须正常启动（WP-S6-G DoD）
- 所有金钱字段 `BigDecimal` + 显式 `RoundingMode`
- 测试**绝不调用真实微信/支付宝 API**，用 mock 或官方沙箱
- 不动 `pengcheng-pay/**` 已加密的密钥配置文件

## 阶段 4 · 收尾

- 报告：`doc/audit/finance-audit-2026-05-04.md`
- 销售域问题（如客户成交字段）挂 `spawn_task` 给任务 B

## 提交规范

```
feat(finance): 中文描述
fix(finance): 中文描述
```
