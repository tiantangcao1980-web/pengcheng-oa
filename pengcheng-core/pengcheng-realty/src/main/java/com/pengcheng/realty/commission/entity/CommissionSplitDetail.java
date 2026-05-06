package com.pengcheng.realty.commission.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 佣金分账明细（五层计算链）。
 * <p>每条 commission 拆成 N 行：
 * <ul>
 *   <li>SALES   业务员分成</li>
 *   <li>LEAD    主管分成</li>
 *   <li>FINANCE 财务/公司</li>
 *   <li>PLATFORM 平台</li>
 *   <li>DEDUCTION 扣费（金额为负）</li>
 *   <li>TAX     税（金额为负）</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("commission_split_detail")
public class CommissionSplitDetail extends BaseEntity {

    /** 分账类型常量 */
    public static final String TYPE_SALES = "SALES";
    public static final String TYPE_LEAD = "LEAD";
    public static final String TYPE_FINANCE = "FINANCE";
    public static final String TYPE_PLATFORM = "PLATFORM";
    public static final String TYPE_DEDUCTION = "DEDUCTION";
    public static final String TYPE_TAX = "TAX";

    /** 佣金主表 ID */
    private Long commissionId;

    /** 分账类型 */
    private String shareType;

    /** 收款方 ID（user_id 或 alliance_id；TAX/PLATFORM 可空） */
    private Long shareTargetId;

    /** 收款方名称（冗余便于报表） */
    private String shareTargetName;

    /** 分账金额（含正负，扣费/税为负） */
    private BigDecimal amount;

    /** 分账比例（参与计算时记录依据） */
    private BigDecimal rate;

    /** 备注 */
    private String remark;
}
