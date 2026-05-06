# 任务 B · 房产销售域 · 诊断清单

> 阶段 1（仅诊断，不动业务代码）。每条均给文件路径 + 行号。
> 仓库根：`/Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/strange-jang-d30e1a`
> 范围：`pengcheng-core/pengcheng-realty/{project,customer,alliance}` + `pengcheng-api/.../controller/{realty(非财务),project}`。
> 注：`attendance` 实体不在 realty，落在 `pengcheng-core/pengcheng-hr`，本任务发现并抛单给任务 D（见 §8）。

---

## 1. CustomerService 状态机（公海→私海→报备→到访→成交）边界条件

文件 `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/service/CustomerService.java`

| 项 | 行号 | 现状 | 风险 / 缺口 |
|---|---|---|---|
| 状态/池类型零集中定义 | 第 114-115 行 `status(1)` `poolType(2)` 直接写魔法数 | 状态码散落在 Customer / CustomerVisitService / CustomerDealService / CustomerPoolService 多处 | 缺少 `CustomerStatusEnum` / `PoolTypeEnum`；非法跳转判断分散 |
| 报备->成交跳过到访 | CustomerDealService.java 第 49-51 行仅判 `STATUS_VISITED` 不可成交 | 报备直接成交会抛 InvalidStateTransitionException ✓ | 但 `1→3`（已报备直接成交）路径未给单测 |
| 已成交回退 | CustomerDealService.java 第 49 行 `customer.getStatus() != STATUS_VISITED` | `STATUS_DEAL(3) → STATUS_DEAL(3)` 会被拦 ✓；但 `已成交→新成交单(同一客户多套)` 也被拦 | 需求侧待澄清：同客户多次成交是否合法 |
| 到访 -> 报备 回退 | CustomerVisitService.java 第 49 行 `STATUS_REPORTED OR STATUS_VISITED` | `已到访` 仍能录入到访 ✓ 多次到访支持；`已成交` 录到访被拦 ✓ | 但状态码用 `int`，没枚举，magic number 易回归出错 |
| **DB 唯一索引缺失** | `sql/V1__realty_init.sql` 第 117 行仅 `INDEX idx_customer_phone(phone(32))` 非 UNIQUE | 保护期内仅靠 `CustomerService.isInProtectionPeriod` 应用层判重（第 203-224 行） | **并发抢报场景下两个事务同时通过判重→同时 insert 不会被 DB 阻断**，应增加 `UNIQUE(phone_hash, project_id) where status≠失效` 半唯一索引或乐观锁 |
| 乐观锁覆盖不全 | `CustomerPoolService.java` 第 154-157 行回收使用 `update_time` 乐观锁 ✓ | `CustomerService.createCustomer` 第 119 行 insert 无并发互斥；`CustomerDealService.createDeal` 第 70 行 update 无版本号检查 | 状态变更（reported→visited→deal）未走乐观锁；并发"同时录到访 + 录成交"会以最后写胜者收场 |
| 状态变更无审计 | 全文件 | 仅公海池领取 / 回收有 `customer_pool_event_log`（CustomerPoolEventLog） | 报备→到访→成交跳转无审计表，不利核账 / 复盘 |

**P0**：DB 唯一索引、乐观锁版本字段。
**P1**：抽 `CustomerStatusEnum` + 集中状态机校验（`CustomerStateMachine.canTransit(from,to)`）。

---

## 2. CustomerPoolService 公海回收并发安全

文件 `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/service/CustomerPoolService.java`

| 项 | 行号 | 现状 | 缺口 |
|---|---|---|---|
| 回收乐观锁 | 第 152-159 行（`update_time` 比对） | 防"回收同时被领取"双写竞争 ✓ | 但 `update_time` 精度依赖 MySQL `DATETIME(3)`，若库未启用毫秒会出现两条记录同 update_time 的并发漏判 |
| 分页跳跃 | 第 125-149 行 `while(true) selectPage(page, BATCH_SIZE)` | 如本批 update 失败但 page++ 推进 | 后台回退批次未做；建议改 `LIMIT BATCH_SIZE` + 不分页（因 update 后下次查询已剔除） |
| `claimFromPublicPool` 无乐观锁 | 第 191-224 行 | 方法仅 `selectById` + `setPoolType` + `updateById`（第 200, 209, 214 行） | **两个用户同时领同一个客户**：均通过 `customer.getPoolType() != POOL_PUBLIC` 校验后均 update → 后写者覆盖前者；事件日志会插两条 claim |
| `recycleToPublicPool` 不防重入 | 第 119 行 `@Transactional` | 同一时间多实例（K8s 多副本 + 调度） | Quartz `customerPoolRecycleTask` 每实例都触发；缺 redis 分布式锁或 Quartz `@DisallowConcurrentExecution` |
| 现有单测覆盖 | `src/test/java/.../customer/service/CustomerPoolServiceTest.java` + `CustomerPoolProperties.java` | jqwik property 覆盖 `shouldRecycle` 静态方法 ✓ | 缺：`claimFromPublicPool` 双线程竞争（mockito + 多线程或 `@Sql`）；缺 BATCH_SIZE 边界（>100、=0）；缺乐观锁失败重试 |

**P0**：`claimFromPublicPool` 加 `update ... where pool_type=1` 条件断言（行内 sql 而非 service 校验），且校验返回值≥1。
**P0**：分布式锁 / Quartz 单实例。
**P1**：补领取并发单测、回收 BATCH_SIZE 边界、乐观锁失败重试。

---

## 3. ProjectService 数据权限挂载完整性

| 文件 | 行号 | 缺口 |
|---|---|---|
| `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/project/mapper/ProjectMapper.java` | 第 1-13 行 | **空 BaseMapper，无 @DataScope**。所有项目查询（含联盟商/驻场可见项目）当前是全量返回 |
| `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/project/service/ProjectService.java` | 第 91-114 行 `pageProjects` | 直接调 `projectMapper.selectPage`，无范围过滤 |
| 同上 | 第 119-122 行 `getProject(Long id)` | 无权限校验：任意登录用户传任意 projectId 即可读 |
| 同上 | 第 206-218 行 `markExpiredProjects` | 后台任务，全表更新 ✓ 合理 |
| `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/project/mapper/ProjectCommissionRuleMapper.java` | 默认 BaseMapper | 无 @DataScope；非项目负责人也能读他项目佣金规则 |
| `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/mapper/CustomerVisitMapper.java` | 全文 | **无 @DataScope**。`CustomerController.listVisits(customerId)` (CustomerController.java:95) 不检查 customer 是否属于当前用户 |
| `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/mapper/CustomerDealMapper.java` | 全文 | **无 @DataScope**。同上风险（详情泄露） |
| `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/mapper/CustomerProjectMapper.java` | 默认 | 中间表，但 `CustomerService.pageCustomers` 第 186-188 行 `inSql("SELECT customer_id FROM customer_project WHERE project_id=" + query.getProjectId())` **是字符串拼接**，潜在 SQL 注入（DTO 是 Long 不易构造，但应改 `{0}` 占位符）|
| 现有 ✓ | `RealtyCustomerMapper.java:33,40` `AllianceMapper.java:32,39` | 已挂 @DataScope；需 RealtyDataScopeRegressionTest 覆盖驻场/渠道/联盟商三路径 |

**P0**：ProjectMapper / CustomerVisitMapper / CustomerDealMapper / ProjectCommissionRuleMapper 补 @DataScope（projectAlias）；getProject 加权限校验。
**P0**：`CustomerService` 第 187 行 SQL 拼接修为参数化 `${ }`（这里用的是 LambdaQueryWrapper.inSql；query.getProjectId() 类型为 Long 暂安全，但风格应统一）。
**P1**：补回归测试覆盖三角色三路径。

---

## 4. AttendanceServiceImpl（已确认归属任务 D，本节仅备查 + 抛单）

文件 `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/service/impl/AttendanceServiceImpl.java`

| 项 | 行号 | 现状 |
|---|---|---|
| 上班时间硬编码 | 第 42 行 `WORK_START_TIME = LocalTime.of(9, 0)` | 应从 `hr_shift` 表读取 |
| 下班时间硬编码 | 第 43 行 `WORK_END_TIME = LocalTime.of(18, 0)` | 同上 |
| 状态判定使用硬编码常量 | 第 52, 70, 198, 203 行 `clockTime.toLocalTime().isAfter(WORK_START_TIME)` | 不区分员工岗位/不同班次 |
| 地理位置校验 | 第 54, 72 行仅 `record.setClockInLocation(dto.getLocation())` | **无 GPS 防篡改**，前端传啥写啥；缺打卡半径校验、IP 反查 |
| 节假日 / 调休不耦合 | 全文件 | 缺工作日历表 |

**抛给任务 D**：班次表 `hr_shift` + AttendanceServiceImpl 改读班次 + 地理位置校验。本任务不动 hr 模块代码。

---

## 5. 客户手机号 AES + 唯一索引

| 项 | 文件 / 行号 | 现状 | 缺口 |
|---|---|---|---|
| AES 加解密 TypeHandler | `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/common/handler/PhoneEncryptTypeHandler.java` 第 25-109 行 | ECB/PKCS5Padding（默认）+ Base64 + AES-128 | **ECB 模式相同明文密文相同**，等于失去随机性，可被频次攻击；建议 GCM/CBC + IV |
| 默认密钥硬编码 | 第 28 行 `DEFAULT_KEY = "MarsRealty@2024!!"` | 走 `System.getProperty("realty.phone.encrypt.key")`，但默认值入库 | **生产应强制 Profile 校验**：未设置则启动失败 |
| 密钥 padding 截断 | 第 35-37 行 `keyBytes = new byte[16]`; copy `Math.min(raw.length, 16)` | 长 key 被截断，短 key 0 字节填充 | 不一致的填充策略；应使用 SHA-256 派生 |
| Customer.phone 列存 AES 密文 | `Customer.java` 第 40-41 行 `@TableField(typeHandler = PhoneEncryptTypeHandler.class)` | 写入加密 ✓ 读取自动解密 ✓ | `CustomerService.isInProtectionPeriod` 第 206 行 `eq(Customer::getPhone, phone)` 走 ParameterHandler 加密匹配 ✓（依赖 ECB 确定性，恰因这个原因没用 GCM） |
| 唯一索引 | `sql/V1__realty_init.sql` 第 117 行 `INDEX idx_customer_phone(phone(32))` | **非 UNIQUE**，仅前 32 字节索引（且密文长度可能 >32 截断） | **重复报备防御靠应用层**（CustomerService.isInProtectionPeriod），DB 没兜底 |
| 缺 phone_hash 列 | `customer` 表 | 无 SHA-256 hash 列 | 推荐：`phone_hash CHAR(64)` + `UNIQUE(phone_hash, project_id)`（保护期版） |
| `phone_masked` 唯一性 | Customer.java 第 46 行 | 仅展示用，不能作为索引 | OK |

**P0**：上唯一索引（`phone_hash` + `project_id`），AES 切到 GCM 或先在 hash 列做唯一约束（密文继续 ECB）。
**P0**：生产 Profile 强制 `realty.phone.encrypt.key`。
**P1**：派生密钥（SHA-256）+ IV 显式持久化。

---

## 6. V4.0 缺口（PRD §闭环③ CRM 通用化）

| 缺口 | 现状 | 落地动作 |
|---|---|---|
| **lead 独立实体** | 当前 `Customer`（Customer.java）兼线索/客户。无 `lead` 表 | 新增 `lead` 表 + `LeadService`；新增 `lead_id → customer_id` 转化字段；保留 customer 不破坏向后兼容 |
| **客户自定义字段（EAV）** | 当前 Customer 主表混入房产专属字段：`visitCount`(L51) `allianceId`(L61) `agentName`(L66) `agentPhone`(L71) `dealProbability`(L96) `creatorId`(L101) `protectionExpireTime`(L86) | 新增 `custom_field_def` + `custom_field_value`；房产字段迁视图 `customer_realty_ext`，主表标 `@Deprecated` |
| **跟进多媒体** | `CustomerVisit` 仅有 `remark`（CustomerVisit.java 第 47 行）；`sql/V1__realty_init.sql` 第 144-159 行 customer_visit 表无 media 字段 | Flyway V42__customer_visit_media.sql：补 `media_type`(0/1/2 文/图/语)、`media_urls JSON`、`voice_duration INT` |
| **状态机与池子缺独立 follow_up 实体** | `lastFollowTime` 仅是 Customer 列（L91） | follow-up 应独立成表，方便多媒体跟进、时间轴回放 |
| **无 stage / pipeline 概念** | Customer.status 仅 1/2/3 三态 | V4.0 通用 CRM 应支持自定义 stage 配置 |

---

## 7. Excel 导入导出

| 项 | 现状 | 缺口 |
|---|---|---|
| 整个 sales 域 EasyExcel 引入 | grep `EasyExcel` in `pengcheng-core/pengcheng-realty` 与 `pengcheng-api` → 无命中 | **完全缺失**。客户批量报备 / 项目批量录入均不可用 |
| CustomerController.create 仅单条 | `CustomerController.java:56-61` | 缺 `POST /admin/customer/import`（multipart） + `GET /admin/customer/template` |
| 缺失败行反馈 | - | 需 `ImportResultVO{successCount, failures: [{row, message}]}` |
| 导出 | - | 缺 `GET /admin/customer/export`（分页查询条件 -> EasyExcel 流式写） |

**P2**：引入 EasyExcel，统一 ImportResultVO；至少覆盖 customer / alliance / project。

---

## 8. 跨模块抛单（越界发现，本任务不修）

| 发现于本任务 | 归属任务 | 描述 | 文件 / 行号 |
|---|---|---|---|
| AttendanceServiceImpl WORK_START/END_TIME 硬编码 | **任务 D（HR）** | 9:00/18:00 写死，需 `hr_shift` 表 + 班次读取；地理位置校验全缺 | `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/service/impl/AttendanceServiceImpl.java:42-43, 54, 72` |
| `customer_deal` / `commission` / `payment` 联动 | **任务 C（财务）** | CustomerDealService.createDeal 后下游佣金计算未在销售域；deal 状态 `signStatus / onlineSignStatus / filingStatus / loanStatus / paymentStatus` 与财务模块共用 | `pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/service/CustomerDealService.java:54-66, 78-103` |
| MCP 控制器零权限（已知 P0） | 任务 E（AI） | 与本任务无直接交集，仅复述 | （PROGRESS.md 已登记）|
| `pengcheng-starter/.../db/migration/V42__meeting_calendar_api.sql` 已占用 V42 号位 | **任务 0（统筹）** | 销售域计划用 V42 写 customer_visit media；已被会议日历 API 占用 | `pengcheng-starter/src/main/resources/db/migration/V42__meeting_calendar_api.sql` —— 销售域 Flyway 应改为 V43+ |

---

## 9. 优先级汇总

### P0（阻塞 V4.0 上线 / 安全 / 数据正确性）
1. `customer` 表 phone 缺唯一索引（`sql/V1__realty_init.sql:117`），并发抢报漏防（CustomerService.java:90-95, 203-224）
2. `claimFromPublicPool` 无 DB 级互斥（CustomerPoolService.java:191-224），双人同领同客户会双中
3. `recycleToPublicPool` 无分布式锁（CustomerPoolService.java:119, CustomerPoolRecycleTask.java:28），多副本时重复执行
4. ProjectMapper / CustomerVisitMapper / CustomerDealMapper / ProjectCommissionRuleMapper 全部缺 @DataScope（4 个 mapper），项目 / 跟进 / 成交数据跨权限可见
5. `ProjectService.getProject(id)` 无所有权校验（ProjectService.java:119-122）
6. AES ECB 模式 + 默认密钥硬编码（PhoneEncryptTypeHandler.java:28, 78-90），生产 Profile 应强制密钥配置
7. `customer_visit` 表 media_type / media_urls / voice_duration 缺失（PRD §闭环③ 必备），Flyway 号位需让出 V42

### P1（影响 V4.0 体验 / 重构必要）
8. 抽 `CustomerStatusEnum` + `CustomerStateMachine` 集中状态机（消除 4 个 service 内的 magic number）
9. lead 独立表 + LeadService + 转客户接口（PRD §闭环③）
10. `custom_field_def` / `custom_field_value` EAV 模型 + Customer 房产专属字段迁 `customer_realty_ext` 视图（Customer.java:51, 61, 66, 71, 86, 96, 101）
11. 状态变更审计表（reported→visited→deal 全链路）
12. 补 RealtyDataScopeRegressionTest 三路径回归（驻场 / 渠道 / 联盟商）

### P2（体验 / 性能）
13. EasyExcel 导入导出（customer / alliance / project）+ 失败行反馈
14. EXPLAIN customer/customer_visit 高频查询，建议组合索引（pool_type+last_follow_time、pool_type+create_time）
15. PhoneEncryptTypeHandler 切 GCM + SHA-256 派生 + IV 显式存储

---

## 10. 现状一览（量化）

| 维度 | 数字 |
|---|---|
| 销售域 Mapper 总数 | 9（含 commission/payment/receivable 不在本任务） |
| 销售域 Mapper 已挂 @DataScope | 2（RealtyCustomerMapper、AllianceMapper） |
| 销售域 Mapper 缺 @DataScope（本任务范围） | 4（ProjectMapper、ProjectCommissionRuleMapper、CustomerVisitMapper、CustomerDealMapper） |
| 销售域 Service 单测文件 | 4（CustomerServiceTest、CustomerVisitServiceTest、CustomerDealServiceTest、CustomerPoolServiceTest）+ jqwik property 5 |
| 现有 Flyway 最高号位 | V42（meeting_calendar_api，被占用） |
| Customer 主表房产专属字段 | 6 个（visitCount, allianceId, agentName, agentPhone, dealProbability, creatorId） |
| AES 模式 | ECB（确定性，因应用层判重依赖密文相等） |
| customer.phone 索引 | 普通 INDEX(phone(32))，**非 UNIQUE** |

诊断完毕，等待用户确认进入阶段 2。
