package com.pengcheng.ai.service;

import com.pengcheng.ai.config.AiProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 AiFallbackHandler 的 3 级降级链 (WP-S6-C-2)：
 * <ul>
 *   <li>L1：主操作正常 → 返回主结果</li>
 *   <li>L1 失败 + L2 RAG 命中 → 返回 RAG 结果</li>
 *   <li>L1 失败 + L2 失败 → 返回模板回复</li>
 *   <li>主操作返回空 → 触发 L2</li>
 *   <li>AI 全局禁用 → 直接 L3 模板</li>
 * </ul>
 */
class AgentFallbackChainTest {

    @Test
    void l1Success_returnsMainResult() {
        AiProperties props = new AiProperties();
        AiFallbackHandler h = new AiFallbackHandler(props, q -> "RAG-ANSWER");

        String r = h.executeAgentChain(() -> "MAIN-OK", "any q", "test-op");
        assertThat(r).isEqualTo("MAIN-OK");
    }

    @Test
    void l1FailureL2RagHit_returnsRagResult() {
        AiProperties props = new AiProperties();
        AiFallbackHandler h = new AiFallbackHandler(props, q -> "rag-result-" + q);

        String r = h.executeAgentChain(() -> {
            throw new RuntimeException("LLM down");
        }, "客户报备", "test-op");
        assertThat(r).isEqualTo("rag-result-客户报备");
    }

    @Test
    void l1FailureL2FailureL3Fallback_returnsTemplate() {
        AiProperties props = new AiProperties();
        AiFallbackHandler h = new AiFallbackHandler(props, q -> { throw new RuntimeException("rag boom"); });

        String r = h.executeAgentChain(() -> { throw new RuntimeException("LLM down"); }, "q", "test-op");
        assertThat(r).contains("AI 暂时不可用");
    }

    @Test
    void l1NullL2Hit_returnsRag() {
        AiProperties props = new AiProperties();
        AiFallbackHandler h = new AiFallbackHandler(props, q -> "from-rag");

        String r = h.executeAgentChain(() -> null, "q", "test-op");
        assertThat(r).isEqualTo("from-rag");
    }

    @Test
    void aiDisabled_returnsTemplateImmediately() {
        AiProperties props = new AiProperties();
        props.setEnabled(false);
        AiFallbackHandler h = new AiFallbackHandler(props, q -> "rag");

        String r = h.executeAgentChain(() -> "should-not-run", "q", "test-op");
        assertThat(r).contains("AI 暂时不可用");
    }

    @Test
    void noRagBridge_l1FailureFallsbackDirectlyToTemplate() {
        AiProperties props = new AiProperties();
        AiFallbackHandler h = new AiFallbackHandler(props, null);

        String r = h.executeAgentChain(() -> { throw new RuntimeException("oops"); }, "q", "test-op");
        assertThat(r).contains("AI 暂时不可用");
    }
}
