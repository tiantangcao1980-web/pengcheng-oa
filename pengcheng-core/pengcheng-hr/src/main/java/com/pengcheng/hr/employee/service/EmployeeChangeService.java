package com.pengcheng.hr.employee.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pengcheng.hr.employee.entity.EmployeeChange;

/**
 * 人事异动服务（公司级）
 * <p>
 * 状态机参见 {@link EmployeeChange}。
 * 合法跳转：DRAFT → EFFECTIVE / REJECTED / CANCELLED；终止状态不可再变。
 */
public interface EmployeeChangeService {

    IPage<EmployeeChange> page(Page<EmployeeChange> page, Long userId, Integer changeType, Integer status);

    EmployeeChange getById(Long id);

    Long create(EmployeeChange change);

    /**
     * 审批通过 → 生效。
     * <p>
     * 不同 changeType 触发不同的副作用：
     * <ul>
     *   <li>TYPE_HIRE/JOIN：在 hr_employee_profile 创建/更新档案，复位 sys_user.is_quit=0</li>
     *   <li>TYPE_LEAVE：sys_user.is_quit=1</li>
     *   <li>TYPE_TRANSFER（含 PROMOTION/DEMOTION）：同步 profile.dept_id / position_id</li>
     *   <li>TYPE_SALARY_ADJUST：同步 profile.salary</li>
     * </ul>
     */
    void setEffective(Long id);

    /** 审批驳回 → REJECTED，可写 reason */
    void reject(Long id, String reason);

    /** 申请人撤销 → CANCELLED */
    void cancel(Long id);
}
