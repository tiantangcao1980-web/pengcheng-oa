package com.pengcheng.hr.shift.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pengcheng.hr.shift.entity.HrSchedule;
import com.pengcheng.hr.shift.entity.HrShift;
import com.pengcheng.hr.shift.entity.HrUserShift;
import com.pengcheng.hr.shift.mapper.HrScheduleMapper;
import com.pengcheng.hr.shift.mapper.HrShiftMapper;
import com.pengcheng.hr.shift.mapper.HrUserShiftMapper;
import com.pengcheng.hr.shift.service.HrShiftService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class HrShiftServiceImpl implements HrShiftService {

    /** 兜底班次（DB 不可达时使用，9-18 标准班，0 容忍） */
    private static final HrShift FALLBACK_SHIFT = HrShift.builder()
            .name("Fallback 9-18")
            .code(HrShift.CODE_STANDARD)
            .shiftType(HrShift.TYPE_FIXED)
            .workStart(LocalTime.of(9, 0))
            .workEnd(LocalTime.of(18, 0))
            .crossDay(0)
            .lateToleranceMin(0)
            .earlyToleranceMin(0)
            .breakMinutes(60)
            .status(1)
            .build();

    private final HrShiftMapper shiftMapper;
    private final HrUserShiftMapper userShiftMapper;
    private final HrScheduleMapper scheduleMapper;

    @Override
    public HrShift getDefaultShift() {
        try {
            HrShift shift = shiftMapper.selectOne(new LambdaQueryWrapper<HrShift>()
                    .eq(HrShift::getCode, HrShift.CODE_STANDARD)
                    .eq(HrShift::getStatus, 1)
                    .last("LIMIT 1"));
            return shift != null ? shift : FALLBACK_SHIFT;
        } catch (Exception e) {
            log.warn("查询默认班次失败，使用 fallback 9-18 班次", e);
            return FALLBACK_SHIFT;
        }
    }

    @Override
    public HrShift resolveShift(Long userId, LocalDate date) {
        if (userId == null || date == null) return getDefaultShift();
        try {
            // 1. hr_schedule 优先
            HrSchedule schedule = scheduleMapper.selectOne(new LambdaQueryWrapper<HrSchedule>()
                    .eq(HrSchedule::getUserId, userId)
                    .eq(HrSchedule::getScheduleDate, date)
                    .eq(HrSchedule::getStatus, 1)
                    .last("LIMIT 1"));
            if (schedule != null && schedule.getShiftId() != null) {
                HrShift s = shiftMapper.selectById(schedule.getShiftId());
                if (s != null) return s;
            }

            // 2. hr_user_shift 默认绑定
            HrUserShift binding = userShiftMapper.selectOne(new LambdaQueryWrapper<HrUserShift>()
                    .eq(HrUserShift::getUserId, userId)
                    .le(HrUserShift::getEffectiveStart, date)
                    .and(w -> w.isNull(HrUserShift::getEffectiveEnd)
                            .or().ge(HrUserShift::getEffectiveEnd, date))
                    .orderByDesc(HrUserShift::getEffectiveStart)
                    .last("LIMIT 1"));
            if (binding != null && binding.getShiftId() != null) {
                HrShift s = shiftMapper.selectById(binding.getShiftId());
                if (s != null) return s;
            }
        } catch (Exception e) {
            log.warn("解析班次失败 userId={} date={}, 使用默认班次", userId, date, e);
        }
        return getDefaultShift();
    }

    @Override
    public boolean isLate(HrShift shift, LocalTime clockInTime) {
        if (shift == null || clockInTime == null || shift.getWorkStart() == null) return false;
        if (shift.getShiftType() != null && shift.getShiftType() == HrShift.TYPE_NO_CLOCK) return false;
        int tolerance = shift.getLateToleranceMin() == null ? 0 : shift.getLateToleranceMin();
        LocalTime threshold = shift.getWorkStart().plusMinutes(tolerance);
        return clockInTime.isAfter(threshold);
    }

    @Override
    public boolean isEarlyLeave(HrShift shift, LocalTime clockOutTime) {
        if (shift == null || clockOutTime == null || shift.getWorkEnd() == null) return false;
        if (shift.getShiftType() != null && shift.getShiftType() == HrShift.TYPE_NO_CLOCK) return false;
        int tolerance = shift.getEarlyToleranceMin() == null ? 0 : shift.getEarlyToleranceMin();
        LocalTime threshold = shift.getWorkEnd().minusMinutes(tolerance);
        return clockOutTime.isBefore(threshold);
    }
}
