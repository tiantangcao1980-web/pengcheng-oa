package com.pengcheng.realty.commission.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 佣金主表实体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("commission")
public class Commission extends BaseEntity {

    /**
     * 关联成交记录ID
     */
    private Long dealId;

    /**
     * 项目ID
     */
    private Long projectId;

    /**
     * 联盟商ID
     */
    private Long allianceId;

    /**
     * 应收佣金
     */
    private BigDecimal receivableAmount;

    /**
     * 应结佣金
     */
    private BigDecimal payableAmount;

    /**
     * 公司平台费
     */
    private BigDecimal platformFee;

    /**
     * 审核状态：1-待审核 2-审核通过 3-审核驳回（旧字段，保持向后兼容）
     */
    private Integer auditStatus;

    /**
     * 审核备注
     */
    private String auditRemark;

    /**
     * 审核人ID
     */
    private Long auditorId;

    /**
     * 审核时间
     */
    private LocalDateTime auditTime;

    // ==================== 五层计算链（V51） ====================

    /** 个税金额（税层） */
    private BigDecimal taxAmount;

    /** 个税税率（如 0.20 = 20%） */
    private BigDecimal taxRate;

    /** 增值税金额（税层） */
    private BigDecimal vatAmount;

    /** 扣费金额（履约保证金 / 退款返佣 等） */
    private BigDecimal deductionAmount;

    /** 扣费原因 */
    private String deductionReason;

    // ==================== 4 节点审批流（V51） ====================

    /**
     * 当前审批节点：
     * 10-PENDING_LEAD 待主管 / 11-LEAD_REJECTED 主管驳
     * 20-PENDING_FINANCE 待财务 / 21-FINANCE_REJECTED 财务驳
     * 30-APPROVED_PAY 待放款 / 40-PAID 已放款
     */
    private Integer approvalNode;

    /** 当前节点最后变更时间 */
    private LocalDateTime approvalNodeUpdatedAt;
}
