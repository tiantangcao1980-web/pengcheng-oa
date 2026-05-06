package com.pengcheng.admin.controller.ai;

import com.pengcheng.ai.audit.service.AiToolAuditService;
import com.pengcheng.ai.config.AiProperties;
import com.pengcheng.ai.mcp.McpToolRegistry;
import com.pengcheng.ai.mcp.McpToolResult;
import com.pengcheng.common.result.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 MCP Tool 白名单：未在 {@code ai.mcp.allowed-tools} 列表中的 Tool 必须被拒绝执行，
 * 即使调用者已通过 {@code ai:mcp:execute} 权限校验。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class McpToolWhitelistTest {

    @Mock
    private McpToolRegistry toolRegistry;

    @Mock
    private AiToolAuditService auditService;

    private AiProperties aiProperties;
    private McpServerController controller;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        controller = new McpServerController(toolRegistry, aiProperties, auditService);
    }

    @Test
    void emptyWhitelistShouldRejectAnyTool() {
        // 默认配置 allowedTools=[]、allowAll=false → 任何 Tool 都拒绝
        Result<McpToolResult> result = controller.executeTool("customer_query", new HashMap<>());

        assertThat(result.getCode()).isNotEqualTo(200);
        assertThat(result.getMessage()).contains("白名单");
        // registry 不应被调用
        verify(toolRegistry, never()).executeTool(anyString(), any());
        // 拒绝路径不入审计（避免审计被滥用扩散）
        verify(auditService, never()).recordSuccess(
                anyString(), any(), any(), any(), any(), any(),
                anyString(), anyString(), anyLong(), anyString());
    }

    @Test
    void nonWhitelistedToolShouldBeRejectedEvenWhenOthersAllowed() {
        aiProperties.getMcp().setAllowedTools(List.of("knowledge_search"));

        Result<McpToolResult> result = controller.executeTool("customer_query", new HashMap<>());

        assertThat(result.getCode()).isNotEqualTo(200);
        assertThat(result.getMessage()).contains("白名单");
        verify(toolRegistry, never()).executeTool(anyString(), any());
    }

    @Test
    void whitelistedToolShouldExecuteAndAudit() {
        aiProperties.getMcp().setAllowedTools(List.of("customer_query"));
        when(toolRegistry.executeTool(anyString(), any()))
                .thenReturn(McpToolResult.text("ok"));

        Map<String, Object> args = new HashMap<>();
        args.put("phone", "13800000000");
        Result<McpToolResult> result = controller.executeTool("customer_query", args);

        assertThat(result.getCode()).isEqualTo(200);
        verify(toolRegistry, times(1)).executeTool(anyString(), any());
        verify(auditService, times(1)).recordSuccess(
                anyString(), any(), any(), any(), any(), any(),
                anyString(), anyString(), anyLong(), anyString());
    }

    @Test
    void allowAllShouldBypassWhitelist() {
        aiProperties.getMcp().setAllowAll(true);
        // 即使 allowedTools 仍是空，allowAll=true 时任何 Tool 都允许
        when(toolRegistry.executeTool(anyString(), any()))
                .thenReturn(McpToolResult.text("ok"));

        Result<McpToolResult> result = controller.executeTool("any_tool", new HashMap<>());

        assertThat(result.getCode()).isEqualTo(200);
        verify(toolRegistry, times(1)).executeTool(anyString(), any());
    }

    @Test
    void whitelistedToolWithExecutionErrorShouldBeAuditedAsFailure() {
        aiProperties.getMcp().setAllowedTools(List.of("customer_query"));
        when(toolRegistry.executeTool(anyString(), any()))
                .thenReturn(McpToolResult.error("backend down"));

        Result<McpToolResult> result = controller.executeTool("customer_query", new HashMap<>());

        assertThat(result.getCode()).isNotEqualTo(200);
        verify(auditService, times(1)).recordFailure(
                anyString(), any(), any(), any(), any(), any(),
                anyString(), anyLong(), anyString(), any());
    }

    @Test
    void whitelistedToolThrowingExceptionShouldBeAuditedAsFailure() {
        aiProperties.getMcp().setAllowedTools(List.of("customer_query"));
        when(toolRegistry.executeTool(anyString(), any()))
                .thenThrow(new RuntimeException("boom"));

        Result<McpToolResult> result = controller.executeTool("customer_query", new HashMap<>());

        assertThat(result.getCode()).isNotEqualTo(200);
        verify(auditService, times(1)).recordFailure(
                anyString(), any(), any(), any(), any(), any(),
                anyString(), anyLong(), anyString(), any());
    }
}
