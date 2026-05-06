package com.pengcheng.hr.employee.service.impl;

import com.pengcheng.hr.employee.entity.EmployeeChange;
import com.pengcheng.hr.employee.entity.EmployeeProfile;
import com.pengcheng.hr.employee.mapper.EmployeeChangeMapper;
import com.pengcheng.hr.employee.service.EmployeeProfileService;
import com.pengcheng.system.entity.SysUser;
import com.pengcheng.system.service.SysUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * EmployeeChange 状态机覆盖测试：
 * <ul>
 *   <li>DRAFT → EFFECTIVE 五种 changeType（HIRE/LEAVE/TRANSFER/SALARY/OTHER）副作用</li>
 *   <li>DRAFT → REJECTED / DRAFT → CANCELLED</li>
 *   <li>反向流转拒绝（EFFECTIVE / REJECTED / CANCELLED 不能再变）</li>
 *   <li>幂等：EFFECTIVE → setEffective 再调用</li>
 *   <li>未来日期不能立即生效</li>
 * </ul>
 */
@DisplayName("EmployeeChangeStateMachine")
class EmployeeChangeStateMachineTest {

    private EmployeeChangeMapper mapper;
    private SysUserService sysUserService;
    private EmployeeProfileService profileService;
    private EmployeeChangeServiceImpl service;

    @BeforeEach
    void setUp() {
        mapper = mock(EmployeeChangeMapper.class);
        sysUserService = mock(SysUserService.class);
        profileService = mock(EmployeeProfileService.class);
        service = new EmployeeChangeServiceImpl(mapper, sysUserService, profileService);
    }

    private EmployeeChange draft(int type) {
        EmployeeChange c = EmployeeChange.builder()
                .userId(1L).changeType(type).changeDate(LocalDate.now())
                .status(EmployeeChange.STATUS_DRAFT)
                .build();
        c.setId(100L);
        return c;
    }

    @Test
    @DisplayName("create: 必填校验 + 默认 DRAFT")
    void create_validates_and_defaults_to_draft() {
        EmployeeChange c = EmployeeChange.builder()
                .userId(1L).changeType(EmployeeChange.TYPE_JOIN).changeDate(LocalDate.now()).build();
        when(mapper.insert(any())).thenAnswer(inv -> {
            ((EmployeeChange) inv.getArgument(0)).setId(99L);
            return 1;
        });
        Long id = service.create(c);
        assertThat(id).isEqualTo(99L);
        assertThat(c.getStatus()).isEqualTo(EmployeeChange.STATUS_DRAFT);

        assertThatThrownBy(() -> service.create(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create(EmployeeChange.builder().build()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("HIRE 生效: 创建/更新 profile + 复位 sys_user.is_quit")
    void hire_effective_creates_profile_and_resets_is_quit() {
        EmployeeChange c = draft(EmployeeChange.TYPE_JOIN);
        c.setAfterDeptId(50L);
        c.setAfterPostId(7L);
        c.setAfterSalary(new BigDecimal("12000.00"));
        when(mapper.selectById(100L)).thenReturn(c);

        SysUser u = new SysUser(); u.setId(1L); u.setIsQuit(1);
        when(sysUserService.getById(1L)).thenReturn(u);
        when(profileService.getByUserId(1L)).thenReturn(null);

        service.setEffective(100L);

        assertThat(c.getStatus()).isEqualTo(EmployeeChange.STATUS_EFFECTIVE);
        assertThat(u.getIsQuit()).isEqualTo(0);
        assertThat(u.getDeptId()).isEqualTo(50L);

        ArgumentCaptor<EmployeeProfile> cap = ArgumentCaptor.forClass(EmployeeProfile.class);
        verify(profileService).saveOrUpdate(cap.capture());
        EmployeeProfile p = cap.getValue();
        assertThat(p.getUserId()).isEqualTo(1L);
        assertThat(p.getDeptId()).isEqualTo(50L);
        assertThat(p.getPositionId()).isEqualTo(7L);
        assertThat(p.getSalary()).isEqualByComparingTo("12000.00");
    }

    @Test
    @DisplayName("LEAVE 生效: sys_user.is_quit = 1")
    void leave_effective_sets_is_quit() {
        EmployeeChange c = draft(EmployeeChange.TYPE_LEAVE);
        when(mapper.selectById(100L)).thenReturn(c);
        SysUser u = new SysUser(); u.setId(1L); u.setIsQuit(0);
        when(sysUserService.getById(1L)).thenReturn(u);

        service.setEffective(100L);

        assertThat(u.getIsQuit()).isEqualTo(1);
        verify(sysUserService).updateById(u);
    }

    @Test
    @DisplayName("TRANSFER 生效: profile.dept_id / position_id 同步")
    void transfer_effective_updates_profile_and_user() {
        EmployeeChange c = draft(EmployeeChange.TYPE_TRANSFER);
        c.setAfterDeptId(99L);
        c.setAfterPostId(3L);
        when(mapper.selectById(100L)).thenReturn(c);

        EmployeeProfile existing = EmployeeProfile.builder().userId(1L).deptId(10L).build();
        existing.setId(500L);
        when(profileService.getByUserId(1L)).thenReturn(existing);

        SysUser u = new SysUser(); u.setId(1L); u.setDeptId(10L);
        when(sysUserService.getById(1L)).thenReturn(u);

        service.setEffective(100L);

        assertThat(existing.getDeptId()).isEqualTo(99L);
        assertThat(existing.getPositionId()).isEqualTo(3L);
        assertThat(u.getDeptId()).isEqualTo(99L);
        verify(profileService).saveOrUpdate(existing);
    }

    @Test
    @DisplayName("SALARY 生效: profile.salary 同步")
    void salary_effective_updates_salary() {
        EmployeeChange c = draft(EmployeeChange.TYPE_SALARY);
        c.setBeforeSalary(new BigDecimal("10000"));
        c.setAfterSalary(new BigDecimal("15000"));
        when(mapper.selectById(100L)).thenReturn(c);

        EmployeeProfile existing = EmployeeProfile.builder().userId(1L).salary(new BigDecimal("10000")).build();
        existing.setId(501L);
        when(profileService.getByUserId(1L)).thenReturn(existing);

        service.setEffective(100L);

        assertThat(existing.getSalary()).isEqualByComparingTo("15000");
        verify(profileService).saveOrUpdate(existing);
    }

    @Test
    @DisplayName("OTHER 生效: 不触发任何业务字段同步")
    void other_effective_no_side_effect() {
        EmployeeChange c = draft(EmployeeChange.TYPE_OTHER);
        when(mapper.selectById(100L)).thenReturn(c);
        service.setEffective(100L);
        verify(profileService, never()).saveOrUpdate(any());
        verify(sysUserService, never()).updateById(any());
    }

    @Test
    @DisplayName("reject: DRAFT → REJECTED 写 reason")
    void reject_from_draft_writes_reason() {
        EmployeeChange c = draft(EmployeeChange.TYPE_TRANSFER);
        when(mapper.selectById(100L)).thenReturn(c);
        service.reject(100L, "材料不齐");
        assertThat(c.getStatus()).isEqualTo(EmployeeChange.STATUS_REJECTED);
        assertThat(c.getReason()).isEqualTo("材料不齐");
    }

    @Test
    @DisplayName("cancel: DRAFT → CANCELLED")
    void cancel_from_draft() {
        EmployeeChange c = draft(EmployeeChange.TYPE_TRANSFER);
        when(mapper.selectById(100L)).thenReturn(c);
        service.cancel(100L);
        assertThat(c.getStatus()).isEqualTo(EmployeeChange.STATUS_CANCELLED);
    }

    @Test
    @DisplayName("反向流转拒绝: EFFECTIVE 不能再驳回 / 撤销 / 重复生效")
    void terminal_states_reject_further_transitions() {
        EmployeeChange c = draft(EmployeeChange.TYPE_TRANSFER);
        c.setStatus(EmployeeChange.STATUS_EFFECTIVE);
        when(mapper.selectById(100L)).thenReturn(c);

        // 重复生效 → 幂等返回
        service.setEffective(100L);
        verify(profileService, never()).saveOrUpdate(any());

        // 已生效不能驳回
        assertThatThrownBy(() -> service.reject(100L, "x"))
                .isInstanceOf(IllegalStateException.class);
        // 已生效不能撤销
        assertThatThrownBy(() -> service.cancel(100L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("反向流转拒绝: REJECTED / CANCELLED 不能再生效")
    void rejected_or_cancelled_cannot_become_effective() {
        EmployeeChange c1 = draft(EmployeeChange.TYPE_TRANSFER);
        c1.setStatus(EmployeeChange.STATUS_REJECTED);
        when(mapper.selectById(101L)).thenReturn(c1);
        c1.setId(101L);
        assertThatThrownBy(() -> service.setEffective(101L))
                .isInstanceOf(IllegalStateException.class);

        EmployeeChange c2 = draft(EmployeeChange.TYPE_TRANSFER);
        c2.setStatus(EmployeeChange.STATUS_CANCELLED);
        c2.setId(102L);
        when(mapper.selectById(102L)).thenReturn(c2);
        assertThatThrownBy(() -> service.setEffective(102L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("未来日期不能立即生效")
    void future_date_cannot_be_effective_now() {
        EmployeeChange c = draft(EmployeeChange.TYPE_TRANSFER);
        c.setChangeDate(LocalDate.now().plusDays(7));
        when(mapper.selectById(100L)).thenReturn(c);
        assertThatThrownBy(() -> service.setEffective(100L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("setEffective: 不存在的 id 抛参数错误")
    void set_effective_missing_id() {
        when(mapper.selectById(999L)).thenReturn(null);
        assertThatThrownBy(() -> service.setEffective(999L)).isInstanceOf(IllegalArgumentException.class);
    }
}
