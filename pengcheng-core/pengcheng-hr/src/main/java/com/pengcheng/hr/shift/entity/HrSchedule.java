package com.pengcheng.hr.shift.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** 排班记录（弹性 / 排班制） */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("hr_schedule")
public class HrSchedule extends BaseEntity {
    private Long userId;
    private Long shiftId;
    private LocalDate scheduleDate;
    private Integer status;
    private String remark;
}
