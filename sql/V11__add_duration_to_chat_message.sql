-- V11: 给聊天消息表增加 duration 列（语音时长，秒），仅 msgType=5 语音消息使用
--
-- 表名说明（以 entity @TableName 为准）：
--   - 私聊：com.pengcheng.message.entity.SysChatMessage   -> sys_chat_message
--   - 群聊：com.pengcheng.message.entity.ChatGroupMessage -> sys_chat_group_message

ALTER TABLE `sys_chat_message`
    ADD COLUMN `duration` INT NULL DEFAULT NULL COMMENT '语音消息时长(秒)，仅 msgType=5 语音消息使用' AFTER `msg_type`;

ALTER TABLE `sys_chat_group_message`
    ADD COLUMN `duration` INT NULL DEFAULT NULL COMMENT '语音消息时长(秒)，仅 msgType=5 语音消息使用' AFTER `msg_type`;
