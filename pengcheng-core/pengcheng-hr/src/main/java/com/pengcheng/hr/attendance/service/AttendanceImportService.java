package com.pengcheng.hr.attendance.service;

import com.pengcheng.hr.attendance.dto.AttendanceImportResultVO;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * 考勤 Excel 导入 / 月度报表导出 服务（V49 引入，基于 EasyExcel）
 */
public interface AttendanceImportService {

    /**
     * 解析考勤 Excel 输入流，逐行写入 attendance_record。
     * 返回成功 / 失败统计与失败明细。
     */
    AttendanceImportResultVO importAttendance(InputStream inputStream);

    /**
     * 月度考勤报表导出（部门级）。
     *
     * @param year   年
     * @param month  月
     * @param deptId 部门 ID（null 表示全公司，受调用方权限控制）
     * @param out    导出输出流
     */
    void exportMonthlyReport(int year, int month, Long deptId, OutputStream out);
}
