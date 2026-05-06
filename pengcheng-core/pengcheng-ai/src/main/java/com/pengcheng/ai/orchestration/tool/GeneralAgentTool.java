package com.pengcheng.ai.orchestration.tool;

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

import java.util.Objects;

/**
 * 通用智能体工具
 * <p>
 * 接入 3 级降级链 ({@link AiFallbackHandler#executeAgentChain})。
 *
 * @see WP-S6-C-2 通用 Agent 降级链
 */
@Slf4j
@Service
public class GeneralAgentTool implements AiAgentTool {

    private final AiChatService aiChatService;
    private final AiFallbackHandler fallbackHandler;
    private final AiExperimentGuardService experimentGuardService;

    @Autowired
    public GeneralAgentTool(AiChatService aiChatService,
                            AiFallbackHandler fallbackHandler,
                            @org.springframework.beans.factory.annotation.Autowired(required = false)
                            AiExperimentGuardService experimentGuardService) {
        this.aiChatService = aiChatService;
        this.fallbackHandler = fallbackHandler;
        this.experimentGuardService = experimentGuardService;
    }

    @Override
    public AgentIntent supportedIntent() {
        return AgentIntent.GENERAL;
    }

    @Override
    public String toolName() {
        return "general-agent";
    }

    @Override
    public OrchestratedChatResult execute(AiToolContext context) {
        Objects.requireNonNull(context, "AiToolContext must not be null");
        String message = context.message();
        if (!StringUtils.hasText(message)) {
            log.warn("[GeneralAgent] 入参 message 为空，返回降级模板");
            return new OrchestratedChatResult(
                    fallbackHandler.defaultFallbackMessage(),
                    "text",
                    context.conversationId(),
                    toolName()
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
            if (StringUtils.hasText(result.displayType())) {
                displayHolder[0] = result.displayType();
            }
            if (experimentGuardService != null) experimentGuardService.onPromptExperimentSuccess();
            return result.content();
        }, message, "general-agent");

        return new OrchestratedChatResult(
                content,
                displayHolder[0],
                context.conversationId(),
                toolName()
        );
    }
}
