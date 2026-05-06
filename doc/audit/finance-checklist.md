# 任务 C · 房产财务域 · 阶段 1 诊断清单

> 基于 `doc/audit/prompts/C-finance.md` 与 `doc/DEV-PLAN-V3.2.md` §WP-S5-B / §WP-S6-G。
> 范围：`pengcheng-core/pengcheng-realty/{commission, payment, receivable}/**` + `pengcheng-infra/pengcheng-pay/**` + `pengcheng-api/.../controller/{realty(财务部分), pay}/**`。
> 阶段 1 仅诊断，不动业务代码。

诊断时间：2026-05-04
分支：`audit/C-finance` (worktree: `strange-jang-d30e1a`)
基线：pengcheng-infra/pay 行覆盖 9.72% / CommissionCalculator 单测覆盖 98.82% / `PaymentCallbackIdempotencyTest` 通过

---

## 1. CommissionCalculator 现状 vs 五层计算链 — P1

需求层（DEV-PLAN-V3.2 §WP-S5-B-1）：分账 / 跳点 / 补贴 / 扣费 / 税。

| 层 | 现状 | 现有字段/表 | 缺口 |
|---|---|---|---|
| 分账（公司 vs 联盟商 vs 业务员） | 仅有 `Commission.payableAmount`+`platformFee` 二分；`receivableAmount = payableAmount + platformFee` 是唯一等式 (`CommissionService:305-312`) | `commission` 主表、`commission_detail` 5 项细目 | **缺业务员/联盟商/合伙人多方明细行**，无独立分账明细表（无 `commission_split` / `commission_share`）|
| 跳点 | `CommissionCalculator.calculateJumpPointCommission` 解析 `project_commission_rule.jumpPointRules` JSON，按累计成交套数取最高档 (`CommissionCalculator:118-140`) | `project_commission_rule.jumpPointRules` (TEXT/JSON) | 已覆盖。⚠️ 但 JSON 是手写解析（`CommissionCalculator:145-189`），不走 Jackson，遇到嵌套/转义会回退 -1 |
| 补贴（现金奖/开单奖/平台奖励） | `CommissionDetail.cashReward / firstDealReward / platformReward` 三项；只支持「读规则定值」，不支持条件式 (`CommissionCalculator:73-88`) | `commission_detail` 5 列 | 缺「按业绩档位/活动期/团队规模动态计算」补贴；缺补贴生效区间字段 |
| 扣费 | **完全缺失**：无任何「平台抽成 ≠ 平台奖励」「履约保证金扣减」「退款返佣」逻辑 | — | 需新增 `deduction_*` 字段或独立扣费表 |
| 税 | **完全缺失**：无个税预扣 / 增值税税点 / 税前税后字段 | — | 需新增 `tax_amount` / `tax_rate` 列；并在 `CalcResult` 增加 `taxBreakdown` |

输出对象：`CommissionDetailDTO`(`baseCommission/jumpPointCommission/cashReward/firstDealReward/platformReward`) — 仅 5 项基础项目，**缺扣费、税、分账明细**三层。

> 单测虽达 98.82%（`CommissionCalculatorTest` + `CommissionCalculatorProperties` + `CommissionManagementProperties`），但只覆盖现有 2-3 层；五层补全后必须新增 `CommissionFiveLayerTest` 覆盖组合场景，并按 DoD ≥90% 行覆盖维持。

---

## 2. 月末自动结算 cron + 幂等重跑 — P2

| 项 | 现状 | 风险 |
|---|---|---|
| Cron 入口 | `AutomationScheduler#autoCreatePendingCommissions` `@Scheduled(cron = "0 0 23 L * ?")` 每月最后一天 23:00 跑 (`AutomationScheduler:100-105`) | ✅ 存在 |
| 业务实现 | `CommissionService#autoCreatePendingCommissions` (`CommissionService:232-290`) 全表扫 `customer_deal where payment_status=2 OR loan_status=2`，对每笔 deal 调用 `commissionExistsForDeal` 去重 | ⚠️ 去重靠 `selectCount(commission where deal_id=?) > 0`，**没有 `(deal_id) UNIQUE` 索引**。并发或失败重跑窗口存在「同一 deal 创建两条 commission」竞态 |
| 失败重跑 | 整个方法 `@Transactional`，单个 deal 计算失败只 `log.warn` 跳过，**不会写失败台账，也无重试 cursor**。整批失败回滚后只能等下个月或人手再跑 | ⚠️ 缺幂等键 + 失败重跑补偿表 |
| 项目归属歧义 | 多项目客户取最早 `customer_project` 关联（`resolveProjectId:366-381`），仅 log.warn，未写入「需人工确认」队列 | ⚠️ 数据正确性风险 |
| 跳过条件审计 | 跳过原因（客户不存在/无项目/无规则/计算失败）只在 log，**没有 `auto_settlement_log` 审计表** | ⚠️ 月末后无法回溯哪些 deal 没结、为什么没结 |

> 需求要求「失败重跑不重复发放」：当前依赖软去重，未达保障。建议新增 `commission_settlement_log(deal_id UNIQUE, batch_no, status, reason)` + commission 表 `(deal_id) UNIQUE` 索引。

---

## 3. 佣金审批流（业务员 → 主管 → 财务 → 放款）4 节点 — P1

| 节点 | 现状 |
|---|---|
| 业务员发起 | `CommissionController#create` → `CommissionService#createCommission` 仅入 `auditStatus=AUDIT_STATUS_PENDING(1)` (`CommissionService:67-100`) |
| 主管审批 | **缺失** — 当前只有「财务审核」单审 |
| 财务审批 | `CommissionService#auditCommission` (`:106-142`) — 通过/驳回，落 `auditTime/auditorId/auditRemark` |
| 放款 | **完全缺失** — 没有放款节点。审核通过后没有「待放款」「已放款」状态。`payable_amount` 走的是 `payment_request`/`PaymentService` 体系，但和 `commission.id` 没显式外键 |

**断层根因**：
- `Commission.auditStatus` 字段类型 `Integer`，常量只有 3 个（`AUDIT_STATUS_PENDING/APPROVED/REJECTED`）— 单层审批模型 (`CommissionService:58-62`)。
- 审批历史表缺失：`commission_change_log` 只记录金额变更（`recordChangeLog` 写 `fieldName/oldValue/newValue/operatorId`），**不记审批节点流转**。
- 与 `PaymentService` 体系（多级审批 `PaymentApproval` 已有 `approvalOrder`/`requiredApprovalCount` (`PaymentService:217-227`)）**没有打通**：佣金通过后未自动派发付款单。

可视化数据接口：
- `CommissionController#changeLogs(commissionId)` 返回字段变更，**不是审批链 timeline**。
- `PaymentController` 侧有 `getApprovalHistory` (`PaymentService:204-209`)，但作用域是 `payment_request`，不是 `commission`。

→ DEV-PLAN B-3/B-4 状态准确，确为 ⬜。

---

## 4. 应收三表（receivable_plan / receivable_record / receivable_alert）— P2

实体在 `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/receivable/entity/`。

| 表 | 字段完整性 | 备注 |
|---|---|---|
| `receivable_plan` (`ReceivablePlan.java`) | dealId / periodNo / periodName / dueDate / dueAmount / paidAmount / status (5 态) / remark | ✅ 字段齐 |
| `receivable_record` (`ReceivableRecord.java`) | planId / amount / paidDate / payWay (5 类) / payer / voucherNo / attachmentUrl / remark | ✅ 字段齐 |
| `receivable_alert` (`ReceivableAlert.java`) | planId / alertType (1 OVERDUE / 2 UPCOMING) / alertTime / lastNotified / notifyCount / handled / handledBy / handledAt / handledRemark | ⚠️ 缺 `severity`(逾期阈值天数)、缺通知渠道（短信/邮件/微信）字段 |

`V39__seed_demo.sql:89-105` 三期分期 demo（首付 300w 已结清 / 二期 400w T+2 到期 / 尾款 100w 已逾期 3 天）：
- ✅ 数据可触发逾期扫描：`ReceivableService#runOverdueCheck` (`AutomationScheduler:90` 每日 08:30 `0 30 8 * * ?`) → 命中 60002 写 UPCOMING 告警，命中 60003 写 OVERDUE 告警。
- ⚠️ `60002` 初始化 `status=0`(NOT_DUE) 不准确——应付日期是 T+2，本应 `STATUS_PENDING`（`resolveStatus` 会自动修正，但首跑前 UI 会看到错值）。
- ⚠️ V39 中 `60003` 直接给了 `status=4`(OVERDUE)，`60001` 直接给 `status=3`(PAID) — 状态由种子写死而非调度修正，跨日测试会偏差。
- 缺 `OverdueScanTest` 集成测试，无法保证 V39 数据每日仍正确触发。

---

## 5. 微信支付 V3 / 支付宝签名校验 + Feature Flag — P0

### 5.1 验签实现
- 支付宝：`AlipayVerifyService#verifySignature` 调 `AlipaySignature.rsaCheckV1` (`AlipayVerifyService:39-78`)，校验失败统一 `return false`。
- 微信：`WechatPayVerifyService#verifySignature` 用 `Signature.getInstance("SHA256withRSA")` (`WechatPayVerifyService:38-71`) + AES-256-GCM 解密 (`:171-196`)。
- 时间戳防重放：`WechatPayVerifyService#verifyTimestamp` 5 分钟窗口 (`:111-127`)。
- 支付宝：**没有时间戳防重放窗口**，仅靠 `notify_id` Redis 幂等（`isProcessed/markProcessed`，TTL 24h）。

### 5.2 失败处理
- 验签失败 → controller 返回 `failure` / `FAIL`，不写 `pay_notify_log` 留痕。
- ⚠️ 安全风险：恶意伪造签名的回调没有审计，无法事后排查攻击源。

### 5.3 Feature Flag 关闭态
- `AlipayService` / `AlipayVerifyService` / `WechatPayService` / `WechatPayVerifyService` / `AlipayNotifyController` / `WechatPayNotifyController` / `AppPayController` 全部带 `@ConditionalOnProperty(prefix=FeatureFlags.X_PREFIX, name="enabled", havingValue="true")` (`FeatureFlags.java:11-14`)。
- ✅ 关闭态下 bean 不创建，应用可以启动 — DoD 满足。
- ⚠️ 但 `PaymentService` 没有 Feature Flag，且引用 `pay_notify_log` 表是 V37 必须存在的；若关闭支付通道，`PaymentService.updatePayStatus` 不会被调用，理论安全。
- ⚠️ `PayServiceFactory` (`PayServiceFactory.java`) 注入 `List<PayService>`，若两个通道都关闭，`payServices` 为空，`getService("wechat")` 抛 `RuntimeException("不支持的支付类型: wechat")` — 启动期不报错，但运行期是延迟失败，符合「关闭态启动 OK / 运行期 fail-fast」要求。

### 5.4 单测覆盖
- `AlipayVerifyServiceTest` / `WechatPayVerifyServiceTest` / `PaymentConfigSupportTest` 三个用例存在 (`pengcheng-infra/pengcheng-pay/src/test/`)，但模块整体行覆盖只有 9.72% — 主路径（下单/退款/查询）几乎全裸。

---

## 6. 依赖版本 — P0

| 依赖 | 当前 | 目标（DEV-PLAN §WP-S6-G-2） | 状态 |
|---|---|---|---|
| `com.alipay.sdk:alipay-sdk-java` | **4.39.79.ALL** (`pengcheng-infra/pengcheng-pay/pom.xml:35`) | **4.40.272.ALL** | ❌ 未升级，且根 pom `dependencyManagement` 没有锁版本 |
| `com.github.wechatpay-apiv3:wechatpay-java` | **0.2.12** (`pengcheng-infra/pengcheng-pay/pom.xml:28`) | DEV-PLAN 未明确锁版本 | ⚠️ 0.2.x 是 2024 早期版本，建议同步评估升 0.2.14+ |
| `com.google.zxing:core` / `:javase` | 3.5.2 | — | ✅ |

升级影响面（4.39.79 → 4.40.272）：
- `AlipayClient` / `DefaultAlipayClient` API 兼容（同模块同包名）— `AlipayService:60-68` / `:134-136` / `:184-186` 三处构造点不需改。
- `AlipaySignature.rsaCheckV1` 签名兼容 — `AlipayVerifyService:59-64` 不需改。
- `AlipayTradePrecreateRequest` / `AlipayTradeQueryRequest` / `AlipayTradeRefundRequest` 模型类兼容 — 业务代码不需改。
- ⚠️ 4.40+ 版本对密钥编码格式有更严格校验（PKCS1 vs PKCS8），需在升级回归用例中验证 `application-*.yml` / 数据库 `payment.alipay.privateKey` 配置是 PKCS8 PEM 格式。
- 风险点：升级后 `RSA2` 签名链路需用「FeatureFlag 关闭态启动 + 沙箱开启态联调」回归。

---

## 7. pay_notify_log 防重放 / 回调幂等 — P1

### 7.1 表结构
`V37__pay_gateway.sql:26-45` 新建 `pay_notify_log`：
- 主键 `id`，唯一索引 `uk_pnl_notify_id (notify_id)` 兜底幂等。
- 字段 `notify_id / channel / order_no / third_trade_no / amount / raw_payload / process_result(success/failure/duplicate) / error_msg / create_time`。
- ✅ amount 是 `DECIMAL(12,2)`。

### 7.2 现有 `PaymentCallbackIdempotencyTest` 范围
路径：`pengcheng-starter/src/test/java/com/pengcheng/integration/PaymentCallbackIdempotencyTest.java`
- 仅测**支付宝单通道**：`paymentService.updatePayStatus(orderNo, "TRADE-001", "alipay", 100.0, notifyId, ...)` 重复两次，断言 `pay_notify_log` 只 1 条、订单 `payStatus=PAID` (`:135-156`)。
- ❌ **缺微信通道用例**：没有以 `channel="wechat"` 的并行用例。
- ❌ **缺验签层用例**：测试直接调 `PaymentService.updatePayStatus`，**绕过了 `AlipayVerifyService.isProcessed/verifySignature` 和 `AlipayNotifyController`**。
- ❌ 没测「同一 notifyId 不同 amount」「不同 notifyId 同一订单」「异常订单状态」等防重放变种。
- TestContainers MySQL 8.0 集成方式 OK，可扩展。

### 7.3 防重放双层保护
- 第一层：Controller 调 `verifyService.isProcessed(notifyId)` (`AlipayNotifyController:55-58`)，Redis Key `pay:alipay:notify:{notifyId}` TTL 24h。
- 第二层：`PaymentService#logNotify` 写 `pay_notify_log`，捕获 `DuplicateKeyException` (`PaymentService:474-476`)。
- 微信：`WechatPayNotifyController:73` 用 `transactionId + ":" + timestamp` 拼装伪 notifyId — ⚠️ 同一交易在重试通知里 timestamp 不同会**绕过去重**！应改为只用 `transactionId`，或用 `summary+id` (微信回调 body 顶层 `id` 字段)。

---

## 8. 金额字段类型审计（BigDecimal vs double/float）— P0

### 8.1 实体 / DTO / VO（合规）
全部已是 `BigDecimal`：
- `Commission.{receivableAmount, payableAmount, platformFee}` (`Commission.java:43,48,53`)
- `CommissionDetail.{baseCommission, jumpPointCommission, cashReward, firstDealReward, platformReward}` (`CommissionDetail.java:32,37,42,47,52`)
- `ProjectCommissionRule.{baseRate, cashReward, firstDealReward, platformReward}` (`ProjectCommissionRule.java:32,42,47,52`)
- `PaymentRequest.amount` (`PaymentRequest.java:68`)、`PaymentRequestDTO.amount` (`:30`)、`PaymentVO.amount` (`:37`)
- `PayNotifyLog.amount` (`PayNotifyLog.java:41`)
- `ReceivablePlan.{dueAmount, paidAmount}` (`ReceivablePlan.java:38,41`)、`ReceivableRecord.amount` (`:29`)
- `ReceivableStatsVO.{totalDue, totalPaid, totalUnpaid, totalOverdue}` (`:18-22`)
- `CommissionCreateDTO.{receivableAmount, payableAmount, platformFee}`、`CommissionVO.*`、`CommissionDetailDTO.*` 全 BigDecimal
- `CustomerDeal.dealAmount` BigDecimal

### 8.2 接口签名 / 入参（违规 — 必须修）
| 位置 | 类型 | 风险 |
|---|---|---|
| `PaymentService.updatePayStatus(String, String, String, Double)` (`:370`) + 6 参重载 (`:381-386`) | `Double amount` | ❌ 浮点精度。`AlipayNotifyController:73` 把 `result.getTotalAmount()` 字符串 `Double.parseDouble` 后传入；`WechatPayNotifyController:71` 把 `int / 100.0` 转 double。两处都先变 double 再回 `BigDecimal.valueOf(amount)` (`PaymentService:393`)，路径上有精度损失。 |
| `AlipayService.refund(String, String, Double, String)` (`AlipayService.java:169`) | `Double amount` | ❌ 同上 |
| `AlipayNotifyController.RefundRequest.amount` (`:118`) | `Double amount` | ❌ 同上 |
| `WechatPayService.createMiniProgramOrder(... BigDecimal amount, ...)` (`:106-107`) → `amount.multiply(new BigDecimal(100)).intValue()` (`:159`) | 转分用 `intValue()` | ⚠️ 1.005 元会被截断到 100 分，应 `setScale(2, HALF_UP).movePointRight(2).intValueExact()` |
| `AlipayService.createTestOrder` (`:72-77`) | `bizContent` 直接用字符串拼接 `"\"total_amount\":\"0.01\""` 硬编码 | ⚠️ 硬编码可接受（仅测试单），但生产化时需 BigDecimal 序列化 |

### 8.3 容差硬编码（违规 — §WP-S6-G-8）
- `PaymentService:424` `request.getAmount().subtract(amountBd).abs().compareTo(new BigDecimal("0.01")) > 0` — 1 分容差直接写在代码里。

### 8.4 其他常量硬编码
- `PaymentService.getRequiredApprovalCount` 内 `new BigDecimal("5000")` / `new BigDecimal("50000")` (`:222,225`) — 审批阈值硬编码。

---

## 9. pay.tolerance-amount 配置化 — P0

需求（§WP-S6-G-8）：金额容差从硬编码改 `pay.tolerance-amount` 配置。

现状：
- ❌ `PaymentService:424` 硬编码 `new BigDecimal("0.01")`。
- ❌ 全仓搜索 `tolerance` 关键字 0 命中（含 yml/properties）。
- ❌ 未引入 `@ConfigurationProperties` 或 `@Value("${pay.tolerance-amount}")`。

修复方向：新建 `PayProperties` (`pengcheng-infra/pengcheng-pay`)：
```
@ConfigurationProperties(prefix = "pay")
public class PayProperties {
    private BigDecimal toleranceAmount = new BigDecimal("0.01");
}
```
注入到 `PaymentService`，单测里通过 `@TestPropertySource` 覆盖。

---

## 10. 跨模块抛单（spawn_task 候选）

任务 C 范围内发现，但归属其他任务：

| 发现 | 归属 | 描述 |
|---|---|---|
| `Commission` 不依赖外键到 `customer.creator_id`，但 `CommissionService.sumPayableByUserIdAndDateRange` (`:447-470`) 三跳查询 customer→deal→commission，单次 N+1 性能差 | 任务 B（销售域） | 是否需要在 deal 上冗余 `creator_id` 列以避客户表回查 |
| V39__seed_demo.sql 60002 状态种子值与 `resolveStatus` 不一致 | 任务 0（统筹） | seed 数据稳定性 |
| `PaymentService.getRequiredApprovalCount` 阈值 5000/50000 硬编码 | 任务 D（HR）或本任务 | 审批配置化是否归 HR-审批中心 |
| `WechatPayNotifyController:73` 用 `transactionId+timestamp` 当 notifyId 易绕过 | 本任务 | 留在阶段 2 修复 |
| `AbstractPayService.generateQRCode` 失败返回 `""` 而不是抛异常 (`:42-44`) | 本任务 | 静默失败导致前端拿到无 qrcode 字段 |

---

## 11. 优先级汇总（阶段 2 修复顺序）

### P0（阻断 / 安全）
1. **`alipay-sdk-java` 锁 4.40.272.ALL**（根 pom dependencyManagement 加锁）+ 验签/防重放回归测试（FeatureFlag 关闭态下也必须能启动）。
2. **`pay.tolerance-amount` 配置化**（§WP-S6-G-8）— 新建 `PayProperties` + 替换 `PaymentService:424` 硬编码。
3. **金额字段类型校准**：`PaymentService.updatePayStatus(... Double amount)` → `BigDecimal amount`；`AlipayService.refund(... Double amount)` → `BigDecimal amount`；两个 NotifyController 的 RefundRequest 同步改；微信转分点用 `setScale(2, HALF_UP).movePointRight(2).intValueExact()`。统一显式 `RoundingMode.HALF_UP`。
4. **微信回调 notifyId 修复**：用回调 body 顶层 `id` 字段或 `transactionId` 单独作为幂等键，去掉 timestamp 拼接。

### P1（功能闭环）
5. **佣金五层计算链补全**（分账/跳点/补贴/扣费/税）— 新增 `commission_split` / `commission_deduction` / `commission_tax` 列或子表；`CommissionDetailDTO` 扩展；`CalcResult` 增加 `taxBreakdown` / `deductionBreakdown` / `splitShares`。
6. **佣金审批 4 节点流**（业务员→主管→财务→放款）— `Commission.auditStatus` 状态机扩到 ≥6 态（待主管/主管驳/待财务/财务驳/待放款/已放款）；新增 `commission_approval` 类似 `payment_approval` 的多节点表；与 `payment_request` 体系联通（财务通过后自动派发 `payment_request`，关联 `commissionId`）。
7. **审批链可视化数据接口**：`/admin/commission/approval/timeline?commissionId=` 返回 timeline；不仅 changeLogs。
8. **`pay_notify_log` 双通道集成测试**：`PaymentCallbackIdempotencyTest` 增加 wechat 路径；新增 `OverdueScanTest` 用 V39 demo 数据触发。

### P2（增强）
9. **月末自动结算补跑 + 幂等保护**：commission 表加 `(deal_id) UNIQUE` 索引；`commission_settlement_log(deal_id UNIQUE, batch_no, status, reason, created_at)` 失败台账；`autoCreatePendingCommissions` 改为按 cursor 分页。
10. **联盟商佣金对账表导出**（EasyExcel）。
11. **验签失败留痕**：`AlipayNotifyController` / `WechatPayNotifyController` 验签失败时也写入 `pay_notify_log` (process_result=`failure`, error_msg=`签名失败`) 用于审计。
12. **支付宝时间戳防重放**：参照微信 5 分钟窗口（`AlipayVerifyService` 增加 `verifyNotifyTime`）。
13. **`AlipayClient`/`NativePayService` 单例化**（§WP-S6-G-6）— 当前每次调用都 new，应当 `@Bean` 注入 + 池化。

### 验收 DoD
- `mvn -pl pengcheng-core/pengcheng-realty,pengcheng-infra/pengcheng-pay -am test` 全绿
- commission 模块行覆盖 ≥ 90%
- pengcheng-infra/pay 行覆盖从 9.72% → ≥ 60%
- FeatureFlag 全关闭，`mvn spring-boot:run` 启动成功
- 测试**绝不调用真实微信/支付宝 API**（mock 或官方沙箱）

---

> 阶段 1 诊断完毕。**等待用户确认后再进入阶段 2 修复**。
