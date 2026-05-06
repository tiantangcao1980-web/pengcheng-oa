package com.pengcheng.realty.commission.service;

import com.pengcheng.realty.commission.entity.Commission;
import com.pengcheng.realty.commission.entity.CommissionApprovalNode;
import com.pengcheng.realty.commission.mapper.CommissionApprovalNodeMapper;
import com.pengcheng.realty.commission.mapper.CommissionMapper;
import com.pengcheng.realty.common.exception.ApprovalFlowException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 4 节点审批流：业务员 → 主管 → 财务 → 放款。
 * 覆盖：节点跳转、驳回（lead/finance）、退回上一节点、PAID 不可退回。
 */
@DisplayName("CommissionApprovalService — 4 节点审批流")
class CommissionApprovalChainTest {

    private CommissionMapper commissionMapper;
    private CommissionApprovalNodeMapper approvalNodeMapper;
    private CommissionApprovalService service;

    @BeforeEach
    void setUp() {
        commissionMapper = mock(CommissionMapper.class);
        approvalNodeMapper = mock(CommissionApprovalNodeMapper.class);
        service = new CommissionApprovalService(commissionMapper, approvalNodeMapper);
    }

    private Commission state(Integer node) {
        Commission c = new Commission();
        c.setId(1001L);
        c.setApprovalNode(node);
        return c;
    }

    @Test
    @DisplayName("submit → PENDING_LEAD")
    void submitTransitsToPendingLead() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(null));
        when(approvalNodeMapper.selectCount(any())).thenReturn(0L);

        service.submit(1001L, 9001L, "业务员张");

        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.PENDING_LEAD);
    }

    @Test
    @DisplayName("PENDING_LEAD + lead 通过 → PENDING_FINANCE")
    void leadApproveTransitsToPendingFinance() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.PENDING_LEAD));
        when(approvalNodeMapper.selectCount(any())).thenReturn(1L);

        service.approveByLead(1001L, 9002L, "主管李", true, "通过");

        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.PENDING_FINANCE);
    }

    @Test
    @DisplayName("PENDING_LEAD + lead 驳回 → LEAD_REJECTED 且必须填原因")
    void leadRejectRequiresRemark() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.PENDING_LEAD));
        when(approvalNodeMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.approveByLead(1001L, 9002L, "主管李", false, ""))
                .isInstanceOf(IllegalArgumentException.class);

        service.approveByLead(1001L, 9002L, "主管李", false, "金额异常");
        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.LEAD_REJECTED);
    }

    @Test
    @DisplayName("PENDING_FINANCE + finance 通过 → APPROVED_PAY")
    void financeApproveTransitsToApprovedPay() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.PENDING_FINANCE));
        when(approvalNodeMapper.selectCount(any())).thenReturn(2L);

        service.approveByFinance(1001L, 9003L, "财务王", true, "ok");

        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.APPROVED_PAY);
    }

    @Test
    @DisplayName("APPROVED_PAY + markPaid → PAID")
    void payNodeFinalizesPaid() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.APPROVED_PAY));
        when(approvalNodeMapper.selectCount(any())).thenReturn(3L);

        service.markPaid(1001L, 9004L, "出纳赵", "已转账");

        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.PAID);
    }

    @Test
    @DisplayName("退回上一节点：PENDING_FINANCE → PENDING_LEAD")
    void returnToPreviousFromFinanceToLead() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.PENDING_FINANCE));
        when(approvalNodeMapper.selectCount(any())).thenReturn(2L);

        service.returnToPrevious(1001L, 9003L, "财务王", "需要主管复核");

        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.PENDING_LEAD);

        ArgumentCaptor<CommissionApprovalNode> nodeCaptor = ArgumentCaptor.forClass(CommissionApprovalNode.class);
        verify(approvalNodeMapper).insert(nodeCaptor.capture());
        assertThat(nodeCaptor.getValue().getResult()).isEqualTo(CommissionApprovalNode.RESULT_RETURN_PREV);
    }

    @Test
    @DisplayName("退回上一节点：APPROVED_PAY → PENDING_FINANCE")
    void returnToPreviousFromPayToFinance() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.APPROVED_PAY));
        when(approvalNodeMapper.selectCount(any())).thenReturn(3L);

        service.returnToPrevious(1001L, 9004L, "出纳", "金额需要复核");

        ArgumentCaptor<Commission> captor = ArgumentCaptor.forClass(Commission.class);
        verify(commissionMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApprovalNode())
                .isEqualTo(CommissionApprovalService.PENDING_FINANCE);
    }

    @Test
    @DisplayName("PAID 节点不可退回")
    void paidCannotReturn() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.PAID));

        assertThatThrownBy(() -> service.returnToPrevious(1001L, 9004L, "出纳", "误操作"))
                .isInstanceOf(ApprovalFlowException.class);
    }

    @Test
    @DisplayName("跨节点直跳被拒绝：在 PENDING_LEAD 不能 finance 通过")
    void crossNodeJumpRejected() {
        when(commissionMapper.selectById(1001L)).thenReturn(state(CommissionApprovalService.PENDING_LEAD));

        assertThatThrownBy(() -> service.approveByFinance(1001L, 9003L, "财务", true, "ok"))
                .isInstanceOf(ApprovalFlowException.class);
    }
}
