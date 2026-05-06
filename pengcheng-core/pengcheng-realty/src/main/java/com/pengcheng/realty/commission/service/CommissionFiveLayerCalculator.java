package com.pengcheng.realty.commission.service;

import com.pengcheng.realty.commission.dto.CommissionDetailDTO;
import com.pengcheng.realty.commission.entity.CommissionSplitDetail;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 佣金五层计算链。
 * <p>
 * 叠在 {@link CommissionCalculator} 之上：
 * <ol>
 *   <li>分账层（SALES / LEAD / FINANCE / PLATFORM）— 按可结佣金按比例拆分</li>
 *   <li>跳点层（沿用 CommissionCalculator）</li>
 *   <li>补贴层（沿用 CommissionCalculator 现金奖 / 开单奖 / 平台奖励）</li>
 *   <li>扣费层（DEDUCTION：履约保证金 / 退款返佣，金额为负）</li>
 *   <li>税层（TAX：个税 + 增值税，金额为负）</li>
 * </ol>
 * 所有金额一律 {@code RoundingMode.HALF_UP} 标准化到 2 位小数；
 * 净额 = baseCommission + jumpPoint + cashReward + firstDealReward
 *      − tax − vat − deduction
 * （平台奖励另计为 PLATFORM 行）。
 */
@Slf4j
@Component
public class CommissionFiveLayerCalculator {

    /**
     * 在已有 {@link CommissionDetailDTO} 基础上做五层计算。
     *
     * @param baseDetail            来自 {@link CommissionCalculator} 的 3 层结果
     * @param input                 五层附加输入：分账比例 / 税率 / 扣费金额
     * @return 包含分账明细行 + 净额 + 税与扣费金额的结果
     */
    public FiveLayerResult compute(CommissionDetailDTO baseDetail, FiveLayerInput input) {
        if (baseDetail == null) {
            throw new IllegalArgumentException("基础佣金明细不能为空");
        }
        FiveLayerInput in = input == null ? FiveLayerInput.builder().build() : input;

        BigDecimal base = nz(baseDetail.getBaseCommission())
                .add(nz(baseDetail.getJumpPointCommission()))
                .add(nz(baseDetail.getCashReward()))
                .add(nz(baseDetail.getFirstDealReward()));
        base = scale(base);

        // 1) 分账层：按 rate 拆 SALES / LEAD / FINANCE
        List<CommissionSplitDetail> splits = new ArrayList<>();
        BigDecimal salesShare = scale(base.multiply(nz(in.getSalesRate())));
        BigDecimal leadShare = scale(base.multiply(nz(in.getLeadRate())));
        BigDecimal financeShare = scale(base.multiply(nz(in.getFinanceRate())));
        // 平台分成：固定平台奖励
        BigDecimal platformShare = scale(nz(baseDetail.getPlatformReward()));

        if (salesShare.signum() != 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_SALES,
                    in.getSalesUserId(), in.getSalesUserName(), salesShare, in.getSalesRate(), null));
        }
        if (leadShare.signum() != 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_LEAD,
                    in.getLeadUserId(), in.getLeadUserName(), leadShare, in.getLeadRate(), null));
        }
        if (financeShare.signum() != 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_FINANCE,
                    null, "公司账户", financeShare, in.getFinanceRate(), null));
        }
        if (platformShare.signum() != 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_PLATFORM,
                    null, "平台", platformShare, null, "platformReward"));
        }

        // 4) 扣费层：金额为负
        BigDecimal deduction = scale(nz(in.getDeductionAmount()));
        if (deduction.signum() > 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_DEDUCTION,
                    null, null, deduction.negate(), null, in.getDeductionReason()));
        }

        // 5) 税层：个税 + 增值税
        BigDecimal taxBase = base; // 税基 = 应结佣金
        BigDecimal taxAmount = scale(taxBase.multiply(nz(in.getTaxRate())));
        BigDecimal vatAmount = scale(taxBase.multiply(nz(in.getVatRate())));
        if (taxAmount.signum() > 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_TAX,
                    null, "个税", taxAmount.negate(), in.getTaxRate(), "个税预扣"));
        }
        if (vatAmount.signum() > 0) {
            splits.add(buildSplit(CommissionSplitDetail.TYPE_TAX,
                    null, "增值税", vatAmount.negate(), in.getVatRate(), "增值税"));
        }

        // 净额：业务员实得 + 主管实得 + 财务（公司）− 税 − 扣费
        BigDecimal netPayable = scale(base.subtract(taxAmount).subtract(vatAmount).subtract(deduction));

        return FiveLayerResult.builder()
                .baseTotal(base)
                .platformReward(platformShare)
                .salesShare(salesShare)
                .leadShare(leadShare)
                .financeShare(financeShare)
                .taxAmount(taxAmount)
                .vatAmount(vatAmount)
                .deductionAmount(deduction)
                .netPayable(netPayable)
                .splits(splits)
                .build();
    }

    private CommissionSplitDetail buildSplit(String shareType,
                                             Long targetId,
                                             String targetName,
                                             BigDecimal amount,
                                             BigDecimal rate,
                                             String remark) {
        return CommissionSplitDetail.builder()
                .shareType(shareType)
                .shareTargetId(targetId)
                .shareTargetName(targetName)
                .amount(amount)
                .rate(rate)
                .remark(remark)
                .build();
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal scale(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    @Data
    @Builder
    public static class FiveLayerInput {
        /** 业务员分成比例（0~1） */
        private BigDecimal salesRate;
        /** 业务员 ID（user_id） */
        private Long salesUserId;
        /** 业务员名（冗余便于审计） */
        private String salesUserName;
        /** 主管分成比例 */
        private BigDecimal leadRate;
        /** 主管 ID */
        private Long leadUserId;
        /** 主管名 */
        private String leadUserName;
        /** 财务/公司分成比例 */
        private BigDecimal financeRate;
        /** 个税税率（0~1） */
        private BigDecimal taxRate;
        /** 增值税税率（0~1） */
        private BigDecimal vatRate;
        /** 扣费金额（绝对值；写入时取负） */
        private BigDecimal deductionAmount;
        /** 扣费原因 */
        private String deductionReason;
    }

    @Data
    @Builder
    public static class FiveLayerResult {
        private BigDecimal baseTotal;
        private BigDecimal platformReward;
        private BigDecimal salesShare;
        private BigDecimal leadShare;
        private BigDecimal financeShare;
        private BigDecimal taxAmount;
        private BigDecimal vatAmount;
        private BigDecimal deductionAmount;
        private BigDecimal netPayable;
        private List<CommissionSplitDetail> splits;
    }
}
