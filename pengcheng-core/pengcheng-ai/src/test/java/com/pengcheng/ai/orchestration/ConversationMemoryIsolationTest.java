package com.pengcheng.ai.orchestration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pengcheng.ai.config.AiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.ValueOperations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * 验证 ConversationMemoryService 租户/用户隔离：
 * 用户 A 不能读取用户 B 的对话。
 *
 * @see ai-checklist §8
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConversationMemoryIsolationTest {

    @Mock
    private RedisOperations<String, String> redisTemplate;
    @Mock
    private ListOperations<String, String> listOperations;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private final Map<String, List<String>> listStore = new HashMap<>();
    private final Map<String, String> valueStore = new HashMap<>();

    private AiProperties properties;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        properties = new AiProperties();
        properties.setConversationMessageLimit(10);
        properties.setConversationContextWindow(3);
        properties.setConversationCompactionEnabled(false);
        properties.setConversationTtlHours(1);

        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());

        when(redisTemplate.opsForList()).thenReturn(listOperations);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.expire(anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);

        when(listOperations.rightPush(anyString(), anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            String value = invocation.getArgument(1, String.class);
            listStore.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
            return (long) listStore.get(key).size();
        });
        when(listOperations.size(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            return (long) listStore.getOrDefault(key, List.of()).size();
        });
        when(listOperations.range(anyString(), anyLong(), anyLong())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            long start = invocation.getArgument(1, Long.class);
            long end = invocation.getArgument(2, Long.class);
            return slice(listStore.getOrDefault(key, List.of()), start, end);
        });
        doAnswer(invocation -> {
            String key = invocation.getArgument(0, String.class);
            long start = invocation.getArgument(1, Long.class);
            long end = invocation.getArgument(2, Long.class);
            List<String> current = listStore.getOrDefault(key, List.of());
            listStore.put(key, new ArrayList<>(slice(current, start, end)));
            return null;
        }).when(listOperations).trim(anyString(), anyLong(), anyLong());

        when(valueOperations.get(anyString())).thenAnswer(invocation ->
                valueStore.get(invocation.getArgument(0, String.class)));
        doAnswer(invocation -> {
            String k = invocation.getArgument(0, String.class);
            String v = invocation.getArgument(1, String.class);
            valueStore.put(k, v);
            return null;
        }).when(valueOperations).set(anyString(), anyString());
    }

    private ConversationMemoryService createServiceForUser(String userId) {
        return new ConversationMemoryService(redisTemplate, objectMapper, properties) {
            @Override
            protected String resolveUserId() {
                return userId;
            }
            @Override
            protected String resolveTenantId() {
                return "0";
            }
        };
    }

    @Test
    void userACannotReadUserBConversation() {
        ConversationMemoryService userA = createServiceForUser("100");
        ConversationMemoryService userB = createServiceForUser("200");

        // 同一个 conversationId
        String convId = "conv-shared-id";
        userA.appendUserMessage(convId, "用户A 的私密内容");
        userB.appendUserMessage(convId, "用户B 的私密内容");

        // 用户 A 只能看到自己的
        String ctxA = userA.buildConversationContext(convId);
        assertThat(ctxA).contains("用户A 的私密内容");
        assertThat(ctxA).doesNotContain("用户B 的私密内容");

        // 用户 B 只能看到自己的
        String ctxB = userB.buildConversationContext(convId);
        assertThat(ctxB).contains("用户B 的私密内容");
        assertThat(ctxB).doesNotContain("用户A 的私密内容");

        // 验证 key 命名包含租户/用户前缀
        assertThat(listStore.keySet()).anyMatch(k -> k.equals("ai:memory:0:100:" + convId + ":messages"));
        assertThat(listStore.keySet()).anyMatch(k -> k.equals("ai:memory:0:200:" + convId + ":messages"));
    }

    @Test
    void anonymousUserHasOwnNamespace() {
        ConversationMemoryService anon = createServiceForUser("anon");
        anon.appendUserMessage("conv-anon", "anonymous content");
        assertThat(listStore.keySet()).anyMatch(k -> k.startsWith("ai:memory:0:anon:"));
    }

    private List<String> slice(List<String> list, long start, long end) {
        int size = list.size();
        if (size == 0) return List.of();
        int from = (int) (start < 0 ? size + start : start);
        int to = (int) (end < 0 ? size + end : end);
        if (from < 0) from = 0;
        if (to >= size) to = size - 1;
        if (from > to) return List.of();
        return list.subList(from, to + 1);
    }
}
