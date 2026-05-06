package com.pengcheng.message.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 离线消息补偿队列实体
 * <p>
 * 对应 V10__chat_enhance.sql 中的 sys_chat_offline_message 表，
 * 用于在用户 WebSocket 离线时累积待投递消息，重连时回放。
 */
@Data
@TableName("sys_chat_offline_message")
public class SysChatOfflineMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 接收用户ID
     */
    private Long userId;

    /**
     * 关联消息ID（私聊→sys_chat_message.id；群聊→sys_chat_group_message.id；通知→sys_notice.id）
     */
    private Long messageId;

    /**
     * 消息类型：chat / groupChat / notice
     */
    private String messageType;

    /**
     * 消息序列号（与原表 seq 对齐，用于增量同步）
     */
    private Long seq;

    /**
     * 入队时间
     */
    private LocalDateTime createdAt;

    /**
     * 是否已投递
     */
    private Integer delivered;

    /**
     * 投递时间
     */
    private LocalDateTime deliveredAt;
}
