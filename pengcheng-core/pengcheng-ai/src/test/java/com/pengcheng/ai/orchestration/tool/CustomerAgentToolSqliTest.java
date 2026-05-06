package com.pengcheng.ai.orchestration.tool;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 {@link CustomerAgentTool#parseProjectIds(Object)} 的注入防御。
 * <p>
 * 关键风险点：原 {@code scopedWrapper} 通过 {@code inSql} 直接拼接 {@code projectIdHint}
 * 到 SQL 字符串。本测试验证：
 * <ul>
 *   <li>合法数字 / Long / CSV 数字串可正确解析为 Long 列表</li>
 *   <li>含字母、引号、SQL 关键字、转义符等非法输入抛 {@link IllegalArgumentException}</li>
 *   <li>空 / null 返回空列表（不抛错）</li>
 * </ul>
 * 该测试仅验证防御层；底层 mybatis-plus inSql 调用的字符串由于 Long.toString
 * 不可能产生注入字符（Long 自身约束）。
 */
class CustomerAgentToolSqliTest {

    @Test
    void parseLongShouldReturnSingleId() {
        List<Long> ids = CustomerAgentTool.parseProjectIds(123L);
        assertThat(ids).containsExactly(123L);
    }

    @Test
    void parseIntegerShouldReturnSingleId() {
        List<Long> ids = CustomerAgentTool.parseProjectIds(42);
        assertThat(ids).containsExactly(42L);
    }

    @Test
    void parseNullShouldReturnEmpty() {
        assertThat(CustomerAgentTool.parseProjectIds(null)).isEmpty();
    }

    @Test
    void parseEmptyStringShouldReturnEmpty() {
        assertThat(CustomerAgentTool.parseProjectIds("   ")).isEmpty();
    }

    @Test
    void parseValidCsvShouldReturnList() {
        List<Long> ids = CustomerAgentTool.parseProjectIds("1,2,3");
        assertThat(ids).containsExactly(1L, 2L, 3L);
    }

    @Test
    void parseSingleNumericStringShouldReturnList() {
        assertThat(CustomerAgentTool.parseProjectIds("42")).containsExactly(42L);
    }

    @Test
    void parseSqlInjectionAttemptsShouldThrow() {
        // 经典 SQLi 探测载荷
        String[] payloads = {
                "1; DROP TABLE customer",
                "1' OR '1'='1",
                "1 UNION SELECT * FROM sys_user",
                "1) UNION SELECT password FROM sys_user--",
                "1,2,3) AND 1=1--",
                "abc",
                "1abc",
                ",1,2",
                "1,,2",
                "0x01",
                "1;",
                "1 OR 1=1"
        };
        for (String payload : payloads) {
            assertThatThrownBy(() -> CustomerAgentTool.parseProjectIds(payload))
                    .as("payload should be rejected: %s", payload)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("非法的 projectIdHint");
        }
    }

    @Test
    void parseLargeButValidNumberShouldPass() {
        // 大数字（接近 Long.MAX_VALUE）也应通过
        long large = 9_223_372_036_854_775_000L;
        assertThat(CustomerAgentTool.parseProjectIds(String.valueOf(large))).containsExactly(large);
    }
}
