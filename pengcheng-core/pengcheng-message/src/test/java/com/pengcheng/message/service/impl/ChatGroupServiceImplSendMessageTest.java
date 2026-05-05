package com.pengcheng.message.service.impl;

import com.pengcheng.message.entity.ChatGroupMember;
import com.pengcheng.message.entity.ChatGroupMessage;
import com.pengcheng.message.mapper.ChatGroupMapper;
import com.pengcheng.message.mapper.ChatGroupMemberMapper;
import com.pengcheng.message.mapper.ChatGroupMessageMapper;
import com.pengcheng.system.entity.SysUser;
import com.pengcheng.system.mapper.SysUserMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V1.1 改造单元测试 · ChatGroupServiceImpl.sendMessage 新 5 参重载
 *
 * <p>覆盖 V1.1 关键改造点：
 * <ul>
 *   <li>旧 4 参 sendMessage 应委托到新 5 参，duration 传 null</li>
 *   <li>新 5 参语音 (msgType=5) 应将 duration 写入实体</li>
 *   <li>新 5 参文本 (msgType=1, duration=null) 不应写入 duration</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ChatGroupServiceImpl.sendMessage — V1.1 5 参重载（duration 透传）")
class ChatGroupServiceImplSendMessageTest {

    @Mock
    private ChatGroupMapper groupMapper;
    @Mock
    private ChatGroupMemberMapper memberMapper;
    @Mock
    private ChatGroupMessageMapper messageMapper;
    @Mock
    private SysUserMapper userMapper;

    @InjectMocks
    private ChatGroupServiceImpl service;

    private static final Long GROUP_ID = 100L;
    private static final Long SENDER_ID = 200L;

    private void mockMemberAndUser() {
        ChatGroupMember member = new ChatGroupMember();
        member.setId(1L);
        member.setGroupId(GROUP_ID);
        member.setUserId(SENDER_ID);
        member.setRole(0);
        member.setMuted(0);
        member.setNickname("群昵称");
        when(memberMapper.selectMemberInfo(GROUP_ID, SENDER_ID)).thenReturn(member);

        SysUser user = new SysUser();
        user.setId(SENDER_ID);
        user.setNickname("用户昵称");
        user.setAvatar("avatar.png");
        when(userMapper.selectById(SENDER_ID)).thenReturn(user);
    }

    @Test
    @DisplayName("sendMessage_4 参旧签名_应委托新签名_duration 传 null")
    void sendMessage_4参旧签名_应委托新签名_duration传null() {
        mockMemberAndUser();

        ChatGroupMessage result = service.sendMessage(GROUP_ID, SENDER_ID, "你好世界", 1);

        ArgumentCaptor<ChatGroupMessage> captor = ArgumentCaptor.forClass(ChatGroupMessage.class);
        verify(messageMapper, times(1)).insert(captor.capture());
        ChatGroupMessage saved = captor.getValue();

        assertThat(saved.getGroupId()).isEqualTo(GROUP_ID);
        assertThat(saved.getSenderId()).isEqualTo(SENDER_ID);
        assertThat(saved.getContent()).isEqualTo("你好世界");
        assertThat(saved.getMsgType()).isEqualTo(1);
        // 关键断言：旧签名委托到新签名时，duration 必须传 null
        assertThat(saved.getDuration()).isNull();
        assertThat(saved.getSendTime()).isNotNull();

        // 同时校验返回值与捕获到的实体一致
        assertThat(result).isSameAs(saved);

        // 校验群更新时间也被刷新（updateById 被调用一次）
        verify(groupMapper, times(1)).updateById(any());
    }

    @Test
    @DisplayName("sendMessage_5 参语音_duration 应正确写入实体")
    void sendMessage_5参语音_duration应正确写入实体() {
        mockMemberAndUser();

        ChatGroupMessage result = service.sendMessage(GROUP_ID, SENDER_ID, "voice-url", 5, 30);

        ArgumentCaptor<ChatGroupMessage> captor = ArgumentCaptor.forClass(ChatGroupMessage.class);
        verify(messageMapper, times(1)).insert(captor.capture());
        ChatGroupMessage saved = captor.getValue();

        assertThat(saved.getMsgType()).isEqualTo(5);
        assertThat(saved.getDuration()).isEqualTo(30);
        assertThat(saved.getContent()).isEqualTo("voice-url");
        assertThat(result.getDuration()).isEqualTo(30);
    }

    @Test
    @DisplayName("sendMessage_5 参文本_duration 为 null_应不写入")
    void sendMessage_5参文本_duration为null_应不写入() {
        mockMemberAndUser();

        ChatGroupMessage result = service.sendMessage(GROUP_ID, SENDER_ID, "你好", 1, null);

        ArgumentCaptor<ChatGroupMessage> captor = ArgumentCaptor.forClass(ChatGroupMessage.class);
        verify(messageMapper, times(1)).insert(captor.capture());
        ChatGroupMessage saved = captor.getValue();

        assertThat(saved.getMsgType()).isEqualTo(1);
        assertThat(saved.getDuration()).isNull();
        assertThat(saved.getContent()).isEqualTo("你好");
        assertThat(result.getDuration()).isNull();
    }

    @Test
    @DisplayName("sendMessage_msgType 为 null_应默认按文本处理")
    void sendMessage_msgType为null_应默认按文本处理() {
        mockMemberAndUser();

        service.sendMessage(GROUP_ID, SENDER_ID, "默认类型", null, null);

        ArgumentCaptor<ChatGroupMessage> captor = ArgumentCaptor.forClass(ChatGroupMessage.class);
        verify(messageMapper, times(1)).insert(captor.capture());
        ChatGroupMessage saved = captor.getValue();

        // msgType 为 null 时应被规范化为 1（文本）
        assertThat(saved.getMsgType()).isEqualTo(1);
        assertThat(saved.getDuration()).isNull();
    }
}
