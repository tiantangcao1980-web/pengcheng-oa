package com.pengcheng.realty.receivable.service;

import com.pengcheng.realty.customer.mapper.CustomerDealMapper;
import com.pengcheng.realty.receivable.entity.ReceivableAlert;
import com.pengcheng.realty.receivable.entity.ReceivablePlan;
import com.pengcheng.realty.receivable.mapper.ReceivableAlertMapper;
import com.pengcheng.realty.receivable.mapper.ReceivablePlanMapper;
import com.pengcheng.realty.receivable.mapper.ReceivableRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V39 demo 数据触发逾期扫描验证（finance-checklist §4）。
 * 模拟三期分期：60001 已结清 / 60002 T+2 即将到期 / 60003 已逾期 3 天。
 */
@DisplayName("OverdueScanTest — V39 demo 触发逾期/到期告警")
class OverdueScanTest {

    private ReceivablePlanMapper planMapper;
    private ReceivableAlertMapper alertMapper;
    private ReceivableService service;

    @BeforeEach
    void setUp() {
        planMapper = mock(ReceivablePlanMapper.class);
        ReceivableRecordMapper recordMapper = mock(ReceivableRecordMapper.class);
        alertMapper = mock(ReceivableAlertMapper.class);
        CustomerDealMapper dealMapper = mock(CustomerDealMapper.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        service = new ReceivableService(planMapper, recordMapper, alertMapper, dealMapper, publisher);
    }

    private ReceivablePlan plan(long id, int status, LocalDate due, String dueAmount, String paidAmount) {
        ReceivablePlan p = ReceivablePlan.builder()
                .dealId(700001L)
                .periodNo(1)
                .periodName("期")
                .dueDate(due)
                .dueAmount(new BigDecimal(dueAmount))
                .paidAmount(new BigDecimal(paidAmount))
                .status(status)
                .build();
        p.setId(id);
        return p;
    }

    @Test
    @DisplayName("V39 demo：60003 触发 OVERDUE 告警，60002 触发 UPCOMING 告警")
    void v39SeedTriggersAlerts() {
        LocalDate today = LocalDate.now();
        List<ReceivablePlan> plans = new ArrayList<>();
        // 60001 已结清 → 不会进入扫描（service 过滤 STATUS_PAID）
        plans.add(plan(60002L, ReceivablePlan.STATUS_NOT_DUE, today.plusDays(2), "4000000", "0")); // T+2 即将到期
        plans.add(plan(60003L, ReceivablePlan.STATUS_OVERDUE, today.minusDays(3), "1000000", "0")); // 已逾期 3 天

        when(planMapper.selectList(any())).thenReturn(plans);
        when(alertMapper.selectOne(any())).thenReturn(null); // 全部首次插入

        int[] result = service.runOverdueCheck();

        assertThat(result[0]).as("逾期告警新增数").isGreaterThanOrEqualTo(1);
        assertThat(result[1]).as("即将到期告警新增数").isGreaterThanOrEqualTo(1);

        ArgumentCaptor<ReceivableAlert> alertCaptor = ArgumentCaptor.forClass(ReceivableAlert.class);
        verify(alertMapper, atLeastOnce()).insert(alertCaptor.capture());
        List<Integer> types = alertCaptor.getAllValues().stream()
                .map(ReceivableAlert::getAlertType)
                .toList();
        assertThat(types).contains(ReceivableAlert.TYPE_OVERDUE, ReceivableAlert.TYPE_UPCOMING);
    }

    @Test
    @DisplayName("已结清的分期不会重复告警")
    void paidPlanSkipped() {
        LocalDate today = LocalDate.now();
        ReceivablePlan paid = plan(60001L, ReceivablePlan.STATUS_PAID, today.minusDays(30), "3000000", "3000000");
        when(planMapper.selectList(any())).thenReturn(List.of(paid));

        // service 内部 .ne(STATUS_PAID)，但通过 mock 直接返回 PAID 计划。
        // resolveStatus 仍会判定 PAID（paid==due），不进入 OVERDUE/UPCOMING 分支
        int[] result = service.runOverdueCheck();

        assertThat(result[0]).isZero();
        assertThat(result[1]).isZero();
    }

    @Test
    @DisplayName("空数据集不抛异常，返回 [0,0]")
    void emptyDataset() {
        when(planMapper.selectList(any())).thenReturn(List.of());

        int[] result = service.runOverdueCheck();

        assertThat(result).containsExactly(0, 0);
    }
}
