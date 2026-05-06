package com.pengcheng.hr.shift.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pengcheng.hr.shift.entity.HrSchedule;
import com.pengcheng.hr.shift.entity.HrShift;
import com.pengcheng.hr.shift.entity.HrUserShift;
import com.pengcheng.hr.shift.mapper.HrScheduleMapper;
import com.pengcheng.hr.shift.mapper.HrShiftMapper;
import com.pengcheng.hr.shift.mapper.HrUserShiftMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("HrShiftService")
class HrShiftServiceTest {

    private HrShiftMapper shiftMapper;
    private HrUserShiftMapper userShiftMapper;
    private HrScheduleMapper scheduleMapper;
    private HrShiftServiceImpl service;

    @BeforeEach
    void setUp() {
        shiftMapper = mock(HrShiftMapper.class);
        userShiftMapper = mock(HrUserShiftMapper.class);
        scheduleMapper = mock(HrScheduleMapper.class);
        service = new HrShiftServiceImpl(shiftMapper, userShiftMapper, scheduleMapper);
    }

    @Test
    @DisplayName("getDefaultShift: 查不到则回退 fallback 9-18 班次")
    void default_shift_fallback() {
        when(shiftMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        HrShift s = service.getDefaultShift();
        assertThat(s.getWorkStart()).isEqualTo(LocalTime.of(9, 0));
        assertThat(s.getWorkEnd()).isEqualTo(LocalTime.of(18, 0));
    }

    @Test
    @DisplayName("resolveShift: hr_schedule 命中优先")
    void schedule_takes_priority() {
        HrSchedule sched = HrSchedule.builder().userId(1L).shiftId(2L).status(1).build();
        when(scheduleMapper.selectOne(any())).thenReturn(sched);
        HrShift custom = HrShift.builder().workStart(LocalTime.of(10, 0)).workEnd(LocalTime.of(19, 0)).build();
        when(shiftMapper.selectById(2L)).thenReturn(custom);

        HrShift s = service.resolveShift(1L, LocalDate.now());
        assertThat(s.getWorkStart()).isEqualTo(LocalTime.of(10, 0));
    }

    @Test
    @DisplayName("resolveShift: schedule 未命中走 user_shift 默认绑定")
    void user_shift_used_when_schedule_missing() {
        when(scheduleMapper.selectOne(any())).thenReturn(null);
        HrUserShift binding = HrUserShift.builder().userId(1L).shiftId(3L).effectiveStart(LocalDate.now()).build();
        when(userShiftMapper.selectOne(any())).thenReturn(binding);
        HrShift custom = HrShift.builder().workStart(LocalTime.of(8, 30)).workEnd(LocalTime.of(17, 30)).build();
        when(shiftMapper.selectById(3L)).thenReturn(custom);

        HrShift s = service.resolveShift(1L, LocalDate.now());
        assertThat(s.getWorkStart()).isEqualTo(LocalTime.of(8, 30));
    }

    @Test
    @DisplayName("resolveShift: 全部未命中 → default")
    void fallback_when_nothing_matches() {
        when(scheduleMapper.selectOne(any())).thenReturn(null);
        when(userShiftMapper.selectOne(any())).thenReturn(null);
        when(shiftMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        HrShift s = service.resolveShift(1L, LocalDate.now());
        assertThat(s.getWorkStart()).isEqualTo(LocalTime.of(9, 0));
    }

    @Test
    @DisplayName("isLate / isEarlyLeave 考虑容忍分钟")
    void late_and_early_with_tolerance() {
        HrShift shift = HrShift.builder()
                .workStart(LocalTime.of(9, 0)).workEnd(LocalTime.of(18, 0))
                .lateToleranceMin(15).earlyToleranceMin(10)
                .shiftType(HrShift.TYPE_FIXED)
                .build();
        // 9:14 not late (within 15 min tolerance)
        assertThat(service.isLate(shift, LocalTime.of(9, 14))).isFalse();
        // 9:16 late
        assertThat(service.isLate(shift, LocalTime.of(9, 16))).isTrue();
        // 17:51 not early (within 10 min tolerance)
        assertThat(service.isEarlyLeave(shift, LocalTime.of(17, 51))).isFalse();
        // 17:49 early
        assertThat(service.isEarlyLeave(shift, LocalTime.of(17, 49))).isTrue();
    }

    @Test
    @DisplayName("免打卡班次永远不算迟到 / 早退")
    void no_clock_shift_never_late() {
        HrShift shift = HrShift.builder()
                .workStart(LocalTime.of(9, 0)).workEnd(LocalTime.of(18, 0))
                .shiftType(HrShift.TYPE_NO_CLOCK)
                .build();
        assertThat(service.isLate(shift, LocalTime.of(11, 0))).isFalse();
        assertThat(service.isEarlyLeave(shift, LocalTime.of(15, 0))).isFalse();
    }
}
