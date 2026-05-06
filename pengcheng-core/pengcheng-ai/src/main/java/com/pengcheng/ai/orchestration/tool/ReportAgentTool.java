package com.pengcheng.ai.orchestration.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pengcheng.ai.experiment.AiExperimentGuardService;
import com.pengcheng.ai.orchestration.AgentIntent;
import com.pengcheng.ai.orchestration.AiToolContext;
import com.pengcheng.ai.orchestration.OrchestratedChatResult;
import com.pengcheng.ai.service.AiChatService;
import com.pengcheng.ai.service.AiFallbackHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 报表智能体工具
 * <p>
 * 接入 3 级降级链 ({@link AiFallbackHandler#executeAgentChain})。
 *
 * @see WP-S6-C-2 通用 Agent 降级链
 */
@Slf4j
@Service
public class ReportAgentTool implements AiAgentTool {

    private final AiChatService aiChatService;
    private final ObjectMapper objectMapper;
    private final AiFallbackHandler fallbackHandler;
    private final AiExperimentGuardService experimentGuardService;

    @Autowired
    public ReportAgentTool(AiChatService aiChatService,
                           ObjectMapper objectMapper,
                           AiFallbackHandler fallbackHandler,
                           @org.springframework.beans.factory.annotation.Autowired(required = false)
                           AiExperimentGuardService experimentGuardService) {
        this.aiChatService = aiChatService;
        this.objectMapper = objectMapper;
        this.fallbackHandler = fallbackHandler;
        this.experimentGuardService = experimentGuardService;
    }

    @Override
    public AgentIntent supportedIntent() {
        return AgentIntent.REPORT;
    }

    @Override
    public String toolName() {
        return "report-agent";
    }

    @Override
    public OrchestratedChatResult execute(AiToolContext context) {
        Objects.requireNonNull(context, "AiToolContext must not be null");
        String message = context.message();
        if (!StringUtils.hasText(message)) {
            log.warn("[ReportAgent] 入参 message 为空，返回降级模板");
            return new OrchestratedChatResult(
                    fallbackHandler.defaultFallbackMessage(),
                    "text",
                    context.conversationId(),
                    toolName(),
                    Map.of("type", "report", "agent", toolName(), "fallback", true)
            );
        }
        final String[] displayHolder = new String[]{"text"};
        String content = fallbackHandler.executeAgentChain(() -> {
            AiChatService.ChatResult result = aiChatService.chat(
                    message,
                    context.conversationContext(),
                    context.conversationId(),
                    new AiChatService.PromptMeta(context.promptExperimentGroup(), context.promptVersion())
            );
            if (result == null) {
                if (experimentGuardService != null) experimentGuardService.onPromptExperimentFailure();
                throw new IllegalStateException("AiChatService 返回 null");
            }
            displayHolder[0] = StringUtils.hasText(result.displayType()) ? result.displayType() : "text";
            if (experimentGuardService != null) experimentGuardService.onPromptExperimentSuccess();
            return result.content();
        }, message, "report-agent");

        Map<String, Object> structuredData = buildStructuredData(content, displayHolder[0]);
        return new OrchestratedChatResult(
                content,
                displayHolder[0],
                context.conversationId(),
                toolName(),
                structuredData
        );
    }

    private Map<String, Object> buildStructuredData(String content, String displayType) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "report");
        payload.put("displayType", displayType);
        payload.put("agent", toolName());
        Object parsed = tryParseJson(content);
        if (parsed != null) {
            payload.put("data", parsed);
        } else {
            payload.put("summary", content);
        }
        return payload;
    }

    private Object tryParseJson(String content) {
        if (!StringUtils.hasText(content)) {
            return null;
        }
        String trimmed = content.trim();
        if ((!trimmed.startsWith("{") || !trimmed.endsWith("}"))
                && (!trimmed.startsWith("[") || !trimmed.endsWith("]"))) {
            return null;
        }
        try {
            return objectMapper.readValue(trimmed, Object.class);
        } catch (Exception ignore) {
            return null;
        }
    }
}
