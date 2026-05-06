package com.pengcheng.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.message.entity.ChatGroupMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 群消息Mapper
 *
 * <p>数据权限：群消息可见性的"正确路径"是先校验 sys_chat_group_member 是否包含当前用户，
 * 再 selectList(by group_id)。@DataScope(userAlias=sender_id) 只能服务"我发出的群消息"
 * 列表场景；不能用作群可见性 gate。
 */
@Mapper
public interface ChatGroupMessageMapper extends BaseMapper<ChatGroupMessage> {

    /** "我在群里发的消息"列表（受 @DataScope 自动注入约束）。 */
    @DataScope(userAlias = "sender_id")
    @Select("SELECT * FROM sys_chat_group_message WHERE recalled = 0 ORDER BY send_time DESC LIMIT 500")
    List<ChatGroupMessage> listMyOutgoing();
    
    /**
     * 获取群的最新一条消息
     */
    @Select("SELECT * FROM sys_chat_group_message WHERE group_id = #{groupId} ORDER BY send_time DESC LIMIT 1")
    ChatGroupMessage selectLatestMessage(@Param("groupId") Long groupId);
}
