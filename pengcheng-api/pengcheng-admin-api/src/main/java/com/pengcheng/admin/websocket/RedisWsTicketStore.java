package com.pengcheng.admin.websocket;

import com.pengcheng.websocket.WsTicketStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;

/**
 * 基于 Redis 的一次性 WebSocket 鉴权 ticket 存储。
 * <p>
 * 复用现有 {@link StringRedisTemplate}（项目本身已使用 sa-token-redis-jackson +
 * spring-boot-starter-data-redis），不引入新依赖。
 * <p>
 * Key 设计：{@code ws:ticket:<ticket>} -> userId（字符串），TTL 5 分钟。
 * 校验时通过 {@code DELETE} 配合 {@code GET} 实现一次性消费。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisWsTicketStore implements WsTicketStore {

    private static final String KEY_PREFIX = "ws:ticket:";
    private static final int TICKET_LENGTH = 32;
    private static final char[] ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray();

    private final StringRedisTemplate redisTemplate;
    private final SecureRandom random = new SecureRandom();

    @Override
    public String issue(long userId, long ttlSeconds) {
        String ticket = generateTicket();
        redisTemplate.opsForValue().set(KEY_PREFIX + ticket, Long.toString(userId), ttlSeconds, TimeUnit.SECONDS);
        return ticket;
    }

    @Override
    public Long consume(String ticket) {
        if (ticket == null || ticket.isEmpty()) {
            return null;
        }
        String key = KEY_PREFIX + ticket;
        String userIdStr = redisTemplate.opsForValue().get(key);
        if (userIdStr == null) {
            return null;
        }
        // 立即作废，保证一次性
        redisTemplate.delete(key);
        try {
            return Long.parseLong(userIdStr);
        } catch (NumberFormatException e) {
            log.warn("ws-ticket userId 解析失败: {}", userIdStr);
            return null;
        }
    }

    private String generateTicket() {
        StringBuilder sb = new StringBuilder(TICKET_LENGTH);
        for (int i = 0; i < TICKET_LENGTH; i++) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }
}
