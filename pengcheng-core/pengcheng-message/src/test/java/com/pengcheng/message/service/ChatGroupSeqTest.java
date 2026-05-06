package com.pengcheng.message.service;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 群消息 seq 严格递增验证（无 DB，模拟行级锁的 sys_chat_sequence 行为）。
 *
 * <p>真正的实现走 JdbcTemplate UPDATE → SELECT；本测试用同步块模拟 InnoDB 行级锁：
 * 同 groupId 的并发递增必须严格单调；不同 groupId 互不干扰。
 */
class ChatGroupSeqTest {

    /** 仿真 sys_chat_sequence。每个 scope 一行；UPDATE 加锁后 SELECT。 */
    static class SeqStore {
        private final Map<String, AtomicLong> rows = new HashMap<>();
        private final Object lock = new Object();

        long next(String scope) {
            synchronized (lock) {
                AtomicLong row = rows.computeIfAbsent(scope, k -> new AtomicLong(0));
                return row.incrementAndGet();
            }
        }
    }

    static long nextGroupSeq(SeqStore store, long groupId) {
        return store.next("group_" + groupId);
    }

    @Test
    void serialIncrement_strictlyMonotonic() {
        SeqStore store = new SeqStore();
        long g = 1L;
        long prev = 0L;
        for (int i = 0; i < 100; i++) {
            long s = nextGroupSeq(store, g);
            assertThat(s).isEqualTo(prev + 1);
            prev = s;
        }
    }

    @Test
    void differentGroups_independent() {
        SeqStore store = new SeqStore();
        assertThat(nextGroupSeq(store, 1L)).isEqualTo(1L);
        assertThat(nextGroupSeq(store, 2L)).isEqualTo(1L);
        assertThat(nextGroupSeq(store, 1L)).isEqualTo(2L);
        assertThat(nextGroupSeq(store, 3L)).isEqualTo(1L);
        assertThat(nextGroupSeq(store, 2L)).isEqualTo(2L);
    }

    @Test
    void concurrentSenders_noDuplicateSeq() throws Exception {
        SeqStore store = new SeqStore();
        long g = 42L;
        int threads = 16;
        int perThread = 200;
        ExecutorService pool = Executors.newFixedThreadPool(threads);

        List<Long> all = java.util.Collections.synchronizedList(new ArrayList<>());
        try {
            IntStream.range(0, threads).forEach(t -> pool.submit(() -> {
                for (int i = 0; i < perThread; i++) {
                    all.add(nextGroupSeq(store, g));
                }
            }));
        } finally {
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }

        // 所有 seq 必须唯一，且范围 1..(threads*perThread)
        assertThat(all).hasSize(threads * perThread);
        assertThat(new java.util.HashSet<>(all)).hasSize(threads * perThread);
        long max = all.stream().mapToLong(Long::longValue).max().orElse(0);
        assertThat(max).isEqualTo((long) threads * perThread);
    }
}
