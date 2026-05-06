package com.pengcheng.ai.orchestration.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pengcheng.ai.orchestration.AgentIntent;
import com.pengcheng.ai.orchestration.AiToolContext;
import com.pengcheng.ai.orchestration.OrchestratedChatResult;
import com.pengcheng.realty.customer.entity.Customer;
import com.pengcheng.realty.customer.mapper.RealtyCustomerMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 客户查询智能体工具
 * <p>
 * 批次 4-E 增强：null-check + mapper 异常降级（不抛 NPE）。
 *
 * @see WP-S6-C-3 CustomerAgentTool null-check
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerAgentTool implements AiAgentTool {

    private static final Pattern PHONE_PATTERN = Pattern.compile("(1\\d{10})");

    /**
     * 项目ID（含 CSV 形式）合法性校验，仅允许纯数字与英文逗号；
     * 用于防御 inSql 拼接的注入面（即使当前类型为 Long，仍校验以兼容未来扩展）。
     */
    private static final Pattern PROJECT_ID_PATTERN = Pattern.compile("^\\d+(,\\d+)*$");

    private final RealtyCustomerMapper customerMapper;

    @Override
    public AgentIntent supportedIntent() {
        return AgentIntent.CUSTOMER;
    }

    @Override
    public String toolName() {
        return "customer-agent";
    }

    @Override
    public OrchestratedChatResult execute(AiToolContext context) {
        Objects.requireNonNull(context, "AiToolContext must not be null");
        String message = context.message();
        if (!StringUtils.hasText(message)) {
            log.warn("[CustomerAgent] 入参 message 为空，返回空摘要");
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("type", "customer_summary");
            empty.put("agent", toolName());
            empty.put("totalCount", 0);
            empty.put("items", List.of());
            return new OrchestratedChatResult(
                    "请提供查询关键词或客户手机号。",
                    "text",
                    context.conversationId(),
                    toolName(),
                    empty
            );
        }
        ToolResult result;
        try {
            String phone = extractPhone(message);
            if (StringUtils.hasText(phone)) {
                result = queryByPhone(context, phone);
            } else {
                result = querySummary(context);
            }
        } catch (Exception ex) {
            log.warn("[CustomerAgent] 数据查询失败，返回降级摘要: {}", ex.getMessage());
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "customer_summary");
            payload.put("agent", toolName());
            payload.put("error", "查询失败");
            payload.put("items", List.of());
            result = new ToolResult("客户数据查询暂时不可用，请稍后重试。", payload);
        }
        return new OrchestratedChatResult(
                result.content(),
                "text",
                context.conversationId(),
                toolName(),
                result.payload()
        );
    }

    private ToolResult queryByPhone(AiToolContext context, String phone) {
        LambdaQueryWrapper<Customer> wrapper = scopedWrapper(context);
        wrapper.eq(Customer::getPhone, phone)
                .orderByDesc(Customer::getCreateTime)
                .last("LIMIT 10");

        List<Customer> customers = customerMapper.selectListWithScope(wrapper);
        if (customers.isEmpty()) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "customer_phone");
            payload.put("agent", toolName());
            payload.put("phone", phone);
            payload.put("total", 0);
            payload.put("items", List.of());
            return new ToolResult("未查询到手机号 " + phone + " 对应的客户记录。", payload);
        }

        StringBuilder sb = new StringBuilder("手机号 ")
                .append(phone)
                .append(" 查询结果（")
                .append(customers.size())
                .append(" 条）：");
        for (Customer customer : customers) {
            sb.append("\n- #").append(customer.getId())
                    .append(" 姓名=").append(customer.getCustomerName())
                    .append(" 状态=").append(statusText(customer.getStatus()))
                    .append(" 池=").append(poolTypeText(customer.getPoolType()))
                    .append(" 报备编号=").append(customer.getReportNo());
        }

        List<Map<String, Object>> items = customers.stream()
                .map(customer -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", customer.getId());
                    row.put("customerName", customer.getCustomerName());
                    row.put("phoneMasked", customer.getPhoneMasked());
                    row.put("status", customer.getStatus());
                    row.put("statusText", statusText(customer.getStatus()));
                    row.put("poolType", customer.getPoolType());
                    row.put("poolTypeText", poolTypeText(customer.getPoolType()));
                    row.put("reportNo", customer.getReportNo());
                    row.put("createTime", customer.getCreateTime());
                    return row;
                })
                .toList();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "customer_phone");
        payload.put("agent", toolName());
        payload.put("phone", phone);
        payload.put("total", customers.size());
        payload.put("items", items);
        return new ToolResult(sb.toString(), payload);
    }

    private ToolResult querySummary(AiToolContext context) {
        long reportCount = countByStatus(context, 1);
        long visitCount = countByStatus(context, 2);
        long dealCount = countByStatus(context, 3);
        long totalCount = reportCount + visitCount + dealCount;

        LambdaQueryWrapper<Customer> latestWrapper = scopedWrapper(context);
        latestWrapper.orderByDesc(Customer::getCreateTime).last("LIMIT 5");
        List<Customer> latest = customerMapper.selectListWithScope(latestWrapper);

        StringBuilder sb = new StringBuilder();
        sb.append("客户概览：")
                .append("\n- 客户总数：").append(totalCount)
                .append("\n- 已报备：").append(reportCount)
                .append("\n- 已到访：").append(visitCount)
                .append("\n- 已成交：").append(dealCount);

        if (context.projectIdHint() != null) {
            sb.append("\n- 项目范围：").append(context.projectIdHint());
        }

        if (!latest.isEmpty()) {
            sb.append("\n\n最近客户（最多5条）：");
            for (Customer customer : latest) {
                sb.append("\n- #").append(customer.getId())
                        .append(" ").append(customer.getCustomerName())
                        .append(" (").append(customer.getPhoneMasked()).append(")")
                        .append(" 状态=").append(statusText(customer.getStatus()));
                }
        }

        sb.append("\n\n如需精确查询，请在问题中带上11位手机号。");

        List<Map<String, Object>> latestItems = latest.stream()
                .map(customer -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", customer.getId());
                    row.put("customerName", customer.getCustomerName());
                    row.put("phoneMasked", customer.getPhoneMasked());
                    row.put("status", customer.getStatus());
                    row.put("statusText", statusText(customer.getStatus()));
                    row.put("createTime", customer.getCreateTime());
                    return row;
                })
                .toList();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "customer_summary");
        payload.put("agent", toolName());
        payload.put("totalCount", totalCount);
        payload.put("reportCount", reportCount);
        payload.put("visitCount", visitCount);
        payload.put("dealCount", dealCount);
        payload.put("latest", latestItems);
        if (context.projectIdHint() != null) {
            payload.put("projectId", context.projectIdHint());
        }
        return new ToolResult(sb.toString(), payload);
    }

    private long countByStatus(AiToolContext context, int status) {
        LambdaQueryWrapper<Customer> wrapper = scopedWrapper(context);
        wrapper.eq(Customer::getStatus, status);
        return customerMapper.selectListWithScope(wrapper).size();
    }

    private LambdaQueryWrapper<Customer> scopedWrapper(AiToolContext context) {
        LambdaQueryWrapper<Customer> wrapper = new LambdaQueryWrapper<>();
        if (context.projectIdHint() == null) {
            return wrapper;
        }
        // 校验 projectIdHint 仅含数字（含 CSV）；不合法直接抛参数异常以防止注入
        List<Long> projectIds = parseProjectIds(context.projectIdHint());
        if (projectIds.isEmpty()) {
            // 显式空列表：无项目匹配时返回空集合
            wrapper.in(Customer::getId, List.of());
            return wrapper;
        }
        // 安全拼接：projectIds 已被强类型校验为 Long，逗号连接后注入面 = 0
        // 这里仍用 inSql 是为复用既有 customer_project 关系；values 来自 Long.toString，无字符注入风险
        String safeIdList = projectIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        wrapper.inSql(Customer::getId,
                "SELECT customer_id FROM customer_project WHERE project_id IN (" + safeIdList + ")");
        return wrapper;
    }

    /**
     * 解析 projectIdHint 为 Long 列表。
     * 入参可能是 Long 单值，也兼容未来扩展为 CSV 字符串（"1,2,3"）。
     * 不符合 {@link #PROJECT_ID_PATTERN} 视为非法。
     */
    static List<Long> parseProjectIds(Object projectIdHint) {
        if (projectIdHint == null) {
            return List.of();
        }
        if (projectIdHint instanceof Long longId) {
            return List.of(longId);
        }
        if (projectIdHint instanceof Number number) {
            return List.of(number.longValue());
        }
        String raw = projectIdHint.toString().trim();
        if (raw.isEmpty()) {
            return List.of();
        }
        if (!PROJECT_ID_PATTERN.matcher(raw).matches()) {
            throw new IllegalArgumentException("非法的 projectIdHint: " + raw);
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::valueOf)
                .collect(Collectors.toList());
    }

    private String extractPhone(String message) {
        if (!StringUtils.hasText(message)) {
            return null;
        }
        Matcher matcher = PHONE_PATTERN.matcher(message);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    private String statusText(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 1 -> "已报备";
            case 2 -> "已到访";
            case 3 -> "已成交";
            default -> "未知";
        };
    }

    private String poolTypeText(Integer poolType) {
        if (poolType == null) {
            return "未知";
        }
        return switch (poolType) {
            case 1 -> "公海池";
            case 2 -> "私海池";
            default -> "未知";
        };
    }

    private record ToolResult(String content, Map<String, Object> payload) {
    }
}
