package com.pengcheng.ai.orchestration;

import com.pengcheng.ai.config.AiProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SSE 流式响应清理 / 反压辅助服务（批次 4-E P1）。
 * <p>
 * 职责：
 * <ul>
 *   <li>反压：用 Reactor {@code Sinks.Many.unicast()} 包裹底层 LLM 流，背压自然按需拉取</li>
 *   <li>超时：默认 {@code pengcheng.ai.sseStreamTimeoutSeconds} 秒（默认 60s）超时关闭通道</li>
 *   <li>心跳：每 {@code pengcheng.ai.sseHeartbeatSeconds}（默认 15s）发送 {@code :ka}（SSE keep-alive 注释）</li>
 *   <li>客户端断开（{@code doOnCancel}）→ dispose 上游订阅，触发 LLM stream 取消</li>
 *   <li>连接计数 {@link #activeConnections()} 暴露监控数据</li>
 * </ul>
 * <p>
 * 用法：将上游 Flux 用 {@link #wrap} 包一层；返回的 Flux 直接交给 SseEmitter / WebFlux。
 *
 * @see WP-S6-C SSE 反压
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SseStreamCleanupService {

    private final AiProperties aiProperties;
    private final AtomicInteger activeCounter = new AtomicInteger(0);

    /**
     * 包装上游 Flux，加入反压 / 超时 / 心跳 / 客户端断开清理。
     *
     * @param upstream LLM 上游流
     * @param tag      调试标签（如 conversationId）
     */
    public Flux<String> wrap(Flux<String> upstream, String tag) {
        if (upstream == null) {
            return Flux.empty();
        }
        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();

        Disposable subscription = upstream.subscribe(
                chunk -> {
                    Sinks.EmitResult r = sink.tryEmitNext(chunk);
                    if (r.isFailure()) {
                        log.warn("[SSE:{}] 反压队列写入失败 result={}", tag, r);
                    }
                },
                err -> {
                    log.warn("[SSE:{}] 上游错误: {}", tag, err.getMessage());
                    sink.tryEmitError(err);
                },
                sink::tryEmitComplete
        );

        long timeoutSec = Math.max(1, aiProperties.getSseStreamTimeoutSeconds());
        long heartbeatSec = Math.max(1, aiProperties.getSseHeartbeatSeconds());

        // 心跳：周期性向 sink 发送 ":ka"；sink 完成 / 出错时 emit 失败会自动停止
        Disposable hb = reactor.core.scheduler.Schedulers.parallel()
                .schedulePeriodically(() -> {
                    Sinks.EmitResult r = sink.tryEmitNext(":ka");
                    if (r.isFailure()) {
                        // sink 已终止，停止心跳由 doFinally 处理
                    }
                }, heartbeatSec, heartbeatSec, java.util.concurrent.TimeUnit.SECONDS);

        return sink.asFlux()
                .timeout(Duration.ofSeconds(timeoutSec))
                .doOnSubscribe(s -> {
                    int n = activeCounter.incrementAndGet();
                    log.debug("[SSE:{}] subscribe, active={}", tag, n);
                })
                .doOnCancel(() -> {
                    log.info("[SSE:{}] 客户端断开 → cancel upstream", tag);
                    if (!subscription.isDisposed()) {
                        subscription.dispose();
                    }
                })
                .doOnError(err -> {
                    log.warn("[SSE:{}] 流异常: {}", tag, err.getMessage());
                    if (!subscription.isDisposed()) {
                        subscription.dispose();
                    }
                })
                .doFinally(signal -> {
                    int n = activeCounter.decrementAndGet();
                    log.debug("[SSE:{}] finally signal={}, active={}", tag, signal, n);
                    if (!hb.isDisposed()) {
                        hb.dispose();
                    }
                    if (!subscription.isDisposed()) {
                        subscription.dispose();
                    }
                });
    }

    public int activeConnections() {
        return activeCounter.get();
    }
}
