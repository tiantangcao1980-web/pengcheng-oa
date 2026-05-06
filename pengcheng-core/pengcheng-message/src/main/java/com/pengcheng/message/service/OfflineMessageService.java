package com.pengcheng.message.service;

import com.pengcheng.message.entity.SysChatOfflineMessage;

import java.util.Collection;
import java.util.List;

/**
 * 离线消息补偿服务。
 *
 * <p>当 WebSocket 用户离线时，私聊 / 群聊 / 通知投递失败的消息会写入
 * {@code sys_chat_offline_message} 队列；用户重连后通过 {@link #pullPending}
 * 按 lastSeq 拉取增量并 {@link #markDelivered} 标记完成。
 */
public interface OfflineMessageService {

    String TYPE_CHAT = "chat";
    String TYPE_GROUP_CHAT = "groupChat";
    String TYPE_NOTICE = "notice";

    /**
     * 入队一条离线消息。userId 为接收方；调用方负责判定 receiver 是否真的离线。
     */
    void enqueue(Long userId, Long messageId, String messageType, Long seq);

    /**
     * 批量入队（群消息常用：一次给所有离线成员入队）。
     */
    void enqueueBatch(Collection<Long> userIds, Long messageId, String messageType, Long seq);

    /**
     * 拉取指定用户 lastSeq 之后的待投递消息。
     *
     * @param userId  接收方
     * @param lastSeq 客户端上次确认的 seq；首次连接传 0
     * @param limit   拉取上限
     */
    List<SysChatOfflineMessage> pullPending(Long userId, Long lastSeq, int limit);

    /**
     * 标记一批消息为已投递。
     */
    int markDelivered(Long userId, List<Long> ids);

    /**
     * 清理 N 天前的已投递记录（定时任务调用）。
     */
    int purgeDeliveredBefore(int retentionDays);
}
