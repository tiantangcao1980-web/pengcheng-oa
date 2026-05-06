package com.pengcheng.pay;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * WechatPayService 元→分转换的精度回归测试 — finance-checklist §8.2。
 * 验证：旧 {@code amount.multiply(100).intValue()} 截断 bug 已被替换为
 * {@code setScale(2, HALF_EVEN).movePointRight(2).intValueExact()}。
 */
@DisplayName("WechatPayService.toFen — 元→分精度")
class WechatPayServiceMoneyConversionTest {

    @Test
    @DisplayName("整数元正常转换：1.00 → 100 分")
    void integerYuan() {
        assertThat(WechatPayService.toFen(new BigDecimal("1.00"))).isEqualTo(100);
        assertThat(WechatPayService.toFen(new BigDecimal("100.00"))).isEqualTo(10000);
    }

    @Test
    @DisplayName("分单位元正常转换：1.99 → 199 分")
    void fractionYuan() {
        assertThat(WechatPayService.toFen(new BigDecimal("1.99"))).isEqualTo(199);
        assertThat(WechatPayService.toFen(new BigDecimal("0.01"))).isEqualTo(1);
    }

    @Test
    @DisplayName("HALF_EVEN 银行家舍入：1.005 → 100 分（不再被静默截断为 100，而是按舍入规则）")
    void halfEvenRounding() {
        // 旧 bug：1.005 * 100 = 100.5 → intValue() 直接截断为 100
        // 新行为：setScale(2, HALF_EVEN) → 1.00（HALF_EVEN 在 .5 时取偶数；0 是偶数）
        assertThat(WechatPayService.toFen(new BigDecimal("1.005"))).isEqualTo(100);
        // 1.015 → setScale(2, HALF_EVEN) → 1.02（2 是偶数）
        assertThat(WechatPayService.toFen(new BigDecimal("1.015"))).isEqualTo(102);
    }

    @Test
    @DisplayName("零或负金额抛 IllegalArgumentException")
    void zeroOrNegativeRejected() {
        assertThatThrownBy(() -> WechatPayService.toFen(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> WechatPayService.toFen(new BigDecimal("-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> WechatPayService.toFen(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
