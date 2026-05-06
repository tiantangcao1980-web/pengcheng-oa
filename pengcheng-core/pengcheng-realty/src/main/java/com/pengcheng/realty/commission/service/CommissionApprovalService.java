package com.pengcheng.realty.commission.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pengcheng.realty.commission.entity.Commission;
import com.pengcheng.realty.commission.entity.CommissionApprovalNode;
import com.pengcheng.realty.commission.mapper.CommissionApprovalNodeMapper;
import com.pengcheng.realty.commission.mapper.CommissionMapper;
import com.pengcheng.realty.common.exception.ApprovalFlowException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 佣金审批 4 节点服务（业务员→主管→财务→放款）。
 * <p>
 * 与旧 {@link CommissionService#auditCommission} 解耦，按节点状态机推进：
 * <pre>
 *   create  → approval_node = NULL（旧 audit_status=1 待审核）
 *   submit  → PENDING_LEAD(10)
 *   lead 通过 → PENDING_FINANCE(20)
 *   lead 驳回 → LEAD_REJECTED(11)
 *   finance 通过 → APPROVED_PAY(30)
 *   finance 驳回 → FINANCE_REJECTED(21)
 *   pay 完成 → PAID(40)
 *   退回上一节点 → 回到上一节点 PENDING 态
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommissionApprovalService {

    /** 审批节点状态常量（写入 commission.approval_node） */
    public static final int PENDING_LEAD = 10;
    public static final int LEAD_REJECTED = 11;
    public static final int PENDING_FINANCE = 20;
    public static final int FINANCE_REJECTED = 21;
    public static final int APPROVED_PAY = 30;
    public static final int PAID = 40;

    private final CommissionMapper commissionMapper;
    private final CommissionApprovalNodeMapper approvalNodeMapper;

    /**
     * 业务员发起：从初始状态进入 PENDING_LEAD。
     */
    @Transactional
    public void submit(Long commissionId, Long actorId, String actorName) {
        Commission commission = require(commissionId);
        if (commission.getApprovalNode() != null && commission.getApprovalNode() >= PENDING_LEAD) {
            throw new ApprovalFlowException("佣金已在审批流程中，不能重复发起");
        }
        writeNode(commissionId, CommissionApprovalNode.NODE_SUBMIT, actorId, actorName,
                CommissionApprovalNode.RESULT_PASS, "业务员发起");
        updateApprovalNode(commission, PENDING_LEAD);
    }

    /**
     * 主管节点审批。
     */
    @Transactional
    public void approveByLead(Long commissionId, Long actorId, String actorName,
                               boolean pass, String remark) {
        Commission commission = require(commissionId);
        if (!equals(commission.getApprovalNode(), PENDING_LEAD)) {
            throw new ApprovalFlowException("当前佣金不在主管节点，无法审批：node=" + commission.getApprovalNode());
        }
        if (!pass && (remark == null || remark.isBlank())) {
            throw new IllegalArgumentException("驳回时必须填写原因");
        }
        writeNode(commissionId, CommissionApprovalNode.NODE_LEAD, actorId, actorName,
                pass ? CommissionApprovalNode.RESULT_PASS : CommissionApprovalNode.RESULT_REJECT, remark);
        updateApprovalNode(commission, pass ? PENDING_FINANCE : LEAD_REJECTED);
    }

    /**
     * 财务节点审批。
     */
    @Transactional
    public void approveByFinance(Long commissionId, Long actorId, String actorName,
                                  boolean pass, String remark) {
        Commission commission = require(commissionId);
        if (!equals(commission.getApprovalNode(), PENDING_FINANCE)) {
            throw new ApprovalFlowException("当前佣金不在财务节点，无法审批：node=" + commission.getApprovalNode());
        }
        if (!pass && (remark == null || remark.isBlank())) {
            throw new IllegalArgumentException("驳回时必须填写原因");
        }
        writeNode(commissionId, CommissionApprovalNode.NODE_FINANCE, actorId, actorName,
                pass ? CommissionApprovalNode.RESULT_PASS : CommissionApprovalNode.RESULT_REJECT, remark);
        updateApprovalNode(commission, pass ? APPROVED_PAY : FINANCE_REJECTED);
    }

    /**
     * 放款节点：标记为 PAID。
     */
    @Transactional
    public void markPaid(Long commissionId, Long actorId, String actorName, String remark) {
        Commission commission = require(commissionId);
        if (!equals(commission.getApprovalNode(), APPROVED_PAY)) {
            throw new ApprovalFlowException("当前佣金不在放款节点：node=" + commission.getApprovalNode());
        }
        writeNode(commissionId, CommissionApprovalNode.NODE_PAY, actorId, actorName,
                CommissionApprovalNode.RESULT_PASS, remark);
        updateApprovalNode(commission, PAID);
    }

    /**
     * 退回上一节点。
     * <ul>
     *   <li>当前 PENDING_FINANCE/LEAD_REJECTED → PENDING_LEAD</li>
     *   <li>当前 APPROVED_PAY/FINANCE_REJECTED → PENDING_FINANCE</li>
     * </ul>
     * PAID 节点不允许退回（不可逆）。
     */
    @Transactional
    public void returnToPrevious(Long commissionId, Long actorId, String actorName, String remark) {
        if (remark == null || remark.isBlank()) {
            throw new IllegalArgumentException("退回时必须填写原因");
        }
        Commission commission = require(commissionId);
        Integer node = commission.getApprovalNode();
        if (node == null) {
            throw new ApprovalFlowException("佣金尚未发起审批，无法退回");
        }
        int target;
        int currentNodeType;
        switch (node) {
            case PENDING_FINANCE, LEAD_REJECTED -> { target = PENDING_LEAD; currentNodeType = CommissionApprovalNode.NODE_LEAD; }
            case APPROVED_PAY, FINANCE_REJECTED -> { target = PENDING_FINANCE; currentNodeType = CommissionApprovalNode.NODE_FINANCE; }
            case PAID -> throw new ApprovalFlowException("已放款节点不可退回");
            default -> throw new ApprovalFlowException("当前节点不支持退回：node=" + node);
        }
        writeNode(commissionId, currentNodeType, actorId, actorName,
                CommissionApprovalNode.RESULT_RETURN_PREV, remark);
        updateApprovalNode(commission, target);
    }

    /**
     * 审批链查询（timeline，按 node_order 升序）。
     */
    public List<CommissionApprovalNode> getApprovalChain(Long commissionId) {
        return approvalNodeMapper.selectList(
                new LambdaQueryWrapper<CommissionApprovalNode>()
                        .eq(CommissionApprovalNode::getCommissionId, commissionId)
                        .orderByAsc(CommissionApprovalNode::getNodeOrder));
    }

    // ---------------- 内部 ----------------

    private Commission require(Long commissionId) {
        if (commissionId == null) {
            throw new IllegalArgumentException("佣金ID不能为空");
        }
        Commission commission = commissionMapper.selectById(commissionId);
        if (commission == null) {
            throw new IllegalArgumentException("佣金记录不存在：" + commissionId);
        }
        return commission;
    }

    private void writeNode(Long commissionId, int nodeType, Long actorId, String actorName,
                           int result, String remark) {
        long order = approvalNodeMapper.selectCount(
                new LambdaQueryWrapper<CommissionApprovalNode>()
                        .eq(CommissionApprovalNode::getCommissionId, commissionId));
        approvalNodeMapper.insert(CommissionApprovalNode.builder()
                .commissionId(commissionId)
                .nodeType(nodeType)
                .nodeOrder((int) (order + 1))
                .actorId(actorId)
                .actorName(actorName)
                .result(result)
                .remark(remark)
                .actedAt(LocalDateTime.now())
                .build());
    }

    private void updateApprovalNode(Commission commission, int newNode) {
        commission.setApprovalNode(newNode);
        commission.setApprovalNodeUpdatedAt(LocalDateTime.now());
        commissionMapper.updateById(commission);
    }

    private static boolean equals(Integer a, int b) {
        return a != null && a == b;
    }
}
