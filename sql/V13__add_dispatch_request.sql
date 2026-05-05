-- ----------------------------
-- V13: 新增「派车申请」表（V1.1 加塞模块）
--
-- 业务背景：
--   联盟商/公司员工申请第三方车辆接送客户。
--   无车辆库 / 无冲突校验，单审批流。
--
-- 字段契约见后端 com.pengcheng.hr.dispatch.entity.DispatchRequest。
-- 状态值：0=待审批 1=通过 2=驳回
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dispatch_request` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` BIGINT NOT NULL COMMENT '申请人ID',
  `use_time_start` DATETIME NOT NULL COMMENT '用车开始时间',
  `use_time_end` DATETIME NOT NULL COMMENT '用车结束时间',
  `start_location` VARCHAR(255) NOT NULL COMMENT '起点',
  `end_location` VARCHAR(255) NOT NULL COMMENT '终点',
  `customer_name` VARCHAR(50) NULL DEFAULT NULL COMMENT '客户姓名（可脱敏）',
  `customer_phone` VARCHAR(20) NULL DEFAULT NULL COMMENT '客户手机号',
  `customer_count` INT NULL DEFAULT 1 COMMENT '乘车人数',
  `purpose` VARCHAR(50) NULL DEFAULT NULL COMMENT '用车事由（带看/接机/送站/其他）',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '备注',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '审批状态：0=待审批 1=通过 2=驳回',
  `approver_id` BIGINT NULL DEFAULT NULL COMMENT '审批人ID',
  `approve_time` DATETIME NULL DEFAULT NULL COMMENT '审批时间',
  `approve_remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '审批意见',
  `create_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `create_by` BIGINT NULL DEFAULT NULL COMMENT '创建人',
  `update_by` BIGINT NULL DEFAULT NULL COMMENT '更新人',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '删除标识(0-未删除 1-已删除)',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='派车申请记录（V1.1）';
