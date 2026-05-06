package com.pengcheng.message.service;

import com.pengcheng.message.entity.SysChatOfflineMessage;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 离线消息补偿语义验证（无 DB，用模拟队列）。
 *
 * <p>覆盖：
 * 1. enqueue → 队列长度增加；
 * 2. pullPending 按 lastSeq 升序返回；
 * 3. markDelivered 后再次 pull 不再包含；
 * 4. 群消息 enqueueBatch 给所有目标用户都建一条；
 * 5. lastSeq 大于现有 seq 时返回空。
 */
class OfflineMessageBackfillTest {

    /** 与 OfflineMessageServiceImpl 行为对齐的内存版仿真。 */
    static class SimQueue {
        private final AtomicLong idSeq = new AtomicLong(1);
        private final List<SysChatOfflineMessage> rows = new ArrayList<>();

        void enqueue(Long userId, Long messageId, String type, Long seq) {
            SysChatOfflineMessage r = new SysChatOfflineMessage();
            r.setId(idSeq.getAndIncrement());
            r.setUserId(userId);
            r.setMessageId(messageId);
            r.setMessageType(type);
            r.setSeq(seq);
            r.setCreatedAt(LocalDateTime.now());
            r.setDelivered(0);
            rows.add(r);
        }

        void enqueueBatch(List<Long> userIds, Long messageId, String type, Long seq) {
            for (Long uid : userIds) enqueue(uid, messageId, type, seq);
        }

        List<SysChatOfflineMessage> pullPending(Long userId, Long lastSeq, int limit) {
            return rows.stream()
                    .filter(r -> r.getUserId().equals(userId)
                            && r.getDelivered() == 0
                            && r.getSeq() > lastSeq)
                    .sorted((a, b) -> Long.compare(a.getSeq(), b.getSeq()))
                    .limit(limit)
                    .toList();
        }

        int markDelivered(Long userId, List<Long> ids) {
            int c = 0;
            for (SysChatOfflineMessage r : rows) {
                if (r.getUserId().equals(userId) && ids.contains(r.getId())) {
                    r.setDelivered(1);
                    r.setDeliveredAt(LocalDateTime.now());
                    c++;
                }
            }
            return c;
        }

        int total() { return rows.size(); }
    }

    @Test
    void enqueueIncrementsRowCount() {
        SimQueue q = new SimQueue();
        q.enqueue(1L, 100L, "chat", 5L);
        q.enqueue(1L, 101L, "chat", 6L);
        assertThat(q.total()).isEqualTo(2);
    }

    @Test
    void pullPending_sortedBySeqAsc_andRespectsLastSeq() {
        SimQueue q = new SimQueue();
        q.enqueue(7L, 1L, "chat", 10L);
        q.enqueue(7L, 2L, "chat", 12L);
        q.enqueue(7L, 3L, "chat", 11L);

        List<SysChatOfflineMessage> r = q.pullPending(7L, 0L, 100);
        assertThat(r).extracting(SysChatOfflineMessage::getSeq).containsExactly(10L, 11L, 12L);

        List<SysChatOfflineMessage> r2 = q.pullPending(7L, 10L, 100);
        assertThat(r2).extracting(SysChatOfflineMessage::getSeq).containsExactly(11L, 12L);
    }

    @Test
    void markDelivered_removesFromSubsequentPulls() {
        SimQueue q = new SimQueue();
        q.enqueue(9L, 200L, "groupChat", 50L);
        q.enqueue(9L, 201L, "groupChat", 51L);

        List<SysChatOfflineMessage> r = q.pullPending(9L, 0L, 100);
        assertThat(r).hasSize(2);
        List<Long> ids = r.stream().map(SysChatOfflineMessage::getId).toList();

        int updated = q.markDelivered(9L, ids);
        assertThat(updated).isEqualTo(2);

        assertThat(q.pullPending(9L, 0L, 100)).isEmpty();
    }

    @Test
    void enqueueBatch_perTargetRow() {
        SimQueue q = new SimQueue();
        q.enqueueBatch(List.of(11L, 12L, 13L), 999L, "groupChat", 100L);
        assertThat(q.total()).isEqualTo(3);
        assertThat(q.pullPending(11L, 0L, 10)).hasSize(1);
        assertThat(q.pullPending(12L, 0L, 10)).hasSize(1);
        assertThat(q.pullPending(13L, 0L, 10)).hasSize(1);
    }

    @Test
    void lastSeqAhead_returnsEmpty() {
        SimQueue q = new SimQueue();
        q.enqueue(5L, 1L, "chat", 10L);
        assertThat(q.pullPending(5L, 100L, 10)).isEmpty();
    }

    @Test
    void otherUserNotAffected() {
        SimQueue q = new SimQueue();
        q.enqueue(1L, 1L, "chat", 1L);
        q.enqueue(2L, 2L, "chat", 2L);
        assertThat(q.pullPending(1L, 0L, 10)).hasSize(1);
        assertThat(q.pullPending(2L, 0L, 10)).hasSize(1);
        assertThat(q.pullPending(3L, 0L, 10)).isEmpty();
    }
}
