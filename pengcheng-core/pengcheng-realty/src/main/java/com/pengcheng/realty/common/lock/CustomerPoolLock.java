package com.pengcheng.realty.common.lock;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 公海池领取/回收分布式锁。
 *
 * <p>实现策略：
 * <ul>
 *   <li>优先 Redis：基于 {@code SET key value NX EX} 抢锁，5s 默认 TTL，抢不到立即失败（acquire-fail-fast）。</li>
 *   <li>降级 In-Memory：未注入 {@link StringRedisTemplate} 时（单元测试 / 单机演示），
 *       退回 JVM 内 {@link ReentrantLock}。仅保护单 JVM 并发，不跨节点。</li>
 * </ul>
 */
@Slf4j
@Component
public class CustomerPoolLock {

    private static final String LOCK_KEY_PREFIX = "customer:pool:claim:";
    private static final Duration DEFAULT_TTL = Duration.ofSeconds(5);

    private final StringRedisTemplate redisTemplate;
    private final ConcurrentHashMap<String, ReentrantLock> fallbackLocks = new ConcurrentHashMap<>();

    @Autowired(required = false)
    public CustomerPoolLock(@Nullable StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        if (redisTemplate == null) {
            log.warn("StringRedisTemplate 未注入，公海池锁降级到本地 JVM 锁，仅保护单实例并发");
        }
    }

    /**
     * 在 customer 上抢锁执行 {@code action}，抢不到立刻抛 {@link IllegalStateException}。
     *
     * @param customerId 客户ID
     * @param action     业务逻辑
     * @param <R>        返回类型
     * @return 业务返回值
     */
    public <R> R lockClaim(Long customerId, java.util.function.Supplier<R> action) {
        String key = LOCK_KEY_PREFIX + customerId;
        if (redisTemplate != null) {
            String token = UUID.randomUUID().toString();
            Boolean ok = redisTemplate.opsForValue().setIfAbsent(key, token, DEFAULT_TTL);
            if (!Boolean.TRUE.equals(ok)) {
                throw new IllegalStateException("该客户正在被其他人领取，请稍后重试");
            }
            try {
                return action.get();
            } finally {
                releaseRedis(key, token);
            }
        }

        // 本地锁降级
        ReentrantLock lock = fallbackLocks.computeIfAbsent(key, k -> new ReentrantLock());
        if (!lock.tryLock()) {
            throw new IllegalStateException("该客户正在被其他人领取，请稍后重试");
        }
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    /**
     * void 版本便捷封装。
     */
    public void lockClaim(Long customerId, Runnable action) {
        lockClaim(customerId, () -> {
            action.run();
            return null;
        });
    }

    private void releaseRedis(String key, String expectedToken) {
        try {
            String current = redisTemplate.opsForValue().get(key);
            if (expectedToken.equals(current)) {
                redisTemplate.delete(key);
            }
        } catch (Exception e) {
            log.warn("释放公海池锁失败 (key={}), 等待 TTL 自动失效: {}", key, e.getMessage());
        }
    }
}
