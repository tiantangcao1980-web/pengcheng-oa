package com.pengcheng.realty.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

/**
 * 支付通道相关可配置参数。
 * <p>
 * 关联 finance-checklist §9 / DEV-PLAN §WP-S6-G-8：
 * 金额容差从硬编码（{@code new BigDecimal("0.01")}）下沉为配置项 {@code pay.tolerance-amount}。
 * <ul>
 *   <li>默认 0.01 元（保持原行为）</li>
 *   <li>测试场景可通过 {@code @TestPropertySource(properties = "pay.tolerance-amount=0.05")} 覆盖</li>
 * </ul>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "pay")
public class PayProperties {

    /**
     * 支付回调金额一致性容差（元）。回调金额与订单金额的绝对差超过此值时拒绝入账。
     */
    private BigDecimal toleranceAmount = new BigDecimal("0.01");

    /**
     * 费用报销审批金额阈值（元）。&lt;= 阈值需 1 级，&gt; 阈值需 2 级。
     */
    private BigDecimal expenseApprovalThreshold = new BigDecimal("5000");

    /**
     * 垫佣 / 预付佣审批金额阈值（元）。&lt;= 阈值需 2 级，&gt; 阈值需 3 级。
     */
    private BigDecimal commissionApprovalThreshold = new BigDecimal("50000");
}
