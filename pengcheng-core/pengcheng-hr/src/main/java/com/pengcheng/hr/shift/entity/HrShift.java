package com.pengcheng.hr.shift.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 班次定义（V49 引入，替代 AttendanceServiceImpl 中 9:00/18:00 硬编码）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("hr_shift")
public class HrShift extends BaseEntity {

    /** 1-固定 2-弹性 3-排班 4-免打卡 */
    public static final int TYPE_FIXED = 1;
    public static final int TYPE_FLEX = 2;
    public static final int TYPE_SCHEDULED = 3;
    public static final int TYPE_NO_CLOCK = 4;

    /** 默认班次编码（V49 预置） */
    public static final String CODE_STANDARD = "STANDARD";

    private String name;
    private String code;
    private Integer shiftType;
    private LocalTime workStart;
    private LocalTime workEnd;
    private Integer crossDay;
    private Integer lateToleranceMin;
    private Integer earlyToleranceMin;
    private Integer breakMinutes;
    private BigDecimal workHours;
    private Integer status;
    private String remark;
}
