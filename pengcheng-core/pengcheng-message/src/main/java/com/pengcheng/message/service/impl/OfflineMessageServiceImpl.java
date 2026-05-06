package com.pengcheng.message.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.pengcheng.message.entity.SysChatOfflineMessage;
import com.pengcheng.message.mapper.SysChatOfflineMessageMapper;
import com.pengcheng.message.service.OfflineMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 离线消息补偿默认实现。
 *
 * <p>对应批次 2 任务 F2 / collab-checklist §4：把 V10 创建却"零引用"的
 * sys_chat_offline_message 真正接入流量，覆盖私聊 / 群聊 / 通知三类离线场景。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OfflineMessageServiceImpl implements OfflineMessageService {

    private static final int DEFAULT_PULL_LIMIT = 200;

    private final SysChatOfflineMessageMapper offlineMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enqueue(Long userId, Long messageId, String messageType, Long seq) {
        if (userId == null || messageId == null || messageType == null) {
            return;
        }
        SysChatOfflineMessage row = new SysChatOfflineMessage();
        row.setUserId(userId);
        row.setMessageId(messageId);
        row.setMessageType(messageType);
        row.setSeq(seq != null ? seq : 0L);
        row.setCreatedAt(LocalDateTime.now());
        row.setDelivered(0);
        offlineMapper.insert(row);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enqueueBatch(Collection<Long> userIds, Long messageId, String messageType, Long seq) {
        if (userIds == null || userIds.isEmpty() || messageId == null || messageType == null) {
            return;
        }
        for (Long userId : userIds) {
            if (userId == null) continue;
            enqueue(userId, messageId, messageType, seq);
        }
    }

    @Override
    public List<SysChatOfflineMessage> pullPending(Long userId, Long lastSeq, int limit) {
        if (userId == null) {
            return List.of();
        }
        long safeLastSeq = lastSeq != null ? lastSeq : 0L;
        int safeLimit = limit > 0 ? Math.min(limit, 1000) : DEFAULT_PULL_LIMIT;
        return offlineMapper.selectPendingForUser(userId, safeLastSeq, safeLimit);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markDelivered(Long userId, List<Long> ids) {
        if (userId == null || ids == null || ids.isEmpty()) {
            return 0;
        }
        // 走 BaseMapper 的 update 而非 markDelivered 拼字符串，规避 SQL 注入
        LambdaUpdateWrapper<SysChatOfflineMessage> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(SysChatOfflineMessage::getUserId, userId)
                .in(SysChatOfflineMessage::getId, ids)
                .set(SysChatOfflineMessage::getDelivered, 1)
                .set(SysChatOfflineMessage::getDeliveredAt, LocalDateTime.now());
        return offlineMapper.update(null, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int purgeDeliveredBefore(int retentionDays) {
        if (retentionDays <= 0) {
            return 0;
        }
        LocalDateTime threshold = LocalDateTime.now().minusDays(retentionDays);
        int affected = offlineMapper.purgeDeliveredBefore(threshold);
        if (affected > 0) {
            log.info("OfflineMessage 清理：删除 {} 条 {} 天前的已投递记录", affected, retentionDays);
        }
        return affected;
    }

    /** 工具方法：按入队记录给客户端建增量摘要（id 列表）。 */
    public List<Long> idsOf(List<SysChatOfflineMessage> rows) {
        if (rows == null || rows.isEmpty()) return new ArrayList<>();
        return rows.stream().map(SysChatOfflineMessage::getId).collect(Collectors.toList());
    }
}
