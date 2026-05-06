package com.pengcheng.hr.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 考勤导入结果汇总
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceImportResultVO {
    private int totalRows;
    private int successRows;
    private int failedRows;
    @Builder.Default
    private List<AttendanceImportError> errors = new ArrayList<>();
}
