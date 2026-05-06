package com.pengcheng.hr.shift.service;

import com.pengcheng.hr.shift.entity.HrShift;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 班次服务（V49 引入）— 解决 AttendanceServiceImpl 中
 * WORK_START_TIME / WORK_END_TIME 9:00/18:00 硬编码问题。
 */
public interface HrShiftService {

    /** 兜底默认班次（编码 STANDARD） */
    HrShift getDefaultShift();

    /**
     * 解析某员工某天有效的班次：
     * <ol>
     *   <li>先查 hr_schedule（具体日期排班，最高优先级）</li>
     *   <li>再查 hr_user_shift（生效区间内的默认班次）</li>
     *   <li>都没命中则返回 {@link #getDefaultShift()}</li>
     * </ol>
     */
    HrShift resolveShift(Long userId, LocalDate date);

    /** 给定班次和打卡时间，判断是否迟到（含容忍分钟） */
    boolean isLate(HrShift shift, LocalTime clockInTime);

    /** 给定班次和打卡时间，判断是否早退（含容忍分钟） */
    boolean isEarlyLeave(HrShift shift, LocalTime clockOutTime);
}
