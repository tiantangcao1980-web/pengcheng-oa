package com.pengcheng.hr.attendance.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 考勤导入失败行（用于回写失败明细 Excel）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceImportError {

    @ExcelProperty("行号")
    private Integer rowNum;

    @ExcelProperty("工号")
    private String employeeNo;

    @ExcelProperty("姓名")
    private String userName;

    @ExcelProperty("日期")
    private String attendanceDate;

    @ExcelProperty("上班时间")
    private String clockInTime;

    @ExcelProperty("下班时间")
    private String clockOutTime;

    @ExcelProperty("失败原因")
    private String errorMessage;
}
