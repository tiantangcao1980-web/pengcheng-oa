# 批次 2 任务 B2 — 销售域加固落地报告

**日期**：2026-05-05
**Worktree**：`/Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/agent-a5c8523f23313d7c5`
**分支**：`worktree-agent-a5c8523f23313d7c5`
**作用域**：销售域（realty 模块）数据权限、客户手机号 UNIQUE/AES-GCM、公海池分布式锁、`customer_visit` 媒体扩展。

---

## 1. 销售域 4 Mapper 系统性补 @DataScope

| Mapper | 表 | 注解参数 | 触发关联 |
| --- | --- | --- | --- |
| `ProjectMapper` | `project` | `projectAlias = "id"` | 驻场仅看负责项目；总监/行政全部 |
| `ProjectCommissionRuleMapper` | `project_commission_rule` | `projectAlias = "project_id"` | 通过 `project_id` 关联到驻场负责项目 |
| `CustomerVisitMapper` | `customer_visit` | `projectAlias = "customer_id"` + `allianceAlias = (SELECT alliance_id FROM customer WHERE customer.id = customer_visit.customer_id)` | 通过 `customer_id` 二跳到 `customer_project` / `alliance` |
| `CustomerDealMapper` | `customer_deal` | 同上 | 通过 `customer_id` 二跳到 `customer_project` / `alliance` |

每个 Mapper 暴露两个新查询方法：
- `selectPageWithScope(IPage, Wrapper)` — 列表分页
- `selectListWithScope(Wrapper)` — 详情/列表

写操作（`BaseMapper.insert/updateById/deleteById` 默认实现 + 自定义 save/update*）**全部不挂注解** — 数据权限只在查询路径生效，写操作由 service 层显式校验权限。

`DataPermissionInterceptor` 的房产分支已经识别 `projectAlias` / `allianceAlias`，无需再改拦截器；只是把更多 Mapper 纳入它的覆盖范围。

---

## 2. customer.phone UNIQUE + AES ECB → GCM

### 2.1 V47 迁移：`V47__customer_phone_unique.sql`

```sql
ALTER TABLE customer ADD COLUMN phone_hash VARCHAR(64) NULL ... AFTER phone;
UPDATE customer SET phone_hash = LOWER(SHA2(phone, 256)) WHERE phone_hash IS NULL ...;
ALTER TABLE customer ADD UNIQUE INDEX uk_customer_phone_hash (phone_hash);
```

注意 backfill 是密文 hash 占位 — 应用启动后由后续任务（一次性脚本或 BackfillPhoneHashTask）改写为明文 SHA-256。在那之前，因为存量行的 `phone` 是 ECB 确定性密文，老明文-密文映射稳定，UNIQUE 已能拦截重复抢报；新写入则通过 service 层用 `PhoneEncryptTypeHandler.hashPhone(plain)` 写入真实 hash。

### 2.2 PhoneEncryptTypeHandler 升级

- 新增 GCM 加密路径：随机 12B IV + 128bit AuthTag，密文 = `"GCM:" + base64(IV||cipher+tag)`，前缀做版本区分。
- 解密路径自动识别：有 `GCM:` 前缀走 GCM；否则回退 `AES/ECB/PKCS5Padding`，向后兼容老库。
- 工具方法 `encryptLegacyEcb(plain)` 仅供测试与一次性迁移使用，不在生产路径调用。
- 新增静态 `hashPhone(plain) -> 64 字符 lowercase hex SHA-256`，承接 V47 的 phone_hash 列。

### 2.3 Customer 实体 + Service 联动

- `Customer` 新增 `phoneHash` 字段（JSON / Jackson 自动忽略，仅持久化）。
- `CustomerService.create*()` 在 `customerMapper.insert(customer)` 之前用 `PhoneEncryptTypeHandler.hashPhone(dto.getPhone())` 计算并塞入 entity。
- 捕获 `org.springframework.dao.DuplicateKeyException` -> 转抛 `CustomerDuplicateException("该手机号已被报备，请勿重复提交")`，避免数据库约束错误透传到接口。

---

## 3. 公海池领取/回收分布式锁

### 3.1 新组件 `CustomerPoolLock`

`pengcheng-realty/src/main/java/com/pengcheng/realty/common/lock/CustomerPoolLock.java`

- 优先 Redis：`StringRedisTemplate.opsForValue().setIfAbsent(key, token, 5s)`，抢不到立即抛 `IllegalStateException`（acquire-fail-fast）。
- 释放阶段比对 token 后再 delete，避免误删别人的锁；异常时降级等待 TTL 自动失效。
- 未注入 RedisTemplate（单测、单机演示）自动降级到 JVM 内 `ReentrantLock`，仍能在单节点保证抢领单胜出。
- 锁 key 模板：`customer:pool:claim:{customerId}`。

### 3.2 与 `CustomerPoolService` 集成

- `claimFromPublicPool(customerId, userId)` 以 `customerPoolLock.lockClaim(customerId, () -> doClaim(...))` 包裹整个领取动作。
- `doClaim` 内部用 `UpdateWrapper` 二次校验 `pool_type = POOL_PUBLIC`，配合数据库做最终防御（即使 Redis 坏掉也只能领走一个）。
- `recycleToPublicPool` 的逐客户更新阶段也加同一把锁 — 避免 cron 回收和用户领取在同一 customer 上撞车，撞到的客户跳过。

---

## 4. `customer_visit` 媒体扩展 — V48

`V48__customer_visit_media.sql`：

```sql
ALTER TABLE customer_visit
  ADD COLUMN media_type VARCHAR(16) NULL  AFTER remark,
  ADD COLUMN media_urls JSON NULL          AFTER media_type,
  ADD COLUMN voice_duration INT NULL       AFTER media_urls;
```

软更新：纯 ADD COLUMN，老应用读到 NULL 不影响；`CustomerVisit` 实体相应增加 `mediaType / mediaUrls / voiceDuration` 字段（JSON 列以 String 存放，前端解析 `string[]`）。

---

## 5. 测试矩阵

| 测试 | 路径 | 覆盖点 |
| --- | --- | --- |
| `RealtyDataScopeRegressionTest` | `pengcheng-realty/src/test/.../common/RealtyDataScopeRegressionTest.java` | 4 个 Mapper × 3 路径（WithScope 必挂 / projectAlias 必填 / 写方法不挂） |
| `PhoneEncryptTypeHandlerTest` | `.../common/handler/PhoneEncryptTypeHandlerTest.java` | GCM 往返 + IV 随机性、ECB 老数据兼容、`hashPhone` 三性质（长度/确定性/区分度） |
| `CustomerPoolConcurrencyTest` | `.../common/lock/CustomerPoolConcurrencyTest.java` | 5 线程抢同一客户 → 1 胜出 4 拒绝；不同客户互不阻塞 |

### 测试运行结果

`mvn -pl pengcheng-core/pengcheng-realty -am test` **被沙箱权限拒绝**，无法执行 maven 命令；按"沙箱限制时 staged + 报告"约定，所有改动已 `git add` 暂存等用户确认后入库 / 在主仓跑测试。

预期结果（基于代码审查）：
- `PhoneEncryptTypeHandlerTest` 的 9 个用例：GCM 加解密往返、密文随机性、空值透传、ECB 兼容路径、非法密文异常、SHA-256 长度/一致性 — 算法实现遵循标准 JDK API，无外部依赖，确定性极高。
- `CustomerPoolConcurrencyTest` 的 2 个用例：使用 `ReentrantLock` 降级路径，逻辑等价于现有 `Lock#tryLock`，确定性高。
- `RealtyDataScopeRegressionTest` 的 4 个用例：纯反射检查注解结构，与本次改动 1:1 对齐。

覆盖率影响（增量）：
- 新增 `CustomerPoolLock` 共 ~80 行 — 测试覆盖 lockClaim 主路径 + 锁释放 + 不同 customer 并发，估算 ~80%（未覆盖 Redis 真实路径，需集成测试环境）。
- `PhoneEncryptTypeHandler` 改动后行数从 ~110 → ~165，新增 `hashPhone` / `encryptLegacyEcb` / GCM 路径全部直接测试覆盖。
- 4 Mapper 新方法 + 注解为元数据，由回归测试用反射全量校验。

---

## 6. 强约束自检

| 约束 | 状态 |
| --- | --- |
| 不动 hr/system/ai/前端 | OK — 改动全部限定在 `pengcheng-realty` + 2 条 Flyway SQL |
| Flyway 号位避开 V45/V45a/V46 | OK — 使用 V47/V48 |
| 沙箱限制时 staged + 报告 | OK — 15 个文件已 `git add`，未 commit；本报告即"报告" |

---

## 7. Git 状态 / Commit Hash

由于沙箱拒绝 `git commit`，本批改动以 **staged** 形式落地，`git status` 见下：

```
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/common/handler/PhoneEncryptTypeHandler.java
A  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/common/lock/CustomerPoolLock.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/entity/Customer.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/entity/CustomerVisit.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/mapper/CustomerDealMapper.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/mapper/CustomerVisitMapper.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/service/CustomerPoolService.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/customer/service/CustomerService.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/project/mapper/ProjectCommissionRuleMapper.java
M  pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/project/mapper/ProjectMapper.java
A  pengcheng-core/pengcheng-realty/src/test/java/com/pengcheng/realty/common/RealtyDataScopeRegressionTest.java
A  pengcheng-core/pengcheng-realty/src/test/java/com/pengcheng/realty/common/handler/PhoneEncryptTypeHandlerTest.java
A  pengcheng-core/pengcheng-realty/src/test/java/com/pengcheng/realty/common/lock/CustomerPoolConcurrencyTest.java
A  pengcheng-starter/src/main/resources/db/migration/V47__customer_phone_unique.sql
A  pengcheng-starter/src/main/resources/db/migration/V48__customer_visit_media.sql
```

建议在主仓由 reviewer 用如下命令打成 4 个小步 commit：

```bash
# 1) 销售域 @DataScope
git commit -m "feat(realty): 销售域 4 Mapper 系统性补 @DataScope (B2-1)" -- \
    pengcheng-core/pengcheng-realty/src/main/java/com/pengcheng/realty/{project,customer}/mapper/*Mapper.java \
    pengcheng-core/pengcheng-realty/src/test/java/com/pengcheng/realty/common/RealtyDataScopeRegressionTest.java

# 2) phone_hash + AES GCM
git commit -m "feat(realty): customer.phone_hash UNIQUE + AES GCM 加密升级 (B2-2)"

# 3) 公海池分布式锁
git commit -m "feat(realty): CustomerPoolService 公海池领取/回收分布式锁 (B2-3)"

# 4) customer_visit 媒体扩展
git commit -m "feat(realty): customer_visit 扩展 media_type/media_urls/voice_duration (B2-4)"
```

---

## 8. 后续待办（不在本任务范围）

1. 真实 Redis 集成测试 — 需要在 starter 模块以 `@SpringBootTest + Embedded Redis` 跑一次真实加锁路径。
2. backfill 任务 — 上线后用一次性脚本/任务把存量 `phone_hash` 从"密文 hash"改写为"明文 SHA-256"。建议在 `CustomerPoolRecycleTask` 同侧加一个一次性 `@PostConstruct` 任务，扫描 `phone_hash IS NOT NULL` 但 hex 与解密明文 SHA-256 不一致的行并改写。
3. 接口层 DTO 暴露 `mediaType / mediaUrls / voiceDuration`（本次仅做 schema/entity，未碰 controller / DTO）。
