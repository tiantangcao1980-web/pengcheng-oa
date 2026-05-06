package com.pengcheng.hr.employee.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 人事异动实体（入职/离职/调岗/调薪等，公司级）
 * <p>
 * 状态机：
 * <pre>
 *   DRAFT(1) ───approve──▶ EFFECTIVE(2)
 *      │
 *      ├──reject──▶ REJECTED(3)
 *      └──cancel──▶ CANCELLED(4)
 *
 *   EFFECTIVE / REJECTED / CANCELLED 是终止状态，不可再变。
 * </pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("hr_employee_change")
public class EmployeeChange extends BaseEntity {

    /** 异动类型：1-入职 2-离职 3-调岗 4-调薪 5-其他 */
    public static final int TYPE_JOIN = 1;
    public static final int TYPE_LEAVE = 2;
    public static final int TYPE_TRANSFER = 3;
    public static final int TYPE_SALARY = 4;
    public static final int TYPE_OTHER = 5;
    /** 调岗 / 调薪别名（与 prompt 描述对齐） */
    public static final int TYPE_HIRE = TYPE_JOIN;
    public static final int TYPE_PROMOTION = TYPE_TRANSFER;
    public static final int TYPE_DEMOTION = TYPE_TRANSFER;
    public static final int TYPE_SALARY_ADJUST = TYPE_SALARY;

    /** 状态：1-草稿 2-已生效 3-已驳回 4-已撤销 */
    public static final int STATUS_DRAFT = 1;
    public static final int STATUS_EFFECTIVE = 2;
    public static final int STATUS_REJECTED = 3;
    public static final int STATUS_CANCELLED = 4;

    private Long userId;
    private Integer changeType;
    private LocalDate changeDate;
    private Long beforeDeptId;
    private Long afterDeptId;
    private Long beforePostId;
    private Long afterPostId;
    /** 调薪前薪资（V49 新增） */
    private BigDecimal beforeSalary;
    /** 调薪后薪资（V49 新增） */
    private BigDecimal afterSalary;
    private String reason;
    private String attachment;
    private Integer status;
}
