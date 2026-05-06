package com.pengcheng.ai.rag;

import com.pengcheng.ai.service.AiFallbackHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/**
 * 把 {@link KnowledgeBaseService} 接入 {@link AiFallbackHandler} 的 L2 RAG fallback。
 * <p>
 * 通过 {@link ApplicationContextAware} 在第一次调用时懒查 {@link KnowledgeBaseService}，
 * 而不是在构造期注入 — 这样彻底打破
 * {@code AiFallbackHandler ← Bridge ← KnowledgeBaseService → ... → AiFallbackHandler}
 * 的循环依赖（之前用 {@code @Lazy} 仅缓解、未根除，需要靠
 * {@code spring.main.allow-circular-references=true} 兜底；本实现无需该兜底）。
 * <p>
 * Service 引用用 {@code volatile} + 双重检查缓存，避免每次调用都走容器查找。
 *
 * @see com.pengcheng.ai.service.AiFallbackHandler
 */
@Slf4j
@Component
public class KnowledgeBaseFallbackBridge
        implements AiFallbackHandler.FallbackRagBridge, ApplicationContextAware {

    private ApplicationContext applicationContext;
    private volatile KnowledgeBaseService cachedService;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    @Override
    public String queryRag(String question) {
        KnowledgeBaseService service = resolveService();
        if (service == null) {
            return null;
        }
        try {
            return service.queryKnowledge(question, null);
        } catch (Exception ex) {
            log.warn("[FallbackBridge] RAG 查询失败: {}", ex.getMessage());
            return null;
        }
    }

    private KnowledgeBaseService resolveService() {
        KnowledgeBaseService local = cachedService;
        if (local != null) {
            return local;
        }
        synchronized (this) {
            if (cachedService == null && applicationContext != null) {
                try {
                    cachedService = applicationContext.getBean(KnowledgeBaseService.class);
                } catch (BeansException e) {
                    log.debug("[FallbackBridge] KnowledgeBaseService 暂未就绪: {}", e.getMessage());
                }
            }
            return cachedService;
        }
    }
}
