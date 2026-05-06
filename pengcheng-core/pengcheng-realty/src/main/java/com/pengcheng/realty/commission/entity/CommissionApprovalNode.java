package com.pengcheng.realty.commission.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 佣金审批节点流水（4 节点：业务员→主管→财务→放款）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("commission_approval_node")
public class CommissionApprovalNode extends BaseEntity {

    /** 节点类型 */
    public static final int NODE_SUBMIT = 10;     // 业务员发起
    public static final int NODE_LEAD = 20;       // 主管节点
    public static final int NODE_FINANCE = 30;    // 财务节点
    public static final int NODE_PAY = 40;        // 放款节点

    /** 审批结果 */
    public static final int RESULT_PASS = 1;
    public static final int RESULT_REJECT = 2;
    public static final int RESULT_RETURN_PREV = 3;  // 退回上一节点

    /** 佣金主表 ID */
    private Long commissionId;

    /** 节点类型：10/20/30/40 */
    private Integer nodeType;

    /** 节点顺序 1/2/3/4（生成时按发生顺序计数） */
    private Integer nodeOrder;

    /** 操作人 ID */
    private Long actorId;

    /** 操作人名称（冗余便于审计） */
    private String actorName;

    /** 审批结果：1-通过 2-驳回 3-退回上一节点 */
    private Integer result;

    /** 备注/驳回原因 */
    private String remark;

    /** 操作时间 */
    private LocalDateTime actedAt;
}
