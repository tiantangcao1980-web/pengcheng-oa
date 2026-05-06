package com.pengcheng.system.meeting.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.meeting.entity.MeetingMinutes;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 会议纪要 Mapper
 *
 * <p>挂 @DataScope userAlias=creator_id：纪要按创建人隔离，
 * 配合 service 层的会议参与者校验形成双重防护。</p>
 */
@Mapper
public interface MeetingMinutesMapper extends BaseMapper<MeetingMinutes> {

    @DataScope(userAlias = "creator_id")
    @Select("SELECT * FROM meeting_minutes ${ew.customSqlSegment}")
    IPage<MeetingMinutes> selectScopedPage(IPage<MeetingMinutes> page,
                                           @Param(Constants.WRAPPER) Wrapper<MeetingMinutes> queryWrapper);

    @DataScope(userAlias = "creator_id")
    @Select("SELECT * FROM meeting_minutes ${ew.customSqlSegment}")
    List<MeetingMinutes> selectScopedList(@Param(Constants.WRAPPER) Wrapper<MeetingMinutes> queryWrapper);
}
