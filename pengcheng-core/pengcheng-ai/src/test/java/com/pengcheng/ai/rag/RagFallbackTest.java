package com.pengcheng.ai.rag;

import com.pengcheng.ai.config.AiProperties;
import com.pengcheng.ai.search.BM25SearchEnhancer;
import com.pengcheng.ai.service.AiFallbackHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RAG BM25 Fallback 测试 (WP-S6-C-1)。
 * <p>
 * 关键场景：
 * <ul>
 *   <li>向量检索抛异常（embedding 失败模拟） → 命中 BM25 fallback</li>
 *   <li>向量检索返回空 → 命中 BM25 fallback</li>
 *   <li>BM25 fallback 关闭时，向量失败应返回空</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class RagFallbackTest {

    private VectorStore vectorStore;
    private ChatClient chatClient;
    private AiFallbackHandler fallbackHandler;
    private BM25SearchEnhancer bm25;
    private AiProperties aiProperties;
    private DocumentProcessor documentProcessor;
    private KnowledgeBaseService service;

    @BeforeEach
    void setUp() {
        vectorStore = mock(VectorStore.class);
        chatClient = mock(ChatClient.class);
        documentProcessor = mock(DocumentProcessor.class);
        bm25 = new BM25SearchEnhancer();
        aiProperties = new AiProperties();
        fallbackHandler = new AiFallbackHandler(aiProperties);

        service = new KnowledgeBaseService(documentProcessor, vectorStore, chatClient,
                fallbackHandler, bm25, aiProperties);

        // 预先索引一些 BM25 文档
        bm25.index("doc1#0", "佣金计算规则：成交金额乘以分销比例", null);
        bm25.index("doc1#1", "客户报备流程：销售员需在 24 小时内提交报备", null);
        bm25.index("doc1#2", "项目排期管理与节点交付要求", 1L);
    }

    @Test
    void shouldFallbackToBM25WhenVectorSearchThrows() {
        // mock vectorStore.similaritySearch 抛异常（如 embedding 超时）
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new RuntimeException("DashScope embedding timeout"));

        List<String> contexts = service.retrieveContexts("佣金 分销", null);
        assertThat(contexts).isNotEmpty();
        assertThat(String.join("\n", contexts)).contains("佣金");
    }

    @Test
    void shouldFallbackToBM25WhenVectorReturnsEmpty() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        List<String> contexts = service.retrieveContexts("客户 报备", null);
        assertThat(contexts).isNotEmpty();
        assertThat(String.join("\n", contexts)).contains("报备");
    }

    @Test
    void shouldReturnEmptyWhenBM25Disabled() {
        aiProperties.getRag().getBm25().setEnabled(false);
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new RuntimeException("embedding boom"));

        List<String> contexts = service.retrieveContexts("佣金", null);
        assertThat(contexts).isEmpty();
    }

    @Test
    void shouldFilterByProjectIdInBM25() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        // 项目 1 关键字"项目排期"
        List<String> ctx = service.retrieveContexts("项目 排期", 1L);
        assertThat(String.join("\n", ctx)).contains("排期");
    }
}
