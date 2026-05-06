package com.pengcheng.system.meeting.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.meeting.entity.MeetingNotification;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 会议通知 Mapper
 *
 * <p>挂 @DataScope userAlias=user_id：通知按接收用户隔离。</p>
 */
@Mapper
public interface MeetingNotificationMapper extends BaseMapper<MeetingNotification> {

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM meeting_notification ${ew.customSqlSegment}")
    IPage<MeetingNotification> selectScopedPage(IPage<MeetingNotification> page,
                                                @Param(Constants.WRAPPER) Wrapper<MeetingNotification> queryWrapper);

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM meeting_notification ${ew.customSqlSegment}")
    List<MeetingNotification> selectScopedList(@Param(Constants.WRAPPER) Wrapper<MeetingNotification> queryWrapper);
}
