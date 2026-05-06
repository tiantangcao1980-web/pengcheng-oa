package com.pengcheng.hr.attendance.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 月度考勤报表行
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceMonthlyExportRow {

    @ExcelProperty("员工")
    private String employeeNo;

    @ExcelProperty("姓名")
    private String userName;

    @ExcelProperty("部门")
    private String deptName;

    @ExcelProperty("正常天数")
    private Integer normalDays;

    @ExcelProperty("迟到")
    private Integer lateTimes;

    @ExcelProperty("早退")
    private Integer earlyLeaveTimes;

    @ExcelProperty("缺勤")
    private Integer absentDays;

    @ExcelProperty("请假")
    private Integer leaveDays;

    @ExcelProperty("调休")
    private Integer compensateDays;
}
