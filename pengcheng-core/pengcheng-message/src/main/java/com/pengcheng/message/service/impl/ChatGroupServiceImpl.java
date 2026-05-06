package com.pengcheng.message.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pengcheng.message.entity.ChatGroup;
import com.pengcheng.message.entity.ChatGroupMember;
import com.pengcheng.message.entity.ChatGroupMessage;
import com.pengcheng.system.entity.SysUser;
import com.pengcheng.message.mapper.ChatGroupMapper;
import com.pengcheng.message.mapper.ChatGroupMemberMapper;
import com.pengcheng.message.mapper.ChatGroupMessageMapper;
import com.pengcheng.system.mapper.SysUserMapper;
import com.pengcheng.message.service.ChatGroupService;
import com.pengcheng.message.service.OfflineMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 群聊服务实现
 */
@Service
@RequiredArgsConstructor
public class ChatGroupServiceImpl implements ChatGroupService {

    /** 解析形如 "@昵称" 的片段：以 @ 开头、非空白结尾，最长 30 字符 */
    private static final Pattern AT_PATTERN = Pattern.compile("@([\\u4e00-\\u9fa5_A-Za-z0-9]{1,30})");

    private final ChatGroupMapper groupMapper;
    private final ChatGroupMemberMapper memberMapper;
    private final ChatGroupMessageMapper messageMapper;
    private final SysUserMapper userMapper;
    private final JdbcTemplate jdbcTemplate;

    /** 可选注入：离线消息补偿服务（不依赖时仍可工作） */
    @Autowired(required = false)
    private OfflineMessageService offlineMessageService;
    
    @Override
    @Transactional
    public ChatGroup createGroup(String name, Long ownerId, List<Long> memberIds) {
        // 创建群
        ChatGroup group = new ChatGroup();
        group.setName(name);
        group.setOwnerId(ownerId);
        group.setStatus(1);
        group.setMaxMembers(200);
        groupMapper.insert(group);
        
        // 添加群主为成员
        ChatGroupMember ownerMember = new ChatGroupMember();
        ownerMember.setGroupId(group.getId());
        ownerMember.setUserId(ownerId);
        ownerMember.setRole(2); // 群主
        memberMapper.insert(ownerMember);
        
        // 添加其他成员
        if (memberIds != null && !memberIds.isEmpty()) {
            for (Long userId : memberIds) {
                if (!userId.equals(ownerId)) {
                    ChatGroupMember member = new ChatGroupMember();
                    member.setGroupId(group.getId());
                    member.setUserId(userId);
                    member.setRole(0); // 普通成员
                    memberMapper.insert(member);
                }
            }
        }
        
        // 发送系统消息
        SysUser owner = userMapper.selectById(ownerId);
        sendSystemMessage(group.getId(), owner.getNickname() + " 创建了群聊");
        
        return group;
    }
    
    @Override
    public List<ChatGroup> getUserGroups(Long userId) {
        List<ChatGroup> groups = groupMapper.selectUserGroups(userId);
        // 填充最新消息
        for (ChatGroup group : groups) {
            ChatGroupMessage latestMsg = messageMapper.selectLatestMessage(group.getId());
            if (latestMsg != null) {
                String content = latestMsg.getContent();
                if (latestMsg.getMsgType() == 2) {
                    content = "[图片]";
                } else if (latestMsg.getMsgType() == 4) {
                    content = "[系统消息] " + content;
                }
                group.setLastMessage(latestMsg.getSenderName() + ": " + content);
                group.setLastMessageTime(latestMsg.getSendTime());
            }
        }
        return groups;
    }
    
    @Override
    public ChatGroup getGroupDetail(Long groupId) {
        ChatGroup group = groupMapper.selectGroupDetail(groupId);
        if (group != null) {
            group.setMembers(memberMapper.selectGroupMembers(groupId));
        }
        return group;
    }
    
    @Override
    public void updateGroup(ChatGroup group) {
        group.setUpdateTime(LocalDateTime.now());
        groupMapper.updateById(group);
    }
    
    @Override
    @Transactional
    public void dissolveGroup(Long groupId, Long operatorId) {
        ChatGroup group = groupMapper.selectById(groupId);
        if (group == null) {
            throw new RuntimeException("群不存在");
        }
        if (!group.getOwnerId().equals(operatorId)) {
            throw new RuntimeException("只有群主可以解散群聊");
        }
        
        // 更新群状态为解散
        group.setStatus(0);
        groupMapper.updateById(group);
        
        // 删除所有成员
        memberMapper.delete(new LambdaQueryWrapper<ChatGroupMember>()
                .eq(ChatGroupMember::getGroupId, groupId));
    }
    
    @Override
    @Transactional
    public void quitGroup(Long groupId, Long userId) {
        ChatGroupMember member = memberMapper.selectMemberInfo(groupId, userId);
        if (member == null) {
            throw new RuntimeException("你不是该群成员");
        }
        if (member.getRole() == 2) {
            throw new RuntimeException("群主不能退出群聊，请先转让群主或解散群聊");
        }
        
        memberMapper.deleteById(member.getId());
        
        // 发送系统消息
        SysUser user = userMapper.selectById(userId);
        sendSystemMessage(groupId, user.getNickname() + " 退出了群聊");
    }
    
    @Override
    @Transactional
    public void addMembers(Long groupId, List<Long> userIds, Long operatorId) {
        ChatGroup group = groupMapper.selectById(groupId);
        if (group == null || group.getStatus() == 0) {
            throw new RuntimeException("群不存在或已解散");
        }
        
        // 检查操作者权限
        ChatGroupMember operator = memberMapper.selectMemberInfo(groupId, operatorId);
        if (operator == null) {
            throw new RuntimeException("你不是该群成员");
        }
        
        // 获取当前成员数
        int currentCount = memberMapper.selectMemberIds(groupId).size();
        if (currentCount + userIds.size() > group.getMaxMembers()) {
            throw new RuntimeException("超过群最大成员数限制");
        }
        
        SysUser operatorUser = userMapper.selectById(operatorId);
        StringBuilder addedNames = new StringBuilder();
        
        for (Long userId : userIds) {
            // 检查是否已是成员
            ChatGroupMember existing = memberMapper.selectMemberInfo(groupId, userId);
            if (existing == null) {
                ChatGroupMember member = new ChatGroupMember();
                member.setGroupId(groupId);
                member.setUserId(userId);
                member.setRole(0);
                memberMapper.insert(member);
                
                SysUser user = userMapper.selectById(userId);
                if (addedNames.length() > 0) {
                    addedNames.append("、");
                }
                addedNames.append(user.getNickname());
            }
        }
        
        if (addedNames.length() > 0) {
            sendSystemMessage(groupId, operatorUser.getNickname() + " 邀请 " + addedNames + " 加入了群聊");
        }
    }
    
    @Override
    @Transactional
    public void removeMember(Long groupId, Long userId, Long operatorId) {
        ChatGroupMember operator = memberMapper.selectMemberInfo(groupId, operatorId);
        if (operator == null || operator.getRole() < 1) {
            throw new RuntimeException("没有权限移除成员");
        }
        
        ChatGroupMember member = memberMapper.selectMemberInfo(groupId, userId);
        if (member == null) {
            throw new RuntimeException("该用户不是群成员");
        }
        if (member.getRole() >= operator.getRole()) {
            throw new RuntimeException("不能移除同级或更高级别的成员");
        }
        
        memberMapper.deleteById(member.getId());
        
        SysUser user = userMapper.selectById(userId);
        sendSystemMessage(groupId, user.getNickname() + " 被移出了群聊");
    }
    
    @Override
    public List<ChatGroupMember> getGroupMembers(Long groupId) {
        return memberMapper.selectGroupMembers(groupId);
    }
    
    @Override
    public void setAdmin(Long groupId, Long userId, boolean isAdmin, Long operatorId) {
        ChatGroup group = groupMapper.selectById(groupId);
        if (!group.getOwnerId().equals(operatorId)) {
            throw new RuntimeException("只有群主可以设置管理员");
        }
        
        ChatGroupMember member = memberMapper.selectMemberInfo(groupId, userId);
        if (member == null) {
            throw new RuntimeException("该用户不是群成员");
        }
        if (member.getRole() == 2) {
            throw new RuntimeException("不能修改群主角色");
        }
        
        member.setRole(isAdmin ? 1 : 0);
        memberMapper.updateById(member);
        
        SysUser user = userMapper.selectById(userId);
        sendSystemMessage(groupId, user.getNickname() + (isAdmin ? " 被设为管理员" : " 被取消管理员"));
    }
    
    @Override
    public void setMuted(Long groupId, Long userId, boolean muted, Long operatorId) {
        ChatGroupMember operator = memberMapper.selectMemberInfo(groupId, operatorId);
        if (operator == null || operator.getRole() < 1) {
            throw new RuntimeException("没有权限操作");
        }
        
        ChatGroupMember member = memberMapper.selectMemberInfo(groupId, userId);
        if (member == null) {
            throw new RuntimeException("该用户不是群成员");
        }
        if (member.getRole() >= operator.getRole()) {
            throw new RuntimeException("不能禁言同级或更高级别的成员");
        }
        
        member.setMuted(muted ? 1 : 0);
        memberMapper.updateById(member);
    }
    
    @Override
    @Transactional
    public void transferOwner(Long groupId, Long newOwnerId, Long operatorId) {
        ChatGroup group = groupMapper.selectById(groupId);
        if (!group.getOwnerId().equals(operatorId)) {
            throw new RuntimeException("只有群主可以转让群");
        }
        
        ChatGroupMember newOwner = memberMapper.selectMemberInfo(groupId, newOwnerId);
        if (newOwner == null) {
            throw new RuntimeException("该用户不是群成员");
        }
        
        // 更新群主
        group.setOwnerId(newOwnerId);
        groupMapper.updateById(group);
        
        // 更新原群主为普通成员
        ChatGroupMember oldOwner = memberMapper.selectMemberInfo(groupId, operatorId);
        oldOwner.setRole(0);
        memberMapper.updateById(oldOwner);
        
        // 更新新群主
        newOwner.setRole(2);
        memberMapper.updateById(newOwner);
        
        SysUser oldUser = userMapper.selectById(operatorId);
        SysUser newUser = userMapper.selectById(newOwnerId);
        sendSystemMessage(groupId, oldUser.getNickname() + " 将群主转让给了 " + newUser.getNickname());
    }
    
    @Override
    public ChatGroupMessage sendMessage(Long groupId, Long senderId, String content, Integer msgType) {
        return sendMessage(groupId, senderId, content, msgType, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ChatGroupMessage sendMessage(Long groupId, Long senderId, String content, Integer msgType, Long replyToId) {
        // 检查是否是群成员
        ChatGroupMember member = memberMapper.selectMemberInfo(groupId, senderId);
        if (member == null) {
            throw new RuntimeException("你不是该群成员");
        }
        if (member.getMuted() != null && member.getMuted() == 1) {
            throw new RuntimeException("你已被禁言");
        }

        SysUser sender = userMapper.selectById(senderId);

        // ① 解析 @ 提及（@昵称 → user_id 列表，仅限群内成员）
        List<Long> atUserIds = resolveAtUserIds(groupId, content);

        // ② 引用消息存在性校验（必须是同一群的非撤回消息）
        if (replyToId != null) {
            ChatGroupMessage reply = messageMapper.selectById(replyToId);
            if (reply == null || !groupId.equals(reply.getGroupId())
                    || (reply.getRecalled() != null && reply.getRecalled() == 1)) {
                throw new RuntimeException("引用的消息不存在或已被撤回");
            }
        }

        ChatGroupMessage message = new ChatGroupMessage();
        message.setGroupId(groupId);
        message.setSenderId(senderId);
        message.setSenderName(member.getNickname() != null ? member.getNickname()
                : (sender != null ? sender.getNickname() : "未知用户"));
        message.setSenderAvatar(sender != null ? sender.getAvatar() : null);
        message.setContent(content);
        message.setMsgType(msgType != null ? msgType : 1);
        message.setRecalled(0);
        message.setReplyToId(replyToId);
        message.setSeq(nextGroupSeq(groupId));
        if (!atUserIds.isEmpty()) {
            message.setAtUserIds(atUserIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
        }
        message.setSendTime(LocalDateTime.now());
        messageMapper.insert(message);

        // 更新群的更新时间
        ChatGroup group = new ChatGroup();
        group.setId(groupId);
        group.setUpdateTime(LocalDateTime.now());
        groupMapper.updateById(group);

        // ③ 给群成员（除发送者外）入队离线补偿
        if (offlineMessageService != null) {
            List<Long> recipients = memberMapper.selectMemberIds(groupId);
            if (recipients != null) {
                List<Long> targets = recipients.stream()
                        .filter(uid -> uid != null && !uid.equals(senderId))
                        .collect(Collectors.toList());
                if (!targets.isEmpty()) {
                    offlineMessageService.enqueueBatch(targets, message.getId(),
                            OfflineMessageService.TYPE_GROUP_CHAT, message.getSeq());
                }
            }
        }

        return message;
    }

    /**
     * 群消息序列号生成。
     * <p>
     * 利用 sys_chat_sequence 行级 UPDATE 在事务内自增，scope = "group_{groupId}"。
     * 单群内严格递增；不同群独立。INSERT IGNORE + SELECT 保证首次访问也能正确生成。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public long nextGroupSeq(Long groupId) {
        if (groupId == null) {
            return 0L;
        }
        String scope = "group_" + groupId;
        // 1. 确保行存在（V50 已为现有群预置；新群首次发消息时兜底）
        jdbcTemplate.update("INSERT IGNORE INTO sys_chat_sequence(scope, current_seq) VALUES(?, 0)", scope);
        // 2. 行级递增
        jdbcTemplate.update("UPDATE sys_chat_sequence SET current_seq = current_seq + 1 WHERE scope = ?", scope);
        // 3. 读取
        Long seq = jdbcTemplate.queryForObject(
                "SELECT current_seq FROM sys_chat_sequence WHERE scope = ?", Long.class, scope);
        return seq != null ? seq : 0L;
    }

    /**
     * 解析消息正文中的 @nickname，映射成群内成员的 user_id。
     * <p>
     * 不存在的昵称会被忽略，避免向非群成员推送 mention。
     */
    List<Long> resolveAtUserIds(Long groupId, String content) {
        if (content == null || content.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> nicknames = new LinkedHashSet<>();
        Matcher matcher = AT_PATTERN.matcher(content);
        while (matcher.find()) {
            nicknames.add(matcher.group(1));
        }
        if (nicknames.isEmpty()) {
            return Collections.emptyList();
        }
        // 限制 @ 数量，避免恶意爆炸
        if (nicknames.size() > 50) {
            nicknames = nicknames.stream().limit(50).collect(Collectors.toCollection(LinkedHashSet::new));
        }
        List<ChatGroupMember> members = memberMapper.selectGroupMembers(groupId);
        if (members == null || members.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> result = new ArrayList<>();
        for (ChatGroupMember m : members) {
            if (m.getUserId() == null) continue;
            String mNick = m.getNickname() != null ? m.getNickname() : m.getUserNickname();
            if (mNick != null && nicknames.contains(mNick)) {
                result.add(m.getUserId());
            }
        }
        return result;
    }
    
    @Override
    public IPage<ChatGroupMessage> getMessageHistory(Long groupId, int page, int pageSize) {
        return messageMapper.selectPage(
                new Page<>(page, pageSize),
                new LambdaQueryWrapper<ChatGroupMessage>()
                        .eq(ChatGroupMessage::getGroupId, groupId)
                        .orderByDesc(ChatGroupMessage::getSendTime)
        );
    }
    
    @Override
    public boolean isMember(Long groupId, Long userId) {
        return memberMapper.selectMemberInfo(groupId, userId) != null;
    }
    
    @Override
    public List<Long> getMemberIds(Long groupId) {
        return memberMapper.selectMemberIds(groupId);
    }
    
    /**
     * 发送系统消息
     */
    private void sendSystemMessage(Long groupId, String content) {
        ChatGroupMessage message = new ChatGroupMessage();
        message.setGroupId(groupId);
        message.setSenderId(0L);
        message.setSenderName("系统消息");
        message.setContent(content);
        message.setMsgType(4); // 系统消息
        message.setSendTime(LocalDateTime.now());
        messageMapper.insert(message);
    }
}
