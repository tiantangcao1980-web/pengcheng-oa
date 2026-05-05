package com.pengcheng.admin.websocket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Track K - {@link RedisWsTicketStore} 单元测试。
 * <p>
 * 覆盖：
 * <ul>
 *     <li>issue 应生成 32 字符随机串并写入 Redis（带 TTL）</li>
 *     <li>consume 命中时返回 userId 并立即删除 key（一次性消费）</li>
 *     <li>consume 未命中返回 null</li>
 *     <li>同一 ticket 重复消费第二次返回 null</li>
 *     <li>两次 issue 应生成不同 ticket</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedisWsTicketStore")
class RedisWsTicketStoreTest {

    private static final String KEY_PREFIX = "ws:ticket:";

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private RedisWsTicketStore store;

    @BeforeEach
    void setUp() {
        store = new RedisWsTicketStore(redisTemplate);
    }

    @Test
    @DisplayName("issue 应生成 32 字符随机 ticket 并写入 Redis（前缀 + userId 字符串 + 300s TTL）")
    void issueShouldGenerate32CharTicketAndWriteRedisWith300sTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        String ticket = store.issue(123L, 300L);

        assertThat(ticket).isNotNull();
        assertThat(ticket).hasSize(32);
        // 字母+数字
        assertThat(ticket).matches("[A-Za-z0-9]{32}");

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations, times(1)).set(
                keyCaptor.capture(),
                valueCaptor.capture(),
                eq(300L),
                eq(TimeUnit.SECONDS)
        );

        assertThat(keyCaptor.getValue()).startsWith(KEY_PREFIX);
        assertThat(keyCaptor.getValue()).isEqualTo(KEY_PREFIX + ticket);
        assertThat(valueCaptor.getValue()).isEqualTo("123");
    }

    @Test
    @DisplayName("consume 命中时应返回 userId 并删除 Redis 键")
    void consumeShouldReturnUserIdAndDeleteKeyWhenHit() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        String ticket = "ABCDEFGHIJKLMNOPQRSTUVWXYZ012345";
        when(valueOperations.get(KEY_PREFIX + ticket)).thenReturn("123");

        Long userId = store.consume(ticket);

        assertThat(userId).isEqualTo(123L);
        verify(redisTemplate, times(1)).delete(KEY_PREFIX + ticket);
    }

    @Test
    @DisplayName("consume 未命中应返回 null 且不调用 delete")
    void consumeShouldReturnNullWhenMiss() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        String ticket = "missingTicketXXXXXXXXXXXXXXXXXXX";
        when(valueOperations.get(KEY_PREFIX + ticket)).thenReturn(null);

        Long userId = store.consume(ticket);

        assertThat(userId).isNull();
        verify(redisTemplate, times(0)).delete(anyString());
    }

    @Test
    @DisplayName("consume 重复消费同一 ticket 第二次应返回 null（一次性消费）")
    void consumeShouldReturnNullOnSecondInvocation() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        String ticket = "OneTimeOnlyTicketAAAAAAAAAAAAAAAA";
        // 第一次返回 "123"，第二次返回 null（模拟 delete 后 key 已不存在）
        when(valueOperations.get(KEY_PREFIX + ticket)).thenReturn("123", (String) null);

        Long firstResult = store.consume(ticket);
        Long secondResult = store.consume(ticket);

        assertThat(firstResult).isEqualTo(123L);
        assertThat(secondResult).isNull();
        // 第一次命中后 delete 一次，第二次未命中不再 delete
        verify(redisTemplate, times(1)).delete(KEY_PREFIX + ticket);
    }

    @Test
    @DisplayName("issue 两次应生成不同 ticket（随机性保证）")
    void issueShouldGenerateDifferentTicketsAcrossCalls() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        String ticket1 = store.issue(1L, 300L);
        String ticket2 = store.issue(1L, 300L);

        assertThat(ticket1).isNotEqualTo(ticket2);
        verify(valueOperations, times(2)).set(anyString(), anyString(), anyLong(), eq(TimeUnit.SECONDS));
    }
}
