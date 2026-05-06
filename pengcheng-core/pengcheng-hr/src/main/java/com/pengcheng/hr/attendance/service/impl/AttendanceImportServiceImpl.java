package com.pengcheng.hr.attendance.service.impl;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.read.listener.ReadListener;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pengcheng.common.event.DataChangeEvent;
import com.pengcheng.hr.attendance.dto.AttendanceImportError;
import com.pengcheng.hr.attendance.dto.AttendanceImportResultVO;
import com.pengcheng.hr.attendance.dto.AttendanceImportRow;
import com.pengcheng.hr.attendance.dto.AttendanceMonthlyExportRow;
import com.pengcheng.hr.attendance.entity.AttendanceRecord;
import com.pengcheng.hr.attendance.entity.LeaveRequest;
import com.pengcheng.hr.attendance.mapper.AttendanceRecordMapper;
import com.pengcheng.hr.attendance.mapper.LeaveRequestMapper;
import com.pengcheng.hr.attendance.service.AttendanceImportService;
import com.pengcheng.hr.employee.entity.EmployeeProfile;
import com.pengcheng.hr.employee.mapper.EmployeeProfileMapper;
import com.pengcheng.hr.shift.entity.HrShift;
import com.pengcheng.hr.shift.service.HrShiftService;
import com.pengcheng.system.entity.SysUser;
import com.pengcheng.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.pengcheng.hr.attendance.service.impl.AttendanceServiceImpl.CLOCK_IN_LATE;
import static com.pengcheng.hr.attendance.service.impl.AttendanceServiceImpl.CLOCK_IN_NORMAL;
import static com.pengcheng.hr.attendance.service.impl.AttendanceServiceImpl.CLOCK_OUT_EARLY;
import static com.pengcheng.hr.attendance.service.impl.AttendanceServiceImpl.CLOCK_OUT_NORMAL;

/**
 * 考勤 Excel 导入 / 月度报表导出实现（EasyExcel）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceImportServiceImpl implements AttendanceImportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final AttendanceRecordMapper attendanceRecordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final EmployeeProfileMapper employeeProfileMapper;
    private final SysUserService sysUserService;
    private final HrShiftService shiftService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AttendanceImportResultVO importAttendance(InputStream inputStream) {
        AttendanceImportResultVO result = AttendanceImportResultVO.builder()
                .totalRows(0).successRows(0).failedRows(0)
                .errors(new ArrayList<>())
                .build();

        EasyExcel.read(inputStream, AttendanceImportRow.class, new ReadListener<AttendanceImportRow>() {
            @Override
            public void invoke(AttendanceImportRow row, AnalysisContext ctx) {
                int rowNum = ctx.readRowHolder().getRowIndex() + 1;
                result.setTotalRows(result.getTotalRows() + 1);
                try {
                    processRow(row, rowNum);
                    result.setSuccessRows(result.getSuccessRows() + 1);
                } catch (Exception e) {
                    result.setFailedRows(result.getFailedRows() + 1);
                    result.getErrors().add(AttendanceImportError.builder()
                            .rowNum(rowNum)
                            .employeeNo(row.getEmployeeNo())
                            .userName(row.getUserName())
                            .attendanceDate(row.getAttendanceDate())
                            .clockInTime(row.getClockInTime())
                            .clockOutTime(row.getClockOutTime())
                            .errorMessage(e.getMessage())
                            .build());
                }
            }

            @Override
            public void doAfterAllAnalysed(AnalysisContext ctx) {
                // no-op
            }
        }).sheet().doRead();

        return result;
    }

    private void processRow(AttendanceImportRow row, int rowNum) {
        if (row == null) throw new IllegalArgumentException("空行");
        if (row.getEmployeeNo() == null || row.getEmployeeNo().isBlank()) {
            throw new IllegalArgumentException("工号不能为空");
        }
        if (row.getAttendanceDate() == null || row.getAttendanceDate().isBlank()) {
            throw new IllegalArgumentException("日期不能为空");
        }
        EmployeeProfile profile = employeeProfileMapper.selectOne(
                new LambdaQueryWrapper<EmployeeProfile>().eq(EmployeeProfile::getEmployeeNo, row.getEmployeeNo()));
        if (profile == null || profile.getUserId() == null) {
            throw new IllegalArgumentException("工号查无员工: " + row.getEmployeeNo());
        }
        Long userId = profile.getUserId();
        LocalDate date;
        try {
            date = LocalDate.parse(row.getAttendanceDate(), DATE_FMT);
        } catch (Exception e) {
            throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd: " + row.getAttendanceDate());
        }
        LocalTime clockIn = parseTime(row.getClockInTime(), "上班时间");
        LocalTime clockOut = parseTime(row.getClockOutTime(), "下班时间");
        if (clockIn == null && clockOut == null) {
            throw new IllegalArgumentException("上下班时间至少填一个");
        }

        HrShift shift = shiftService.resolveShift(userId, date);

        AttendanceRecord existing = attendanceRecordMapper.selectOne(
                new LambdaQueryWrapper<AttendanceRecord>()
                        .eq(AttendanceRecord::getUserId, userId)
                        .eq(AttendanceRecord::getAttendanceDate, date));
        AttendanceRecord record = existing != null ? existing
                : AttendanceRecord.builder().userId(userId).attendanceDate(date).build();

        if (clockIn != null) {
            record.setClockInTime(LocalDateTime.of(date, clockIn));
            record.setClockInStatus(shiftService.isLate(shift, clockIn) ? CLOCK_IN_LATE : CLOCK_IN_NORMAL);
        }
        if (clockOut != null) {
            record.setClockOutTime(LocalDateTime.of(date, clockOut));
            record.setClockOutStatus(shiftService.isEarlyLeave(shift, clockOut) ? CLOCK_OUT_EARLY : CLOCK_OUT_NORMAL);
        }

        if (existing == null) {
            attendanceRecordMapper.insert(record);
            eventPublisher.publishEvent(new DataChangeEvent(this, "create", "attendance", record.getId()));
        } else {
            attendanceRecordMapper.updateById(record);
            eventPublisher.publishEvent(new DataChangeEvent(this, "update", "attendance", record.getId()));
        }
    }

    private LocalTime parseTime(String s, String label) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalTime.parse(s.trim(), TIME_FMT);
        } catch (Exception e) {
            throw new IllegalArgumentException(label + "格式应为 HH:mm: " + s);
        }
    }

    // =========================================================================

    @Override
    public void exportMonthlyReport(int year, int month, Long deptId, OutputStream out) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<EmployeeProfile> profiles = employeeProfileMapper.selectList(
                new LambdaQueryWrapper<EmployeeProfile>()
                        .eq(deptId != null, EmployeeProfile::getDeptId, deptId));

        List<AttendanceMonthlyExportRow> rows = new ArrayList<>();
        for (EmployeeProfile p : profiles) {
            if (p.getUserId() == null) continue;
            List<AttendanceRecord> records = attendanceRecordMapper.selectList(
                    new LambdaQueryWrapper<AttendanceRecord>()
                            .eq(AttendanceRecord::getUserId, p.getUserId())
                            .ge(AttendanceRecord::getAttendanceDate, start)
                            .le(AttendanceRecord::getAttendanceDate, end));
            int normal = 0, late = 0, early = 0;
            for (AttendanceRecord r : records) {
                if (r.getClockInTime() != null || r.getClockOutTime() != null) normal++;
                if (Objects.equals(r.getClockInStatus(), CLOCK_IN_LATE)) late++;
                if (Objects.equals(r.getClockOutStatus(), CLOCK_OUT_EARLY)) early++;
            }
            int totalWorkdays = ym.lengthOfMonth();
            int absent = Math.max(0, totalWorkdays - normal);

            List<LeaveRequest> leaves = leaveRequestMapper.selectList(
                    new LambdaQueryWrapper<LeaveRequest>()
                            .eq(LeaveRequest::getUserId, p.getUserId())
                            .eq(LeaveRequest::getStatus, 2)
                            .le(LeaveRequest::getStartTime, end.atTime(LocalTime.MAX))
                            .ge(LeaveRequest::getEndTime, start.atStartOfDay()));

            String name = "";
            String dept = "";
            try {
                SysUser u = sysUserService.getById(p.getUserId());
                if (u != null) {
                    name = u.getNickname() != null ? u.getNickname() : u.getUsername();
                    dept = u.getDeptName() != null ? u.getDeptName() : "";
                }
            } catch (Exception ignore) { /* keep empty */ }

            rows.add(AttendanceMonthlyExportRow.builder()
                    .employeeNo(p.getEmployeeNo())
                    .userName(name)
                    .deptName(dept)
                    .normalDays(normal)
                    .lateTimes(late)
                    .earlyLeaveTimes(early)
                    .absentDays(absent)
                    .leaveDays(leaves.size())
                    .compensateDays(0)
                    .build());
        }

        EasyExcel.write(out, AttendanceMonthlyExportRow.class)
                .sheet("月度考勤" + year + "-" + month)
                .doWrite(rows);
    }
}
