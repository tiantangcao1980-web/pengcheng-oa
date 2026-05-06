package com.pengcheng.realty.payment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 金钱字段类型一致性审计 — finance-checklist §8/§9。
 * <p>
 * 防止 Double / float 在金额字段、参数、DTO 上回归。
 * 仅扫描 main/java；显式标 {@code @Deprecated} 的历史重载允许保留 Double 入参。
 */
@DisplayName("BigDecimal audit — 仓库金额字段类型一致性")
class BigDecimalAuditTest {

    /** 命中 "Double amount" / "float amount" / "Double money" 等可疑签名 */
    private static final Pattern SUSPICIOUS = Pattern.compile(
            "\\b(Double|Float|float)\\s+(amount|money|fee|total|cost|price|payable|receivable)\\b");

    /** "0.01" 这种容差硬编码检测（finance-checklist §9） */
    private static final Pattern HARDCODED_TOLERANCE = Pattern.compile(
            "new\\s+BigDecimal\\(\\s*\"0\\.01\"\\s*\\)");

    /** 金额相关源文件根目录（相对于 module 工作目录） */
    private static final List<String> SCAN_ROOTS = List.of(
            "src/main/java/com/pengcheng/realty/payment",
            "src/main/java/com/pengcheng/realty/commission",
            "src/main/java/com/pengcheng/realty/receivable",
            "../../pengcheng-infra/pengcheng-pay/src/main/java/com/pengcheng/pay"
    );

    @Test
    @DisplayName("金额字段不应使用 Double/float 类型（除显式标 @Deprecated 历史重载）")
    void noDoubleAmountFields() throws IOException {
        StringBuilder violations = new StringBuilder();
        for (String root : SCAN_ROOTS) {
            Path rootPath = resolveScanRoot(root);
            if (rootPath == null) continue;
            try (Stream<Path> walk = Files.walk(rootPath)) {
                walk.filter(p -> p.toString().endsWith(".java"))
                        .forEach(p -> scanFile(p, violations));
            }
        }
        assertThat(violations.toString())
                .as("发现金额字段使用 Double/float 类型，违反 finance-checklist §8")
                .isEmpty();
    }

    @Test
    @DisplayName("PaymentService 不应直接硬编码 0.01 容差")
    void noHardcodedToleranceInPaymentService() throws IOException {
        Path p = resolveScanRoot("src/main/java/com/pengcheng/realty/payment/service/PaymentService.java");
        if (p == null) return;
        String text = Files.readString(p);
        assertThat(HARDCODED_TOLERANCE.matcher(text).find())
                .as("PaymentService 仍保留 new BigDecimal(\"0.01\") 硬编码容差，违反 §WP-S6-G-8")
                .isFalse();
        assertThat(text)
                .as("PaymentService 应注入 PayProperties.toleranceAmount")
                .contains("toleranceAmount");
    }

    /**
     * 扫描单文件：识别 @Deprecated 标注的方法允许保留 Double。
     */
    private void scanFile(Path file, StringBuilder bag) {
        try {
            List<String> lines = Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                String trimmed = line.trim();
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) continue;
                if (!SUSPICIOUS.matcher(line).find()) continue;
                if (isPrecededByDeprecated(lines, i)) continue;
                bag.append(file.getFileName())
                        .append(":").append(i + 1)
                        .append(" → ").append(trimmed).append('\n');
            }
        } catch (IOException ignored) {
        }
    }

    /**
     * 判定参数所在行的所属方法是否标了 {@code @Deprecated}。
     * <p>方法签名可能跨多行，先上溯到含 '(' 的签名首行，再继续上溯最多 5 行寻找 @Deprecated 注解。
     */
    private boolean isPrecededByDeprecated(List<String> lines, int idx) {
        int methodSigStart = idx;
        // 1) 上溯跨过参数延续行（以 ',' 或 '(' 结尾），定位方法签名首行
        for (int j = idx - 1; j >= 0; j--) {
            String t = lines.get(j).trim();
            if (t.contains("(")) {
                methodSigStart = j;
                break;
            }
            if (!t.endsWith(",") && !t.endsWith("(")) {
                methodSigStart = j + 1;
                break;
            }
        }
        // 2) 从签名首行再上溯最多 5 行找 @Deprecated（跳过空白/注释/其他注解）
        for (int j = methodSigStart - 1; j >= 0 && j >= methodSigStart - 5; j--) {
            String t = lines.get(j).trim();
            if (t.isEmpty()) continue;
            if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*") || t.startsWith("*/")) continue;
            if (t.startsWith("@Deprecated")) return true;
            if (!t.startsWith("@")) return false;
        }
        return false;
    }

    private Path resolveScanRoot(String relative) {
        Path p = Paths.get(relative).toAbsolutePath().normalize();
        return Files.exists(p) ? p : null;
    }
}
