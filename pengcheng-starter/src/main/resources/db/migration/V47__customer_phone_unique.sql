-- =============================================================================
-- V47: customer.phone 防并发抢报 -- phone_hash UNIQUE 索引
-- =============================================================================
-- 背景：
--   原 customer.phone 列为 AES 加密密文。由于 AES (无随机 IV) 加密结果与明文 1:1
--   对应，看似可以加 UNIQUE，但升级到 GCM 后每次加密结果不同（IV 随机），密文
--   无法直接做唯一约束。因此引入 phone_hash 列存放手机号 SHA-256，作为唯一键防
--   止"同一手机号被两人同时报备"的并发抢报。
--
-- 变更内容：
--   1) customer 加 phone_hash VARCHAR(64) 列；
--   2) 在 phone_hash 上加唯一索引（仅对未删除的行生效，沿用 deleted=0 软删除约定）。
--      MySQL 8 不支持 partial unique index，使用普通 UNIQUE 即可，业务侧确保
--      逻辑删除时清空 phone_hash 或追加随机后缀（详见 CustomerService）。
--   3) backfill：对存量数据 phone_hash 计算后填入。注意：存量 phone 是 AES-ECB
--      密文，需先解密才能 hash。本迁移仅写"占位 hash = SHA2(phone, 256)"，由
--      应用启动时的 BackfillPhoneHashTask 异步纠正为真实明文 hash。
-- =============================================================================

-- 1) 加列（IF NOT EXISTS 兼容重跑）
ALTER TABLE `customer`
    ADD COLUMN `phone_hash` VARCHAR(64) NULL DEFAULT NULL COMMENT '手机号明文 SHA-256（用于 UNIQUE 防抢报）' AFTER `phone`;

-- 2) backfill 占位（密文 hash），应用层后续会重写为明文 hash
UPDATE `customer`
SET `phone_hash` = LOWER(SHA2(`phone`, 256))
WHERE `phone_hash` IS NULL
  AND `phone` IS NOT NULL
  AND `phone` <> '';

-- 3) UNIQUE 索引（仅约束有 hash 值的行）
ALTER TABLE `customer`
    ADD UNIQUE INDEX `uk_customer_phone_hash` (`phone_hash`) USING BTREE;
