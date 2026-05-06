package com.pengcheng.hr;

import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.attendance.mapper.AttendanceRecordMapper;
import com.pengcheng.hr.attendance.mapper.CompensateRequestMapper;
import com.pengcheng.hr.attendance.mapper.LeaveRequestMapper;
import com.pengcheng.hr.attendance.mapper.SignInRecordMapper;
import com.pengcheng.hr.employee.mapper.EmployeeChangeMapper;
import com.pengcheng.hr.employee.mapper.EmployeeProfileMapper;
import com.pengcheng.hr.performance.mapper.KpiPeriodMapper;
import com.pengcheng.hr.performance.mapper.KpiReviewRelationMapper;
import com.pengcheng.hr.performance.mapper.KpiScoreMapper;
import com.pengcheng.hr.performance.mapper.KpiTemplateMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HR 模块 8 个 Mapper 是否按规划挂上 @DataScope 的反射断言。
 * <p>
 * 框架级数据隔离的端到端验证（admin / 部门内 / 越权）由
 * {@code DataPermissionInterceptorTest} 在 pengcheng-db 模块覆盖；
 * 这里只校验 HR 模块的 Mapper 注解契约。
 */
@DisplayName("HrDataScopeAnnotation")
class HrDataScopeAnnotationTest {

    private DataScope findScope(Class<?> clazz, String methodName) throws NoSuchMethodException {
        for (Method m : clazz.getMethods()) {
            if (m.getName().equals(methodName) && m.isAnnotationPresent(DataScope.class)) {
                return m.getAnnotation(DataScope.class);
            }
        }
        throw new NoSuchMethodException(clazz.getName() + "#" + methodName);
    }

    @Test
    @DisplayName("员工档案 / 异动 / 考勤 / 请假 / 调休 / 签到 → 部门级 + 用户级")
    void dept_and_user_scope_present() throws Exception {
        for (Class<?> c : new Class<?>[]{
                EmployeeProfileMapper.class, EmployeeChangeMapper.class,
                AttendanceRecordMapper.class, LeaveRequestMapper.class,
                CompensateRequestMapper.class, SignInRecordMapper.class,
                KpiScoreMapper.class
        }) {
            DataScope ds = findScope(c, "selectListWithScope");
            assertThat(ds.deptAlias()).as(c.getSimpleName() + " deptAlias").isEqualTo("dept_id");
            assertThat(ds.userAlias()).as(c.getSimpleName() + " userAlias").isEqualTo("user_id");
        }
    }

    @Test
    @DisplayName("KpiReviewRelation 按评估人精确隔离 → manager_id")
    void kpi_review_relation_uses_manager_id() throws Exception {
        DataScope ds = findScope(KpiReviewRelationMapper.class, "selectListWithScope");
        assertThat(ds.userAlias()).isEqualTo("manager_id");
    }

    @Test
    @DisplayName("KpiPeriod / KpiTemplate 公共字典 → 不挂 @DataScope")
    void kpi_period_and_template_are_dictionaries() {
        for (Method m : KpiPeriodMapper.class.getMethods()) {
            assertThat(m.isAnnotationPresent(DataScope.class)).isFalse();
        }
        for (Method m : KpiTemplateMapper.class.getMethods()) {
            assertThat(m.isAnnotationPresent(DataScope.class)).isFalse();
        }
    }
}
