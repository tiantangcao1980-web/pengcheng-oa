package com.pengcheng.hr.attendance.service.impl;

import com.alibaba.excel.EasyExcel;
import com.pengcheng.hr.attendance.dto.AttendanceImportResultVO;
import com.pengcheng.hr.attendance.dto.AttendanceImportRow;
import com.pengcheng.hr.attendance.entity.AttendanceRecord;
import com.pengcheng.hr.attendance.mapper.AttendanceRecordMapper;
import com.pengcheng.hr.attendance.mapper.LeaveRequestMapper;
import com.pengcheng.hr.employee.entity.EmployeeProfile;
import com.pengcheng.hr.employee.mapper.EmployeeProfileMapper;
import com.pengcheng.hr.shift.entity.HrShift;
import com.pengcheng.hr.shift.service.HrShiftService;
import com.pengcheng.system.service.SysUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AttendanceImportServiceImpl 单测：
 *  成功 / 部分失败 / 全失败 / 字段越界 / 重复
 */
@DisplayName("AttendanceImportService")
class AttendanceImportServiceTest {

    private AttendanceRecordMapper attendanceRecordMapper;
    private LeaveRequestMapper leaveRequestMapper;
    private EmployeeProfileMapper employeeProfileMapper;
    private SysUserService sysUserService;
    private HrShiftService shiftService;
    private ApplicationEventPublisher eventPublisher;
    private AttendanceImportServiceImpl service;

    @BeforeEach
    void setUp() {
        attendanceRecordMapper = mock(AttendanceRecordMapper.class);
        leaveRequestMapper = mock(LeaveRequestMapper.class);
        employeeProfileMapper = mock(EmployeeProfileMapper.class);
        sysUserService = mock(SysUserService.class);
        shiftService = mock(HrShiftService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        when(shiftService.resolveShift(any(), any())).thenReturn(HrShift.builder()
                .workStart(LocalTime.of(9, 0)).workEnd(LocalTime.of(18, 0)).shiftType(HrShift.TYPE_FIXED).build());
        when(shiftService.isLate(any(), any())).thenAnswer(inv -> {
            LocalTime t = inv.getArgument(1);
            return t != null && t.isAfter(LocalTime.of(9, 0));
        });
        when(shiftService.isEarlyLeave(any(), any())).thenAnswer(inv -> {
            LocalTime t = inv.getArgument(1);
            return t != null && t.isBefore(LocalTime.of(18, 0));
        });
        service = new AttendanceImportServiceImpl(
                attendanceRecordMapper, leaveRequestMapper,
                employeeProfileMapper, sysUserService, shiftService, eventPublisher);
    }

    /** 用 EasyExcel 在内存生成 xlsx 字节数组（避开外部 fixture 文件依赖） */
    private InputStream excelOf(List<AttendanceImportRow> rows) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        EasyExcel.write(bos, AttendanceImportRow.class).sheet("attendance").doWrite(rows);
        return new ByteArrayInputStream(bos.toByteArray());
    }

    private AttendanceImportRow row(String empNo, String name, String date, String in, String out) {
        AttendanceImportRow r = new AttendanceImportRow();
        r.setEmployeeNo(empNo); r.setUserName(name);
        r.setAttendanceDate(date); r.setClockInTime(in); r.setClockOutTime(out);
        return r;
    }

    @Test
    @DisplayName("成功路径: 工号查得到 + 字段合法 → success+1")
    void success_path() {
        EmployeeProfile p = EmployeeProfile.builder().userId(1L).employeeNo("E001").build();
        when(employeeProfileMapper.selectOne(any())).thenReturn(p);
        when(attendanceRecordMapper.selectOne(any())).thenReturn(null);

        AttendanceImportResultVO r = service.importAttendance(excelOf(List.of(
                row("E001", "张三", "2026-05-04", "09:00", "18:00")
        )));

        assertThat(r.getTotalRows()).isEqualTo(1);
        assertThat(r.getSuccessRows()).isEqualTo(1);
        assertThat(r.getFailedRows()).isZero();
    }

    @Test
    @DisplayName("部分失败: 第二行工号查无")
    void partial_failure() {
        EmployeeProfile p = EmployeeProfile.builder().userId(1L).employeeNo("E001").build();
        when(employeeProfileMapper.selectOne(any()))
                .thenReturn(p)   // 行 1
                .thenReturn(null); // 行 2 → 工号不存在
        when(attendanceRecordMapper.selectOne(any())).thenReturn(null);

        AttendanceImportResultVO r = service.importAttendance(excelOf(List.of(
                row("E001", "张三", "2026-05-04", "09:00", "18:00"),
                row("UNKNOWN", "李四", "2026-05-04", "09:00", "18:00")
        )));

        assertThat(r.getSuccessRows()).isEqualTo(1);
        assertThat(r.getFailedRows()).isEqualTo(1);
        assertThat(r.getErrors()).hasSize(1);
        assertThat(r.getErrors().get(0).getErrorMessage()).contains("工号查无员工");
    }

    @Test
    @DisplayName("全失败: 工号都查不到")
    void all_failure() {
        when(employeeProfileMapper.selectOne(any())).thenReturn(null);
        AttendanceImportResultVO r = service.importAttendance(excelOf(List.of(
                row("X", null, "2026-05-04", "09:00", "18:00"),
                row("Y", null, "2026-05-04", "09:00", "18:00")
        )));
        assertThat(r.getSuccessRows()).isZero();
        assertThat(r.getFailedRows()).isEqualTo(2);
    }

    @Test
    @DisplayName("字段越界: 时间格式错误 → 失败行错误信息含 HH:mm")
    void invalid_time_format() {
        EmployeeProfile p = EmployeeProfile.builder().userId(1L).employeeNo("E001").build();
        when(employeeProfileMapper.selectOne(any())).thenReturn(p);
        AttendanceImportResultVO r = service.importAttendance(excelOf(List.of(
                row("E001", "张三", "2026-05-04", "9点", "18:00")
        )));
        assertThat(r.getFailedRows()).isEqualTo(1);
        assertThat(r.getErrors().get(0).getErrorMessage()).contains("HH:mm");
    }

    @Test
    @DisplayName("重复行: 同 user+date 走 update 分支也算成功")
    void duplicate_row_updates_existing() {
        EmployeeProfile p = EmployeeProfile.builder().userId(1L).employeeNo("E001").build();
        when(employeeProfileMapper.selectOne(any())).thenReturn(p);

        AttendanceRecord existing = AttendanceRecord.builder().userId(1L).build();
        existing.setId(900L);
        when(attendanceRecordMapper.selectOne(any())).thenReturn(existing);

        AttendanceImportResultVO r = service.importAttendance(excelOf(List.of(
                row("E001", "张三", "2026-05-04", "09:00", "18:00"),
                row("E001", "张三", "2026-05-04", "09:30", "18:30")
        )));
        assertThat(r.getTotalRows()).isEqualTo(2);
        assertThat(r.getSuccessRows()).isEqualTo(2);
        assertThat(r.getFailedRows()).isZero();
    }

    @Test
    @DisplayName("缺日期: 失败行错误信息含 '日期不能为空'")
    void missing_date() {
        AttendanceImportResultVO r = service.importAttendance(excelOf(List.of(
                row("E001", "张三", "", "09:00", "18:00")
        )));
        assertThat(r.getFailedRows()).isEqualTo(1);
        assertThat(r.getErrors().get(0).getErrorMessage()).contains("日期");
    }
}
