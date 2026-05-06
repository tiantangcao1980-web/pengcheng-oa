package com.pengcheng.admin.controller.hr;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.pengcheng.common.result.Result;
import com.pengcheng.hr.attendance.dto.*;
import com.pengcheng.hr.attendance.entity.AttendanceRecord;
import com.pengcheng.hr.attendance.entity.CompensateRequest;
import com.pengcheng.hr.attendance.entity.LeaveRequest;
import com.pengcheng.hr.attendance.service.AttendanceImportService;
import com.pengcheng.hr.attendance.service.AttendanceService;
import com.pengcheng.system.annotation.Log;
import com.pengcheng.system.annotation.Log.BusinessType;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 考勤/请假/调休管理（公司级假勤，归属人事模块）
 * 路径保持 /admin/attendance 以兼容前端与菜单
 */
@RestController
@RequestMapping("/admin/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final AttendanceImportService attendanceImportService;

    @PostMapping("/clock-in")
    @Log(title = "考勤打卡", businessType = BusinessType.INSERT)
    public Result<Long> clockIn(@RequestBody ClockInDTO dto) {
        return Result.ok(attendanceService.clockIn(dto));
    }

    @PostMapping("/clock-out")
    @Log(title = "考勤打卡", businessType = BusinessType.INSERT)
    public Result<Long> clockOut(@RequestBody ClockInDTO dto) {
        return Result.ok(attendanceService.clockOut(dto));
    }

    @PostMapping("/leave")
    @Log(title = "请假申请", businessType = BusinessType.INSERT)
    public Result<Long> submitLeave(@RequestBody LeaveRequestDTO dto) {
        return Result.ok(attendanceService.submitLeaveRequest(dto));
    }

    @PostMapping("/sign-in")
    @Log(title = "签到", businessType = BusinessType.INSERT)
    public Result<Long> signIn(@RequestBody SignInDTO dto) {
        return Result.ok(attendanceService.signIn(dto));
    }

    @GetMapping("/monthly")
    public Result<AttendanceMonthlyVO> monthlySummary(
            @RequestParam Long userId,
            @RequestParam Integer year,
            @RequestParam Integer month) {
        return Result.ok(attendanceService.getMonthlySummary(userId, year, month));
    }

    @GetMapping("/records")
    @SaCheckPermission("hr:attendance:list")
    public Result<List<AttendanceRecord>> records(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate) {
        return Result.ok(attendanceService.listAttendanceRecords(userId, startDate, endDate));
    }

    @GetMapping("/leave/list")
    public Result<List<LeaveRequest>> leaveList(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Integer status) {
        return Result.ok(attendanceService.listLeaveRequests(userId, status));
    }

    @GetMapping("/compensate/list")
    public Result<List<CompensateRequest>> compensateList(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Integer status) {
        return Result.ok(attendanceService.listCompensateRequests(userId, status));
    }

    // ============================ V49 新增 ============================

    /**
     * 考勤 Excel 导入（POST /admin/attendance/import）
     * 列：工号 / 姓名 / 日期(yyyy-MM-dd) / 上班时间(HH:mm) / 下班时间(HH:mm) / 备注
     */
    @PostMapping("/import")
    @SaCheckPermission("hr:attendance:import")
    @Log(title = "考勤导入", businessType = BusinessType.INSERT)
    public Result<AttendanceImportResultVO> importAttendance(@RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("上传文件不能为空");
        return Result.ok(attendanceImportService.importAttendance(file.getInputStream()));
    }

    /**
     * 月度考勤报表导出（GET /admin/attendance/export?month=2026-05&deptId=1）
     */
    @GetMapping("/export")
    @SaCheckPermission("hr:attendance:export")
    @Log(title = "考勤导出", businessType = BusinessType.EXPORT)
    public void exportMonthlyReport(@RequestParam String month,
                                    @RequestParam(required = false) Long deptId,
                                    HttpServletResponse response) throws IOException {
        YearMonth ym = YearMonth.parse(month, DateTimeFormatter.ofPattern("yyyy-MM"));
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        String fileName = URLEncoder.encode("attendance-" + month + ".xlsx", StandardCharsets.UTF_8);
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName);
        attendanceImportService.exportMonthlyReport(ym.getYear(), ym.getMonthValue(), deptId, response.getOutputStream());
    }
}
