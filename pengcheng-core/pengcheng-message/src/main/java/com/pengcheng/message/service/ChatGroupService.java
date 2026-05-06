package com.pengcheng.message.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pengcheng.message.entity.ChatGroup;
import com.pengcheng.message.entity.ChatGroupMember;
import com.pengcheng.message.entity.ChatGroupMessage;

import java.util.List;

/**
 * 群聊服务接口
 */
public interface ChatGroupService {
    
    /**
     * 创建群聊
     */
    ChatGroup createGroup(String name, Long ownerId, List<Long> memberIds);
    
    /**
     * 获取用户的群列表
     */
    List<ChatGroup> getUserGroups(Long userId);
    
    /**
     * 获取群详情
     */
    ChatGroup getGroupDetail(Long groupId);
    
    /**
     * 更新群信息
     */
    void updateGroup(ChatGroup group);
    
    /**
     * 解散群聊
     */
    void dissolveGroup(Long groupId, Long operatorId);
    
    /**
     * 退出群聊
     */
    void quitGroup(Long groupId, Long userId);
    
    /**
     * 添加群成员
     */
    void addMembers(Long groupId, List<Long> userIds, Long operatorId);
    
    /**
     * 移除群成员
     */
    void removeMember(Long groupId, Long userId, Long operatorId);
    
    /**
     * 获取群成员列表
     */
    List<ChatGroupMember> getGroupMembers(Long groupId);
    
    /**
     * 设置管理员
     */
    void setAdmin(Long groupId, Long userId, boolean isAdmin, Long operatorId);
    
    /**
     * 设置群成员禁言
     */
    void setMuted(Long groupId, Long userId, boolean muted, Long operatorId);
    
    /**
     * 转让群主
     */
    void transferOwner(Long groupId, Long newOwnerId, Long operatorId);
    
    /**
     * 发送群消息
     */
    ChatGroupMessage sendMessage(Long groupId, Long senderId, String content, Integer msgType);

    /**
     * 发送群消息（支持 @ 提及解析）。
     * <p>
     * content 中形如 {@code @张三 @李四} 的片段会被解析成 user_id 列表写入
     * {@code sys_chat_group_message.at_user_ids}（逗号分隔）。
     */
    ChatGroupMessage sendMessage(Long groupId, Long senderId, String content, Integer msgType, Long replyToId);

    /**
     * 群消息序列号生成（INCR group_{groupId}）。
     * <p>
     * 借助 sys_chat_sequence 行级 UPDATE 保证单群内严格递增，
     * 用于客户端 ACK / 增量同步。
     */
    long nextGroupSeq(Long groupId);

    /**
     * 获取群消息历史
     */
    IPage<ChatGroupMessage> getMessageHistory(Long groupId, int page, int pageSize);
    
    /**
     * 检查用户是否是群成员
     */
    boolean isMember(Long groupId, Long userId);
    
    /**
     * 获取群内所有成员ID
     */
    List<Long> getMemberIds(Long groupId);
}
