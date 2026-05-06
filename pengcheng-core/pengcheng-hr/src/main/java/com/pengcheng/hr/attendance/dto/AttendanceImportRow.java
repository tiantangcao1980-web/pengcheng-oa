package com.pengcheng.hr.attendance.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 考勤导入行（EasyExcel 模板字段）
 * <p>
 * 列：工号 / 姓名 / 日期(yyyy-MM-dd) / 上班时间(HH:mm) / 下班时间(HH:mm) / 备注
 */
@Data
@NoArgsConstructor
public class AttendanceImportRow {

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

    @ExcelProperty("备注")
    private String remark;
}
