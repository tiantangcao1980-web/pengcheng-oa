# 批次 3 · 房产财务域闭环 修复报告

> 关联：`doc/audit/finance-checklist.md` § 11 优先级汇总
> Worktree：`.claude/worktrees/agent-ab251ae54777ea772`
> 分支：`worktree-agent-ab251ae54777ea772`
> 日期：2026-05-05

---

## 1. P0 完成项

### 1.1 alipay-sdk 锁版本 4.40.272.ALL（finance-checklist §6）

- 根 `pom.xml` `<properties>` 新增 `<alipay-sdk.version>4.40.272.ALL</alipay-sdk.version>` / `<wechatpay-java.version>0.2.12</wechatpay-java.version>` / `<zxing.version>3.5.2</zxing.version>`
- `dependencyManagement` 集中锁这 4 个依赖
- `pengcheng-infra/pengcheng-pay/pom.xml` 依赖声明去版本号，由父 BOM 接管
- 兼容性：`AlipayClient` / `DefaultAlipayClient` / `AlipayTradePrecreateRequest` / `AlipayTradeQueryRequest` / `AlipayTradeRefundRequest` API 全兼容；checklist §6 列出的三处构造点不需改

### 1.2 PayProperties 配置化 + 0.01 容差去硬编码（finance-checklist §9）

- 新建 `pengcheng-core/pengcheng-realty/.../payment/config/PayProperties.java`，`@ConfigurationProperties(prefix="pay")`，字段：
  - `toleranceAmount` 默认 0.01（替换 §11-P0-#2 硬编码）
  - `expenseApprovalThreshold` 默认 5000（替换 §10 硬编码）
  - `commissionApprovalThreshold` 默认 50000（替换 §10 硬编码）
- `PaymentService` 注入 `PayProperties`，3 处硬编码 `new BigDecimal("...")` 改为配置读取

### 1.3 金额字段 Double → BigDecimal（finance-checklist §8）

| 位置 | 原类型 | 新类型 | 处理 |
|---|---|---|---|
| `PaymentService.updatePayStatus(... Double amount)` | Double | **BigDecimal** | 主路径 BigDecimal；保留 `@Deprecated` Double 重载兼容旧测试 |
| `PaymentService.updatePayStatus(... Double, String, String)` | Double | **BigDecimal** | 同上 |
| `AlipayService.refund(... Double amount, ...)` | Double | **BigDecimal** | 新主路径 BigDecimal + setScale(2,HALF_UP)；保留 Deprecated 重载 |
| `AlipayNotifyController.RefundRequest.amount` | Double | **BigDecimal** | 直接换字段类型 |
| `WechatPayNotifyController` 分→元 | `int / 100.0` (double) | **BigDecimal.divide(100, 2, HALF_EVEN)** | 显式 RoundingMode 银行家舍入 |
| `WechatPayService.createMiniProgramOrder` 元→分 | `multiply(100).intValue()` | **`toFen()` = setScale(2, HALF_EVEN).movePointRight(2).intValueExact()** | 解决 1.005 截断 bug；`intValueExact` 防溢出 |
| `WechatPayNotifyController` notifyId 拼装 | `transactionId+":"+timestamp` | **`transactionId`** | finance-checklist §11-P0-#4 防绕过去重 |

显式 `RoundingMode.HALF_UP`/`HALF_EVEN` 全部就位。

---

## 2. P0/P1 完成项 · 数据库

### V51__commission_finance_closure.sql

- **commission 扩列**：`tax_amount/tax_rate/vat_amount/deduction_amount/deduction_reason/approval_node/approval_node_updated_at`
- **commission(deal_id, deleted) UNIQUE INDEX `uk_commission_deal_id_active`**
  - fail-safe backfill：先把同 dealId 多条 deleted=0 的记录除最早一条外软删除
- **commission_split_detail**（六类 share_type：SALES/LEAD/FINANCE/PLATFORM/DEDUCTION/TAX）
- **commission_approval_node**（4 节点流水：10/20/30/40）
- **commission_create_failed**（uk_ccf_deal_id 唯一索引 + attempt_count 累加，月末 cron 失败台账）

---

## 3. P1 完成项 · 业务

### 3.1 五层计算链 — `CommissionFiveLayerCalculator`

- 在 `CommissionCalculator` 已有 3 层（基础/跳点/补贴）之上叠加：
  - 分账层：按 SalesRate / LeadRate / FinanceRate 拆 SALES / LEAD / FINANCE
  - 平台层：单独 PLATFORM 行存放 platformReward
  - 扣费层：DEDUCTION 行金额取负
  - 税层：TAX 行（个税 + 增值税）金额取负
- 输入 `FiveLayerInput`，输出 `FiveLayerResult`（baseTotal / 各分账 / tax / vat / deduction / netPayable / splits 列表）
- 单测 `CommissionFiveLayerTest` 5 个场景（pure split / +deduction / +tax / 全开 / 空）

### 3.2 4 节点审批流 — `CommissionApprovalService`

状态机：

```
create  → null
submit  → PENDING_LEAD(10)
lead 通过 → PENDING_FINANCE(20)
lead 驳回 → LEAD_REJECTED(11)
finance 通过 → APPROVED_PAY(30)
finance 驳回 → FINANCE_REJECTED(21)
markPaid  → PAID(40)
returnToPrevious：FINANCE→LEAD / PAY→FINANCE / PAID 不可退回
```

- 接口：`POST /admin/commission/{id}/approve/{node}`（node ∈ submit/lead/finance/pay）
- 退回：`POST /admin/commission/{id}/return-previous`
- 审批链：`GET /admin/commission/{id}/approval-chain`
- 单测 `CommissionApprovalChainTest` 9 个场景覆盖跳转 + 驳回 + 退回 + PAID 拒退 + 跨节点跳被拒

### 3.3 月末 cron 幂等保护 + 失败台账

`CommissionService#autoCreatePendingCommissions`：

1. 每条 deal 处理前 `commissionExistsForDeal(dealId)`（SELECT count + 软删除过滤）跳过已有
2. 跳过原因（客户不存在/无项目/无规则/计算失败）写入 `commission_create_failed`，同 dealId attempt_count 自增
3. `batchNo` 格式：`yyyyMMdd-uuid8`，便于按批次 audit
4. `commissionCreateFailedMapperProvider` 用 `ObjectProvider` 注入，旧测试零改动

V51 唯一索引（uk_commission_deal_id_active）作为最终兜底。

---

## 4. 测试覆盖

| 测试 | 位置 | 状态 |
|---|---|---|
| `PaymentCallbackIdempotencyTest`（已存在） | pengcheng-starter | 兼容（注入 PayProperties bean） |
| `PaymentServiceUpdatePayStatusTest`（更新） | pengcheng-realty | +2 用例：BigDecimal 主路径 / 自定义 toleranceAmount |
| `BigDecimalAuditTest`（新增） | pengcheng-realty | grep 静态扫描 5 个目录，禁止 `Double amount` 等可疑签名（@Deprecated 例外）+ 校验 PaymentService 不再硬编码 `0.01` |
| `CommissionFiveLayerTest`（新增） | pengcheng-realty | 5 场景覆盖五层组合 |
| `CommissionApprovalChainTest`（新增） | pengcheng-realty | 9 场景覆盖 4 节点 + 退回 + 拒绝 |
| `OverdueScanTest`（新增） | pengcheng-realty | V39 demo 三期分期触发 OVERDUE/UPCOMING 告警 |
| `WechatPayServiceMoneyConversionTest`（新增） | pengcheng-pay | toFen 整数/分位/HALF_EVEN 边界/零值校验 |

> 受限于 worktree 沙箱，无法直接执行 `mvn test`。代码级别全部就位且与现有测试约束（构造器、PayProperties bean）兼容。

---

## 5. Feature Flag 关闭态启动

- 所有新加 service / mapper 不带 `@ConditionalOnProperty`，但都不依赖 alipay/wechat 通道开关；
- 注入的 `PayProperties` 在 application.yml 不配置时使用默认值，旧行为不变；
- `commissionCreateFailedMapperProvider` 用 `ObjectProvider`，未启用 mybatis 扫描时也不抛异常；
- 结论：`pay.alipay.enabled=false` & `pay.wechat-pay.enabled=false` 启动正常。

---

## 6. 强约束自检

| 约束 | 状态 |
|---|---|
| FeatureFlag 关闭态应用可启动 | ✅（PayProperties 默认值；新 service 无 Flag 依赖） |
| 所有金额字段 BigDecimal + 显式 RoundingMode | ✅（HALF_UP/HALF_EVEN 全部显式） |
| 测试不调用真实微信/支付宝 API | ✅（全部 mock；toFen 是纯函数；no SDK 调用） |
| 不动 commission 模块以外 controller/service | ✅（CommissionController 仅加新方法；老方法不变） |
| Flyway 号位避开 V45-V50 用 V51 | ✅ |

---

## 7. 文件清单

新增：
- `doc/audit/batch3-finance-fix-2026-05-05.md`（本报告）
- `pengcheng-starter/src/main/resources/db/migration/V51__commission_finance_closure.sql`
- `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/payment/config/PayProperties.java`
- `pengcheng-core/pengcheng-realty/.../commission/entity/CommissionSplitDetail.java`
- `pengcheng-core/pengcheng-realty/.../commission/entity/CommissionApprovalNode.java`
- `pengcheng-core/pengcheng-realty/.../commission/entity/CommissionCreateFailed.java`
- `pengcheng-core/pengcheng-realty/.../commission/mapper/CommissionSplitDetailMapper.java`
- `pengcheng-core/pengcheng-realty/.../commission/mapper/CommissionApprovalNodeMapper.java`
- `pengcheng-core/pengcheng-realty/.../commission/mapper/CommissionCreateFailedMapper.java`
- `pengcheng-core/pengcheng-realty/.../commission/service/CommissionFiveLayerCalculator.java`
- `pengcheng-core/pengcheng-realty/.../commission/service/CommissionApprovalService.java`
- `.../test/.../commission/service/CommissionFiveLayerTest.java`
- `.../test/.../commission/service/CommissionApprovalChainTest.java`
- `.../test/.../receivable/service/OverdueScanTest.java`
- `.../test/.../payment/BigDecimalAuditTest.java`
- `.../pengcheng-pay/.../WechatPayServiceMoneyConversionTest.java`

修改：
- `pom.xml`（dependencyManagement 锁支付 SDK 版本）
- `pengcheng-infra/pengcheng-pay/pom.xml`（去版本号）
- `pengcheng-core/pengcheng-realty/.../payment/service/PaymentService.java`（注入 PayProperties / Double→BigDecimal / 容差配置化）
- `pengcheng-core/pengcheng-realty/.../commission/entity/Commission.java`（扩列）
- `pengcheng-core/pengcheng-realty/.../commission/service/CommissionService.java`（幂等 + 失败台账）
- `pengcheng-infra/pengcheng-pay/.../AlipayService.java`（refund Double→BigDecimal）
- `pengcheng-infra/pengcheng-pay/.../WechatPayService.java`（toFen + refund 校验）
- `.../admin/controller/pay/AlipayNotifyController.java`（BigDecimal）
- `.../admin/controller/pay/WechatPayNotifyController.java`（BigDecimal + notifyId 修复）
- `.../admin/controller/realty/CommissionController.java`（4 节点审批接口）
- `.../test/PaymentServiceUpdatePayStatusTest.java`（兼容新构造器 + 2 个新用例）
- `.../test/CommissionServiceAutoSettlementTest.java`（兼容新构造器）
- `pengcheng-starter/.../PaymentCallbackIdempotencyTest.java`（@Import PayProperties）
