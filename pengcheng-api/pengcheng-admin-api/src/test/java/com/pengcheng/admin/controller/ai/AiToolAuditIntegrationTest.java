package com.pengcheng.admin.controller.ai;

import com.pengcheng.ai.audit.entity.AiToolCallLog;
import com.pengcheng.ai.audit.mapper.AiToolCallLogMapper;
import com.pengcheng.ai.audit.service.AiToolAuditService;
import com.pengcheng.ai.config.AiProperties;
import com.pengcheng.ai.mcp.McpToolRegistry;
import com.pengcheng.ai.mcp.McpToolResult;
import com.pengcheng.common.result.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 MCP execute 调用必须落审计（{@code ai_tool_call_log} 表，
 * 由 {@link AiToolAuditService} 写入）。
 *
 * <p>本测试将真实 {@link AiToolAuditService} 接到 mock {@link AiToolCallLogMapper}，
 * 验证一次 execute 必然产生一行写入；同时校验关键字段（toolName / scene / intent /
 * success / latencyMs / callChain）已正确填充。
 *
 * <p>不接真实 DashScope 与 Spring Boot 上下文，只验证审计写库链路。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiToolAuditIntegrationTest {

    @Mock
    private McpToolRegistry toolRegistry;

    @Mock
    private AiToolCallLogMapper auditMapper;

    private AiProperties aiProperties;
    private AiToolAuditService auditService;
    private McpServerController controller;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        aiProperties.getMcp().setAllowedTools(List.of("customer_query"));
        auditService = new AiToolAuditService(auditMapper);
        controller = new McpServerController(toolRegistry, aiProperties, auditService);
    }

    @Test
    void successfulExecutionShouldInsertAuditRow() {
        when(toolRegistry.executeTool(anyString(), any()))
                .thenReturn(McpToolResult.text("已查询到 1 条客户记录"));

        Map<String, Object> args = new HashMap<>();
        args.put("phone", "13800000000");
        Result<McpToolResult> result = controller.executeTool("customer_query", args);

        assertThat(result.getCode()).isEqualTo(200);

        ArgumentCaptor<AiToolCallLog> captor = ArgumentCaptor.forClass(AiToolCallLog.class);
        verify(auditMapper, times(1)).insert(captor.capture());

        AiToolCallLog row = captor.getValue();
        assertThat(row.getToolName()).isEqualTo("customer_query");
        assertThat(row.getScene()).isEqualTo("ADMIN");
        assertThat(row.getIntent()).isEqualTo("GENERAL");
        assertThat(row.getSuccess()).isEqualTo(1);
        assertThat(row.getLatencyMs()).isNotNull();
        assertThat(row.getLatencyMs()).isGreaterThanOrEqualTo(0L);
        assertThat(row.getCallChain()).isEqualTo("MCP");
        assertThat(row.getRequestSummary()).contains("customer_query");
        assertThat(row.getResponseSummary()).contains("客户记录");
        assertThat(row.getErrorMessage()).isNull();
        assertThat(row.getCreateTime()).isNotNull();
    }

    @Test
    void failedExecutionShouldInsertFailureAuditRow() {
        when(toolRegistry.executeTool(anyString(), any()))
                .thenThrow(new RuntimeException("DashScope 5xx"));

        Result<McpToolResult> result = controller.executeTool("customer_query", new HashMap<>());

        assertThat(result.getCode()).isNotEqualTo(200);

        ArgumentCaptor<AiToolCallLog> captor = ArgumentCaptor.forClass(AiToolCallLog.class);
        verify(auditMapper, times(1)).insert(captor.capture());

        AiToolCallLog row = captor.getValue();
        assertThat(row.getToolName()).isEqualTo("customer_query");
        assertThat(row.getSuccess()).isEqualTo(0);
        assertThat(row.getErrorMessage()).contains("DashScope");
        assertThat(row.getResponseSummary()).isNull();
        assertThat(row.getCallChain()).isEqualTo("MCP");
    }

    @Test
    void rejectedByWhitelistShouldNotInsertAudit() {
        // 工具不在白名单 → 直接 fail，不调用 mapper.insert
        aiProperties.getMcp().setAllowedTools(List.of("knowledge_search"));

        Result<McpToolResult> result = controller.executeTool("customer_query", new HashMap<>());

        assertThat(result.getCode()).isNotEqualTo(200);
        verify(auditMapper, org.mockito.Mockito.never()).insert(any());
    }
}
