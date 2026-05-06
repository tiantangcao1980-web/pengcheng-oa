package com.pengcheng.ai.service;

import com.pengcheng.ai.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * AI 服务降级处理器（批次 4-E 增强为 3 级降级链）
 * <p>
 * 通用降级链（Agent 入口使用）：
 * <ol>
 *   <li>L1：LLM 调用失败 → 降级到模板回复（"AI 暂时不可用，已转人工"）</li>
 *   <li>L2：工具调用失败 → 降级到 RAG 查询</li>
 *   <li>L3：多次失败触发熔断（{@code AiExperimentGuardService}）</li>
 * </ol>
 * <p>
 * 旧的业务降级（仍兼容）：
 * <ul>
 *   <li>智能佣金计算失败 → 回退手动录入模式（返回 null）</li>
 *   <li>智能判客失败 → 回退规则引擎判客</li>
 *   <li>RAG 问答失败 → 返回"AI服务暂时不可用"提示</li>
 *   <li>成交概率计算失败 → 保留上次评分</li>
 * </ul>
 *
 * @see WP-S6-C-2 通用 Agent 降级链
 */
@Slf4j
@Component
public class AiFallbackHandler {

    private static final String DEFAULT_FALLBACK_MESSAGE =
            "AI 暂时不可用，已转人工。如需紧急处理请联系相关人员。";

    private final AiProperties aiProperties;
    private final FallbackRagBridge ragBridge;

    /**
     * 构造器：在没有 RAG 桥接器时（早期初始化或单元测试场景）退化为不调 L2。
     */
    public AiFallbackHandler(AiProperties aiProperties) {
        this(aiProperties, null);
    }

    @Autowired
    public AiFallbackHandler(AiProperties aiProperties,
                             @org.springframework.beans.factory.annotation.Autowired(required = false)
                             FallbackRagBridge ragBridge) {
        this.aiProperties = aiProperties;
        this.ragBridge = ragBridge;
    }

    /**
     * 执行 AI 操作，失败时使用降级逻辑（旧 API，保留兼容）。
     *
     * @param aiOperation   AI 操作
     * @param fallback      降级操作
     * @param operationName 操作名称（用于日志）
     */
    public <T> T executeWithFallback(Supplier<T> aiOperation, Supplier<T> fallback, String operationName) {
        if (!aiProperties.isEnabled()) {
            log.info("AI 服务已禁用，使用降级策略: {}", operationName);
            return fallback.get();
        }
        try {
            return aiOperation.get();
        } catch (Exception e) {
            log.warn("AI 服务调用失败 [{}]，启用降级策略: {}", operationName, e.getMessage());
            return fallback.get();
        }
    }

    /**
     * 通用 3 级降级链（Agent 入口使用）。
     * <ul>
     *   <li>L1: 主操作失败 → 模板回复</li>
     *   <li>L2: 当 query 非空且 RAG 桥接器可用 → 尝试 RAG fallback</li>
     *   <li>L3: 上层 ExperimentGuardService 在多次失败后熔断（由调用方触发 onFailure）</li>
     * </ul>
     *
     * @param operation     主 AI 操作
     * @param query         可选的用户原始 query（L2 RAG 用）
     * @param operationName 用于日志
     * @return 主操作结果或降级文本
     */
    public String executeAgentChain(Supplier<String> operation, String query, String operationName) {
        if (!aiProperties.isEnabled()) {
            log.info("[FallbackChain] AI 已禁用 [{}], 直接降级", operationName);
            return DEFAULT_FALLBACK_MESSAGE;
        }
        try {
            String result = operation.get();
            if (result != null && !result.isBlank()) {
                return result;
            }
            log.warn("[FallbackChain] 主操作返回空 [{}]，进入 L2 RAG fallback", operationName);
        } catch (Exception ex) {
            log.warn("[FallbackChain] L1 主操作失败 [{}]: {}", operationName, ex.getMessage());
        }

        // L2: RAG fallback
        if (ragBridge != null && query != null && !query.isBlank()) {
            try {
                String ragAnswer = ragBridge.queryRag(query);
                if (ragAnswer != null && !ragAnswer.isBlank()) {
                    log.info("[FallbackChain] L2 RAG fallback 命中 [{}]", operationName);
                    return ragAnswer;
                }
            } catch (Exception ex) {
                log.warn("[FallbackChain] L2 RAG fallback 失败 [{}]: {}", operationName, ex.getMessage());
            }
        }

        // L3：模板回复（熔断由 ExperimentGuardService 在调用方负责）
        return DEFAULT_FALLBACK_MESSAGE;
    }

    /**
     * RAG 问答降级：返回不可用提示（旧 API）。
     */
    public String ragFallbackMessage() {
        return "AI服务暂时不可用，请稍后再试或联系相关人员获取帮助。";
    }

    /**
     * 默认 Agent 降级文本，单元测试 / 调用方需要时可读取。
     */
    public String defaultFallbackMessage() {
        return DEFAULT_FALLBACK_MESSAGE;
    }

    /**
     * RAG 桥接器接口：解耦 AiFallbackHandler 对 KnowledgeBaseService 的硬依赖，
     * 单元测试可注入 fake 实现。
     */
    public interface FallbackRagBridge {
        String queryRag(String question);
    }
}
