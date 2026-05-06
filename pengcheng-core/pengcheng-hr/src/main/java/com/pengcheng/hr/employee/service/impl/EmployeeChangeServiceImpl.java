package com.pengcheng.hr.employee.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pengcheng.hr.employee.entity.EmployeeChange;
import com.pengcheng.hr.employee.entity.EmployeeProfile;
import com.pengcheng.hr.employee.mapper.EmployeeChangeMapper;
import com.pengcheng.hr.employee.service.EmployeeChangeService;
import com.pengcheng.hr.employee.service.EmployeeProfileService;
import com.pengcheng.system.entity.SysUser;
import com.pengcheng.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * 人事异动服务实现 — 包含完整状态机：
 * <ul>
 *   <li>DRAFT → EFFECTIVE：根据 changeType 触发档案/部门/薪资同步</li>
 *   <li>DRAFT → REJECTED：审批驳回</li>
 *   <li>DRAFT → CANCELLED：申请人撤销</li>
 *   <li>EFFECTIVE / REJECTED / CANCELLED：终止状态，不允许再变更</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmployeeChangeServiceImpl implements EmployeeChangeService {

    private final EmployeeChangeMapper employeeChangeMapper;
    private final SysUserService sysUserService;
    private final EmployeeProfileService employeeProfileService;

    @Override
    public IPage<EmployeeChange> page(Page<EmployeeChange> page, Long userId, Integer changeType, Integer status) {
        LambdaQueryWrapper<EmployeeChange> q = new LambdaQueryWrapper<>();
        if (userId != null) q.eq(EmployeeChange::getUserId, userId);
        if (changeType != null) q.eq(EmployeeChange::getChangeType, changeType);
        if (status != null) q.eq(EmployeeChange::getStatus, status);
        q.orderByDesc(EmployeeChange::getChangeDate);
        return employeeChangeMapper.selectPage(page, q);
    }

    @Override
    public EmployeeChange getById(Long id) {
        return employeeChangeMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(EmployeeChange change) {
        if (change == null || change.getUserId() == null
                || change.getChangeType() == null || change.getChangeDate() == null) {
            throw new IllegalArgumentException("用户ID、异动类型、异动日期不能为空");
        }
        if (change.getStatus() == null) change.setStatus(EmployeeChange.STATUS_DRAFT);
        if (change.getStatus() != EmployeeChange.STATUS_DRAFT) {
            throw new IllegalArgumentException("新建异动必须为草稿状态");
        }
        employeeChangeMapper.insert(change);
        return change.getId();
    }

    /**
     * 状态机：DRAFT → EFFECTIVE。
     * 已是 EFFECTIVE 则幂等返回；其他终止状态拒绝。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setEffective(Long id) {
        EmployeeChange change = mustGet(id);
        Integer cur = change.getStatus();
        if (cur != null && cur == EmployeeChange.STATUS_EFFECTIVE) {
            // 幂等
            return;
        }
        if (cur == null || cur != EmployeeChange.STATUS_DRAFT) {
            throw new IllegalStateException("仅草稿状态可生效，当前状态=" + cur);
        }
        // 未来日期不允许提前生效（预约生效需走调度，超出本任务范围）
        if (change.getChangeDate() != null && change.getChangeDate().isAfter(LocalDate.now())) {
            throw new IllegalStateException("异动日期晚于当前日期，不能立即生效");
        }
        change.setStatus(EmployeeChange.STATUS_EFFECTIVE);
        employeeChangeMapper.updateById(change);

        Integer type = change.getChangeType();
        if (type == null) return;

        switch (type) {
            case EmployeeChange.TYPE_JOIN -> applyHire(change);
            case EmployeeChange.TYPE_LEAVE -> applyLeave(change);
            case EmployeeChange.TYPE_TRANSFER -> applyTransfer(change);
            case EmployeeChange.TYPE_SALARY -> applySalary(change);
            case EmployeeChange.TYPE_OTHER -> log.info("异动 {} 类型为其他，无需同步业务字段", id);
            default -> log.warn("异动 {} 出现未知 changeType={}", id, type);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, String reason) {
        EmployeeChange change = mustGet(id);
        Integer cur = change.getStatus();
        if (cur == null || cur != EmployeeChange.STATUS_DRAFT) {
            throw new IllegalStateException("仅草稿状态可驳回，当前状态=" + cur);
        }
        change.setStatus(EmployeeChange.STATUS_REJECTED);
        if (reason != null && !reason.isBlank()) {
            change.setReason(reason);
        }
        employeeChangeMapper.updateById(change);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        EmployeeChange change = mustGet(id);
        Integer cur = change.getStatus();
        if (cur == null || cur != EmployeeChange.STATUS_DRAFT) {
            throw new IllegalStateException("仅草稿状态可撤销，当前状态=" + cur);
        }
        change.setStatus(EmployeeChange.STATUS_CANCELLED);
        employeeChangeMapper.updateById(change);
    }

    // =====================================================================

    private EmployeeChange mustGet(Long id) {
        if (id == null) throw new IllegalArgumentException("异动 ID 不能为空");
        EmployeeChange change = employeeChangeMapper.selectById(id);
        if (change == null) throw new IllegalArgumentException("异动记录不存在: " + id);
        return change;
    }

    /** 入职生效：复位 sys_user.is_quit；必要时创建/更新 profile（join_date / dept_id） */
    private void applyHire(EmployeeChange change) {
        SysUser user = sysUserService.getById(change.getUserId());
        if (user != null) {
            user.setIsQuit(0);
            if (change.getAfterDeptId() != null) {
                user.setDeptId(change.getAfterDeptId());
            }
            sysUserService.updateById(user);
        }
        EmployeeProfile profile = employeeProfileService.getByUserId(change.getUserId());
        if (profile == null) {
            profile = EmployeeProfile.builder()
                    .userId(change.getUserId())
                    .joinDate(change.getChangeDate())
                    .deptId(change.getAfterDeptId())
                    .positionId(change.getAfterPostId())
                    .salary(change.getAfterSalary())
                    .build();
        } else {
            if (profile.getJoinDate() == null) profile.setJoinDate(change.getChangeDate());
            if (change.getAfterDeptId() != null) profile.setDeptId(change.getAfterDeptId());
            if (change.getAfterPostId() != null) profile.setPositionId(change.getAfterPostId());
            if (change.getAfterSalary() != null) profile.setSalary(change.getAfterSalary());
        }
        employeeProfileService.saveOrUpdate(profile);
    }

    /** 离职生效：sys_user.is_quit=1 */
    private void applyLeave(EmployeeChange change) {
        SysUser user = sysUserService.getById(change.getUserId());
        if (user == null) return;
        if (user.getIsQuit() != null && user.getIsQuit() == 1) {
            log.warn("用户 {} 已离职，幂等忽略", change.getUserId());
            return;
        }
        user.setIsQuit(1);
        sysUserService.updateById(user);
    }

    /** 调岗（升职/降职/平调）：同步 profile.dept_id / position_id；同步 sys_user.dept_id */
    private void applyTransfer(EmployeeChange change) {
        EmployeeProfile profile = employeeProfileService.getByUserId(change.getUserId());
        if (profile == null) {
            profile = EmployeeProfile.builder()
                    .userId(change.getUserId())
                    .deptId(change.getAfterDeptId())
                    .positionId(change.getAfterPostId())
                    .build();
        } else {
            if (change.getAfterDeptId() != null) profile.setDeptId(change.getAfterDeptId());
            if (change.getAfterPostId() != null) profile.setPositionId(change.getAfterPostId());
        }
        employeeProfileService.saveOrUpdate(profile);

        if (change.getAfterDeptId() != null) {
            SysUser user = sysUserService.getById(change.getUserId());
            if (user != null) {
                user.setDeptId(change.getAfterDeptId());
                sysUserService.updateById(user);
            }
        }
    }

    /** 调薪：同步 profile.salary */
    private void applySalary(EmployeeChange change) {
        if (change.getAfterSalary() == null) {
            log.warn("调薪异动 {} 缺少 afterSalary，忽略薪资同步", change.getId());
            return;
        }
        EmployeeProfile profile = employeeProfileService.getByUserId(change.getUserId());
        if (profile == null) {
            profile = EmployeeProfile.builder()
                    .userId(change.getUserId())
                    .salary(change.getAfterSalary())
                    .build();
        } else {
            profile.setSalary(change.getAfterSalary());
        }
        employeeProfileService.saveOrUpdate(profile);
    }
}
