package com.pengcheng.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.message.entity.SysChatMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 聊天消息 Mapper
 *
 * <p>数据权限：私聊消息天然由 sender_id / receiver_id 双向归属，原有的 selectUnreadCount /
 * selectLatestMessage 已显式按 userId 限定，无需再挂 @DataScope。
 * 新增 {@link #listMyHistory} 用于"管理员审计 + 我的历史"两路场景：
 * 调用方为非 admin 用户时，由 DataPermissionInterceptor 按 sender_id 自动过滤；
 * admin 用户跳过过滤，可读所有消息。
 */
@Mapper
public interface SysChatMessageMapper extends BaseMapper<SysChatMessage> {

    /**
     * 获取用户未读消息数量
     */
    @Select("SELECT COUNT(*) FROM sys_chat_message WHERE receiver_id = #{userId} AND is_read = 0")
    int selectUnreadCount(@Param("userId") Long userId);

    /**
     * 获取两个用户之间的最新一条消息
     */
    @Select("SELECT * FROM sys_chat_message " +
            "WHERE (sender_id = #{userId} AND receiver_id = #{targetId}) " +
            "   OR (sender_id = #{targetId} AND receiver_id = #{userId}) " +
            "ORDER BY send_time DESC LIMIT 1")
    SysChatMessage selectLatestMessage(@Param("userId") Long userId, @Param("targetId") Long targetId);

    /**
     * 我发出的消息历史（受数据权限自动注入约束，admin 看全部）。
     */
    @DataScope(userAlias = "sender_id")
    @Select("SELECT * FROM sys_chat_message ORDER BY send_time DESC LIMIT 500")
    List<SysChatMessage> listMyHistory();
}
