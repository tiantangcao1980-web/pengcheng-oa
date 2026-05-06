package com.pengcheng.admin.controller.ai;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.pengcheng.ai.audit.service.AiToolAuditService;
import com.pengcheng.ai.config.AiProperties;
import com.pengcheng.ai.mcp.McpToolRegistry;
import com.pengcheng.ai.mcp.McpToolResult;
import com.pengcheng.ai.orchestration.AgentIntent;
import com.pengcheng.ai.orchestration.AgentScene;
import com.pengcheng.common.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * MCP Server 端点
 * 提供 MCP 协议兼容的 Tool 查询和执行接口
 *
 * <p>权限说明：
 * <ul>
 *   <li>{@code ai:mcp:read}：列出工具描述（含 inputSchema）</li>
 *   <li>{@code ai:mcp:execute}：执行 Tool；同时需在 {@code ai.mcp.allowed-tools} 白名单中</li>
 *   <li>{@code admin} 角色：启用/禁用 Tool（修改运行时状态属敏感操作）</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/mcp")
@RequiredArgsConstructor
public class McpServerController {

    private final McpToolRegistry toolRegistry;
    private final AiProperties aiProperties;
    private final AiToolAuditService auditService;

    /** 列出所有已注册的 MCP Tool（含 Schema） */
    @GetMapping("/tools")
    @SaCheckPermission("ai:mcp:read")
    public Result<List<Map<String, Object>>> listTools() {
        return Result.ok(toolRegistry.getToolDescriptors());
    }

    /** 执行 MCP Tool */
    @PostMapping("/tools/{name}/execute")
    @SaCheckPermission("ai:mcp:execute")
    public Result<McpToolResult> executeTool(@PathVariable String name,
                                              @RequestBody(required = false) Map<String, Object> arguments) {
        // 二级白名单校验（防止经 ai:mcp:execute 后任意 Tool 调用）
        AiProperties.Mcp mcpCfg = aiProperties.getMcp();
        boolean allowed = mcpCfg != null && (mcpCfg.isAllowAll()
                || (mcpCfg.getAllowedTools() != null && mcpCfg.getAllowedTools().contains(name)));
        if (!allowed) {
            log.warn("[MCP] 拒绝执行非白名单工具: name={} userId={}", name, currentUserIdQuiet());
            return Result.fail("工具未在白名单中: " + name);
        }

        Long userId = currentUserIdQuiet();
        List<String> roleCodes = currentRoleCodesQuiet();
        long start = System.currentTimeMillis();
        String reqSummary = summarize(name, arguments);

        try {
            McpToolResult result = toolRegistry.executeTool(name, arguments != null ? arguments : Collections.emptyMap());
            long latency = System.currentTimeMillis() - start;
            if (result.isError()) {
                String err = result.content() != null && !result.content().isEmpty()
                        ? String.valueOf(result.content().get(0).get("text"))
                        : "tool error";
                auditService.recordFailure(name, AgentScene.ADMIN, AgentIntent.GENERAL, null,
                        userId, roleCodes, reqSummary, latency, "MCP", new RuntimeException(err));
                return Result.fail(err);
            }
            String respSummary = result.content() != null && !result.content().isEmpty()
                    ? String.valueOf(result.content().get(0).get("text"))
                    : "";
            auditService.recordSuccess(name, AgentScene.ADMIN, AgentIntent.GENERAL, null,
                    userId, roleCodes, reqSummary, respSummary, latency, "MCP");
            return Result.ok(result);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            auditService.recordFailure(name, AgentScene.ADMIN, AgentIntent.GENERAL, null,
                    userId, roleCodes, reqSummary, latency, "MCP", e);
            log.error("[MCP] 执行 Tool 异常: name={}", name, e);
            return Result.fail("工具执行异常: " + e.getMessage());
        }
    }

    /** 启用 MCP Tool */
    @PostMapping("/tools/{name}/enable")
    @SaCheckRole("admin")
    public Result<Void> enableTool(@PathVariable String name) {
        toolRegistry.enable(name);
        return Result.ok();
    }

    /** 禁用 MCP Tool */
    @PostMapping("/tools/{name}/disable")
    @SaCheckRole("admin")
    public Result<Void> disableTool(@PathVariable String name) {
        toolRegistry.disable(name);
        return Result.ok();
    }

    private Long currentUserIdQuiet() {
        try {
            return StpUtil.getLoginIdAsLong();
        } catch (Exception ex) {
            return null;
        }
    }

    private List<String> currentRoleCodesQuiet() {
        try {
            return StpUtil.getRoleList();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String summarize(String toolName, Map<String, Object> arguments) {
        String args = arguments != null ? arguments.toString() : "{}";
        if (args.length() > 400) {
            args = args.substring(0, 400);
        }
        return "tool=" + toolName + " args=" + args;
    }
}
