package com.pengcheng.ai.orchestration;

import com.pengcheng.ai.config.AiProperties;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 SSE 流式响应的反压 / 客户端断开 / 超时清理。
 *
 * @see WP-S6-C SSE 反压
 */
class SseStreamCleanupTest {

    private SseStreamCleanupService newService(int timeoutSec, int hbSec) {
        AiProperties p = new AiProperties();
        p.setSseStreamTimeoutSeconds(timeoutSec);
        p.setSseHeartbeatSeconds(hbSec);
        return new SseStreamCleanupService(p);
    }

    @Test
    void clientCancelDisposesUpstreamLLMStream() {
        SseStreamCleanupService svc = newService(60, 60);
        AtomicBoolean upstreamCancelled = new AtomicBoolean(false);
        Sinks.Many<String> upstream = Sinks.many().unicast().onBackpressureBuffer();

        Flux<String> wrapped = svc.wrap(
                upstream.asFlux().doOnCancel(() -> upstreamCancelled.set(true)),
                "test-conv"
        );

        // 订阅然后立即取消
        var disposable = wrapped.subscribe();
        upstream.tryEmitNext("chunk1");
        disposable.dispose();

        // 给 Reactor 一点时间传播 cancel
        try {
            Thread.sleep(50);
        } catch (InterruptedException ignored) {}

        assertThat(upstreamCancelled.get()).isTrue();
        assertThat(svc.activeConnections()).isEqualTo(0);
    }

    @Test
    void streamCompletesNormallyWhenUpstreamCompletes() {
        SseStreamCleanupService svc = newService(60, 60);
        Flux<String> upstream = Flux.just("hello", " ", "world");
        Flux<String> wrapped = svc.wrap(upstream, "completion-test");

        StepVerifier.create(wrapped.filter(s -> !s.equals(":ka")))
                .expectNext("hello")
                .expectNext(" ")
                .expectNext("world")
                .verifyComplete();
        assertThat(svc.activeConnections()).isEqualTo(0);
    }

    @Test
    void heartbeatChunksAreEmittedPeriodically() {
        // heartbeat 1s，超时 5s
        SseStreamCleanupService svc = newService(5, 1);
        // 上游永远不发，靠 heartbeat 维持
        Flux<String> upstream = Flux.never();
        Flux<String> wrapped = svc.wrap(upstream, "hb-test");

        StepVerifier.create(wrapped.take(2).timeout(Duration.ofSeconds(4)))
                .expectNext(":ka", ":ka")
                .verifyComplete();
    }

    @Test
    void timeoutClosesChannel() {
        // 超时 1s，不发心跳
        SseStreamCleanupService svc = newService(1, 60);
        Flux<String> upstream = Flux.never();
        Flux<String> wrapped = svc.wrap(upstream, "timeout-test");

        StepVerifier.create(wrapped)
                .expectError()
                .verify(Duration.ofSeconds(3));
    }
}
