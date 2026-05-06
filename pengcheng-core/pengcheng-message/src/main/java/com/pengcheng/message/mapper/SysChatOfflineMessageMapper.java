package com.pengcheng.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.message.entity.SysChatOfflineMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 离线消息 Mapper
 *
 * <p>数据权限：默认按 user_id 字段精确匹配登录用户（{@link DataScope#userAlias()} = "user_id"）。
 * 任何调用都会被 {@code DataPermissionInterceptor} 自动加上 user_id = ${currentUserId} 限制，避免越权读取他人的离线队列。
 */
@Mapper
public interface SysChatOfflineMessageMapper extends BaseMapper<SysChatOfflineMessage> {

    /**
     * 拉取用户的未投递离线消息（按 seq 升序，便于增量补齐）。
     */
    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_chat_offline_message " +
            "WHERE user_id = #{userId} AND delivered = 0 AND seq > #{lastSeq} " +
            "ORDER BY seq ASC LIMIT #{limit}")
    List<SysChatOfflineMessage> selectPendingForUser(@Param("userId") Long userId,
                                                    @Param("lastSeq") Long lastSeq,
                                                    @Param("limit") int limit);

    /**
     * 删除指定时间之前的已投递记录（清理用）。
     */
    @Update("DELETE FROM sys_chat_offline_message WHERE delivered = 1 AND delivered_at < #{before}")
    int purgeDeliveredBefore(@Param("before") java.time.LocalDateTime before);
}
