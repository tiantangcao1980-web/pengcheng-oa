package com.pengcheng.message.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 @ 提及解析逻辑（与 ChatGroupServiceImpl#resolveAtUserIds 对齐）。
 *
 * <p>不依赖 Spring 上下文，直接复用同一正则与映射逻辑做单元验证。
 */
class AtMentionParserTest {

    private static final Pattern AT_PATTERN = Pattern.compile("@([\\u4e00-\\u9fa5_A-Za-z0-9]{1,30})");

    /** 与 ChatGroupServiceImpl#resolveAtUserIds 等价的纯函数版（用于隔离测试）。 */
    static List<Long> resolve(String content, Map<String, Long> nick2id) {
        if (content == null || content.isEmpty()) return Collections.emptyList();
        Set<String> names = new LinkedHashSet<>();
        Matcher m = AT_PATTERN.matcher(content);
        while (m.find()) names.add(m.group(1));
        if (names.isEmpty()) return Collections.emptyList();
        List<Long> result = new ArrayList<>();
        for (String n : names) {
            Long uid = nick2id.get(n);
            if (uid != null) result.add(uid);
        }
        return result;
    }

    @Test
    void emptyContent_returnsEmpty() {
        assertThat(resolve("", Map.of("张三", 1L))).isEmpty();
        assertThat(resolve(null, Map.of("张三", 1L))).isEmpty();
    }

    @Test
    void singleMention_resolved() {
        var nick2id = Map.of("张三", 100L, "李四", 200L);
        assertThat(resolve("早上好 @张三", nick2id)).containsExactly(100L);
    }

    @Test
    void multipleMentions_dedupedInOrder() {
        var nick2id = Map.of("alice", 1L, "bob", 2L, "carol", 3L);
        // alice 出现两次 → 仅一次
        assertThat(resolve("@alice 你好 @bob 帮我看 @alice 这个 @carol", nick2id))
                .containsExactly(1L, 2L, 3L);
    }

    @Test
    void unknownNicknameSilentlyDropped() {
        var nick2id = Map.of("alice", 1L);
        // bob 不在群成员里 → 必须被丢弃
        assertThat(resolve("@alice @bob @外部用户", nick2id)).containsExactly(1L);
    }

    @Test
    void atSignWithoutValidName_ignored() {
        var nick2id = Map.of("alice", 1L);
        // 单独 @ / @ + 空格 / @ + 标点 都不应解析出名字
        assertThat(resolve("@ @, @\n hi @alice", nick2id)).containsExactly(1L);
    }

    @Test
    void chineseMixedAlphaNumeric() {
        var nick2id = Map.of("产品_pm", 5L, "tech1号", 6L);
        assertThat(resolve("@产品_pm 看 @tech1号", nick2id))
                .containsExactlyInAnyOrder(5L, 6L);
    }
}
