package com.pengcheng.realty.commission.service;

import com.pengcheng.realty.commission.dto.CommissionDetailDTO;
import com.pengcheng.realty.commission.entity.CommissionSplitDetail;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 佣金五层计算链：分账 + 跳点 + 补贴 + 扣费 + 税。
 */
@DisplayName("CommissionFiveLayerCalculator — 五层组合场景")
class CommissionFiveLayerTest {

    private final CommissionFiveLayerCalculator calc = new CommissionFiveLayerCalculator();

    private CommissionDetailDTO baseDetail() {
        return CommissionDetailDTO.builder()
                .baseCommission(new BigDecimal("100000"))
                .jumpPointCommission(new BigDecimal("20000"))
                .cashReward(new BigDecimal("3000"))
                .firstDealReward(new BigDecimal("5000"))
                .platformReward(new BigDecimal("2000"))
                .build();
    }

    @Test
    @DisplayName("纯分账 + 平台奖励：仅 4 行 split，金额相加等于 base+platformReward")
    void scenarioPureSplit() {
        CommissionFiveLayerCalculator.FiveLayerResult result = calc.compute(baseDetail(),
                CommissionFiveLayerCalculator.FiveLayerInput.builder()
                        .salesRate(new BigDecimal("0.6"))
                        .salesUserId(1001L).salesUserName("张三")
                        .leadRate(new BigDecimal("0.3"))
                        .leadUserId(2001L).leadUserName("主管李")
                        .financeRate(new BigDecimal("0.1"))
                        .build());

        assertThat(result.getBaseTotal()).isEqualByComparingTo("128000");
        assertThat(result.getSalesShare()).isEqualByComparingTo("76800");
        assertThat(result.getLeadShare()).isEqualByComparingTo("38400");
        assertThat(result.getFinanceShare()).isEqualByComparingTo("12800");
        assertThat(result.getPlatformReward()).isEqualByComparingTo("2000");
        assertThat(result.getSplits()).hasSize(4);
    }

    @Test
    @DisplayName("加扣费层：DEDUCTION 行金额为负，净额 -= 扣费")
    void scenarioWithDeduction() {
        CommissionFiveLayerCalculator.FiveLayerResult result = calc.compute(baseDetail(),
                CommissionFiveLayerCalculator.FiveLayerInput.builder()
                        .salesRate(new BigDecimal("0.7"))
                        .leadRate(new BigDecimal("0.2"))
                        .financeRate(new BigDecimal("0.1"))
                        .deductionAmount(new BigDecimal("5000"))
                        .deductionReason("履约保证金")
                        .build());

        assertThat(result.getDeductionAmount()).isEqualByComparingTo("5000");
        assertThat(result.getNetPayable()).isEqualByComparingTo("123000"); // 128000 - 5000
        CommissionSplitDetail dedRow = result.getSplits().stream()
                .filter(s -> CommissionSplitDetail.TYPE_DEDUCTION.equals(s.getShareType()))
                .findFirst().orElseThrow();
        assertThat(dedRow.getAmount()).isEqualByComparingTo("-5000");
        assertThat(dedRow.getRemark()).isEqualTo("履约保证金");
    }

    @Test
    @DisplayName("加税层：TAX 行金额为负，个税 + 增值税合计扣减净额")
    void scenarioWithTax() {
        CommissionFiveLayerCalculator.FiveLayerResult result = calc.compute(baseDetail(),
                CommissionFiveLayerCalculator.FiveLayerInput.builder()
                        .salesRate(new BigDecimal("0.6"))
                        .leadRate(new BigDecimal("0.3"))
                        .financeRate(new BigDecimal("0.1"))
                        .taxRate(new BigDecimal("0.20"))     // 20% 个税
                        .vatRate(new BigDecimal("0.06"))     // 6% 增值税
                        .build());

        // taxBase = 128000 → tax 25600，vat 7680
        assertThat(result.getTaxAmount()).isEqualByComparingTo("25600");
        assertThat(result.getVatAmount()).isEqualByComparingTo("7680");
        assertThat(result.getNetPayable()).isEqualByComparingTo("94720"); // 128000 - 25600 - 7680
        long taxRows = result.getSplits().stream()
                .filter(s -> CommissionSplitDetail.TYPE_TAX.equals(s.getShareType()))
                .count();
        assertThat(taxRows).isEqualTo(2);
    }

    @Test
    @DisplayName("五层全开：分账 + 跳点 + 补贴 + 扣费 + 税，splits 至少 6 行（不含 PLATFORM 行可省略）")
    void scenarioFullFiveLayer() {
        CommissionFiveLayerCalculator.FiveLayerResult result = calc.compute(baseDetail(),
                CommissionFiveLayerCalculator.FiveLayerInput.builder()
                        .salesRate(new BigDecimal("0.55")).salesUserId(1001L)
                        .leadRate(new BigDecimal("0.25")).leadUserId(2001L)
                        .financeRate(new BigDecimal("0.20"))
                        .taxRate(new BigDecimal("0.10"))
                        .vatRate(new BigDecimal("0.03"))
                        .deductionAmount(new BigDecimal("2000"))
                        .deductionReason("退款返佣")
                        .build());

        // 分账 SALES + LEAD + FINANCE + PLATFORM(2000 platformReward) + DEDUCTION + TAX×2 = 7 行
        assertThat(result.getSplits()).hasSizeGreaterThanOrEqualTo(7);
        // 净额：128000 − 12800 (10%) − 3840 (3%) − 2000 = 109360
        assertThat(result.getNetPayable()).isEqualByComparingTo("109360");
    }

    @Test
    @DisplayName("零金额 detail 不抛异常，输出空 splits / 净额 0")
    void scenarioEmpty() {
        CommissionDetailDTO empty = CommissionDetailDTO.builder()
                .baseCommission(BigDecimal.ZERO)
                .build();
        CommissionFiveLayerCalculator.FiveLayerResult result = calc.compute(empty,
                CommissionFiveLayerCalculator.FiveLayerInput.builder().build());

        assertThat(result.getBaseTotal()).isEqualByComparingTo("0");
        assertThat(result.getSplits()).isEmpty();
        assertThat(result.getNetPayable()).isEqualByComparingTo("0");
    }
}
