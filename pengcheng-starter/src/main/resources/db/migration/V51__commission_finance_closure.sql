-- ====================================================================
-- V51 · 任务 C 财务域闭环
-- 关联：doc/audit/finance-checklist.md
--   §11-P0-#3  commission(deal_id) UNIQUE 索引（月末 cron 幂等保护）
--   §11-P1-#5  五层计算链补全（扣费层 / 税层 / 分账明细表）
--   §11-P1-#6  4 节点审批流（业务员→主管→财务→放款）
--   §11-P2-#9  失败台账 commission_create_failed
-- ====================================================================

-- ----------------------------------------------------------------
-- 1) commission 表扩列：扣费层 / 税层 / 4 节点审批
--    旧 audit_status 1/2/3 三态保留，向后扩 10/11/20/21/30/31/40 多态。
--    旧字段不动；新字段全部 NULL DEFAULT，旧数据无须 backfill。
-- ----------------------------------------------------------------
ALTER TABLE `commission`
    ADD COLUMN `tax_amount` DECIMAL(12,2) NULL DEFAULT NULL COMMENT '个税扣减金额（税层）'             AFTER `platform_fee`,
    ADD COLUMN `tax_rate` DECIMAL(8,4) NULL DEFAULT NULL COMMENT '个税税率（如 0.20 = 20%）'           AFTER `tax_amount`,
    ADD COLUMN `vat_amount` DECIMAL(12,2) NULL DEFAULT NULL COMMENT '增值税金额（税层）'                AFTER `tax_rate`,
    ADD COLUMN `deduction_amount` DECIMAL(12,2) NULL DEFAULT NULL COMMENT '扣费金额（履约保证金 / 退款返佣等）' AFTER `vat_amount`,
    ADD COLUMN `deduction_reason` VARCHAR(255) NULL DEFAULT NULL COMMENT '扣费原因'                   AFTER `deduction_amount`,
    ADD COLUMN `approval_node` TINYINT NULL DEFAULT NULL COMMENT '当前审批节点：10-待主管 11-主管驳 20-待财务 21-财务驳 30-待放款 40-已放款' AFTER `audit_time`,
    ADD COLUMN `approval_node_updated_at` DATETIME NULL DEFAULT NULL COMMENT '当前节点最后变更时间'   AFTER `approval_node`;

-- ----------------------------------------------------------------
-- 2) commission(deal_id) 唯一约束 — 月末 cron 幂等保护
--    考虑软删除：复用 (deal_id, deleted) 组合避免删除后重建无法插入
--    fail-safe：先删除可能存在的旧索引，再重建；存量重复数据先取最早一条保留
-- ----------------------------------------------------------------
-- 2.1 backfill：对同一 deal_id 存在多条 deleted=0 记录的，仅保留最早创建一条，其余软删除
UPDATE `commission` c
JOIN (
    SELECT MIN(id) AS keep_id, deal_id
    FROM `commission`
    WHERE deleted = 0
    GROUP BY deal_id
    HAVING COUNT(*) > 1
) dup ON c.deal_id = dup.deal_id AND c.id <> dup.keep_id AND c.deleted = 0
SET c.deleted = 1,
    c.audit_remark = CONCAT(IFNULL(c.audit_remark, ''), '【V51 自动清理：保留最早一条 deal_id 重复记录 ', dup.keep_id, '】');

-- 2.2 加唯一索引（保留旧 idx_comm_deal_id 不变，避免影响其他查询）
ALTER TABLE `commission`
    ADD UNIQUE INDEX `uk_commission_deal_id_active` (`deal_id`, `deleted`) USING BTREE;

-- ----------------------------------------------------------------
-- 3) commission_split_detail · 分账明细行
--    五层中的"分账层"展开：每条 commission 可拆 N 行：业务员/主管/财务/平台/扣费/税
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `commission_split_detail` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `commission_id` BIGINT NOT NULL COMMENT '佣金ID',
    `share_type` VARCHAR(32) NOT NULL COMMENT '分账类型：SALES/LEAD/FINANCE/PLATFORM/DEDUCTION/TAX',
    `share_target_id` BIGINT NULL DEFAULT NULL COMMENT '收款方ID（user_id 或 alliance_id；TAX/PLATFORM 可空）',
    `share_target_name` VARCHAR(128) NULL DEFAULT NULL COMMENT '收款方名称（冗余便于报表）',
    `amount` DECIMAL(12,2) NOT NULL COMMENT '分账金额（含正负，扣费/税为负）',
    `rate` DECIMAL(8,4) NULL DEFAULT NULL COMMENT '分账比例（参与计算时记录依据）',
    `remark` VARCHAR(255) NULL DEFAULT NULL COMMENT '备注',
    `create_by` BIGINT NULL DEFAULT NULL COMMENT '创建人',
    `create_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`) USING BTREE,
    INDEX `idx_csd_commission_id` (`commission_id`) USING BTREE,
    INDEX `idx_csd_share_type` (`share_type`) USING BTREE,
    INDEX `idx_csd_target` (`share_target_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '佣金分账明细表（五层）' ROW_FORMAT = DYNAMIC;

-- ----------------------------------------------------------------
-- 4) commission_approval_node · 4 节点审批流水
--    与 payment_approval 同构：每个节点一行，按 node_order 串成 timeline
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `commission_approval_node` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `commission_id` BIGINT NOT NULL COMMENT '佣金ID',
    `node_type` TINYINT NOT NULL COMMENT '节点类型：10-业务员发起 20-主管 30-财务 40-放款',
    `node_order` INT NOT NULL DEFAULT 0 COMMENT '节点顺序（1/2/3/4）',
    `actor_id` BIGINT NULL DEFAULT NULL COMMENT '操作人ID',
    `actor_name` VARCHAR(64) NULL DEFAULT NULL COMMENT '操作人名称（冗余便于审计）',
    `result` TINYINT NULL DEFAULT NULL COMMENT '审批结果：1-通过 2-驳回 3-退回上一节点',
    `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '备注/驳回原因',
    `acted_at` DATETIME NULL DEFAULT NULL COMMENT '操作时间',
    `create_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`) USING BTREE,
    INDEX `idx_can_commission_id` (`commission_id`) USING BTREE,
    INDEX `idx_can_node_order` (`commission_id`, `node_order`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '佣金审批节点流水（4 节点）' ROW_FORMAT = DYNAMIC;

-- ----------------------------------------------------------------
-- 5) commission_create_failed · 自动结算失败台账
--    finance-checklist §2 月末 cron 失败重跑：以 dealId 为主键避免重复台账
-- ----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `commission_create_failed` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `deal_id` BIGINT NOT NULL COMMENT '关联成交ID',
    `batch_no` VARCHAR(64) NOT NULL COMMENT '本次扫描批次号（yyyyMMdd-uuid8）',
    `failure_reason` VARCHAR(500) NOT NULL COMMENT '失败原因（客户不存在/无项目/无规则/计算失败/其他）',
    `last_attempt_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次尝试时间',
    `attempt_count` INT NOT NULL DEFAULT 1 COMMENT '累计尝试次数',
    `resolved` TINYINT NOT NULL DEFAULT 0 COMMENT '是否已修复（1=已生成佣金）',
    `create_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`) USING BTREE,
    UNIQUE INDEX `uk_ccf_deal_id` (`deal_id`) USING BTREE,
    INDEX `idx_ccf_resolved` (`resolved`) USING BTREE,
    INDEX `idx_ccf_batch_no` (`batch_no`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '佣金自动结算失败台账' ROW_FORMAT = DYNAMIC;
