package com.pengcheng.hr.shift.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** 员工默认班次绑定 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("hr_user_shift")
public class HrUserShift extends BaseEntity {
    private Long userId;
    private Long shiftId;
    private LocalDate effectiveStart;
    private LocalDate effectiveEnd;
}
