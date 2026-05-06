package com.pengcheng.system.calendar.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.calendar.entity.CalendarEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 日历事件 Mapper
 *
 * <p>挂 @DataScope userAlias=user_id：日历事件按用户隔离（私人日历）。
 * findByUserAndRange 已 hardcode user_id = #{userId}（业务侧主动收口），但仍补 @DataScope
 * 防止 SQL 注入或 service 误传他人 userId。</p>
 */
@Mapper
public interface CalendarEventMapper extends BaseMapper<CalendarEvent> {

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_calendar_event WHERE user_id = #{userId} AND status = 1 " +
            "AND start_time >= #{rangeStart} AND start_time < #{rangeEnd} ORDER BY start_time")
    List<CalendarEvent> findByUserAndRange(Long userId, LocalDateTime rangeStart, LocalDateTime rangeEnd);

    /**
     * 提醒查询：保留无 @DataScope（系统调度，需所有 user 的待提醒事件）。
     */
    @Select("SELECT * FROM sys_calendar_event WHERE reminder_sent = 0 AND status = 1 " +
            "AND start_time <= DATE_ADD(NOW(), INTERVAL reminder_minutes MINUTE) AND start_time > NOW()")
    List<CalendarEvent> findPendingReminders();

    /**
     * 数据权限受限的分页查询（团队/部门视图用）。
     */
    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_calendar_event ${ew.customSqlSegment}")
    IPage<CalendarEvent> selectScopedPage(IPage<CalendarEvent> page,
                                          @Param(Constants.WRAPPER) Wrapper<CalendarEvent> queryWrapper);

    /**
     * 数据权限受限的列表查询。
     */
    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_calendar_event ${ew.customSqlSegment}")
    List<CalendarEvent> selectScopedList(@Param(Constants.WRAPPER) Wrapper<CalendarEvent> queryWrapper);
}
