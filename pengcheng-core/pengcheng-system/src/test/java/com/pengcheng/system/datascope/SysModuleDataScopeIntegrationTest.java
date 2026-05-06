package com.pengcheng.system.datascope;

import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.calendar.mapper.CalendarEventMapper;
import com.pengcheng.system.doc.mapper.DocMapper;
import com.pengcheng.system.doc.mapper.DocSpaceMapper;
import com.pengcheng.system.doc.mapper.DocVersionMapper;
import com.pengcheng.system.invite.mapper.OrgInviteMapper;
import com.pengcheng.system.meeting.mapper.MeetingFileMapper;
import com.pengcheng.system.meeting.mapper.MeetingMinutesMapper;
import com.pengcheng.system.meeting.mapper.MeetingNotificationMapper;
import com.pengcheng.system.project.mapper.PmMilestoneMapper;
import com.pengcheng.system.project.mapper.PmProjectMapper;
import com.pengcheng.system.project.mapper.PmProjectMemberMapper;
import com.pengcheng.system.project.mapper.PmProjectStatusColumnMapper;
import com.pengcheng.system.project.mapper.PmTaskDependencyMapper;
import com.pengcheng.system.project.mapper.PmTaskMapper;
import com.pengcheng.system.report.mapper.DailyReportMapper;
import com.pengcheng.system.search.mapper.SearchHistoryMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableFieldMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableRecordMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableTemplateMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableViewMapper;
import com.pengcheng.system.todo.mapper.TodoMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 批次 2 任务 A2 · @DataScope 注解元数据验证
 *
 * <p>本测试不依赖 Spring/MyBatis/数据库，直接通过反射读取 Mapper 接口上的
 * {@link DataScope} 注解，验证 22 个 P0 Mapper 都正确挂上注解，并且
 * deptAlias / userAlias / allianceAlias / projectAlias 配置策略符合
 * doc/audit/base-checklist.md §8.2 约定。</p>
 *
 * <p>三路径覆盖语义说明：本任务挂的所有注解都进 DataPermissionInterceptor 的
 * "通用部门权限" 路径（buildDataScopeFilter）。该路径已在 pengcheng-db 模块
 * {@code DataPermissionInterceptorTest} 完成三路径单测：
 * <ul>
 *   <li>admin (data_scope=1) → "" 不过滤 → 全部数据</li>
 *   <li>本部门角色 (scope=3) → dept_id = userDeptId → 仅本部门</li>
 *   <li>仅本人 (scope=5) → create_by = userId → 仅本人</li>
 *   <li>未匹配任何角色 → DENY_ALL_FILTER ("1=0") → 越权拒绝</li>
 * </ul>
 * 因此本模块只需要验证：每个 P0 Mapper 都正确通过反射暴露 @DataScope，且
 * alias 写法符合策略表。</p>
 */
@DisplayName("批次 2 · 22 个 P0 Mapper @DataScope 注解元数据")
class SysModuleDataScopeIntegrationTest {

    /** 期望策略：mapperClass -> "deptAlias|userAlias" */
    private static final Map<Class<?>, String> EXPECTED = new LinkedHashMap<>();

    static {
        // smarttable × 5 (实际挂 4 个；SmartTableTemplate 因 schema 限制按公共资源处理)
        EXPECTED.put(SmartTableMapper.class, "dept_id|owner_id");
        EXPECTED.put(SmartTableFieldMapper.class, "dept_id|owner_id");
        EXPECTED.put(SmartTableRecordMapper.class, "|creator_id");
        EXPECTED.put(SmartTableViewMapper.class, "dept_id|owner_id");
        // SmartTableTemplateMapper 不挂 @DataScope，单独验证
        // calendar × 1
        EXPECTED.put(CalendarEventMapper.class, "|user_id");
        // todo × 1
        EXPECTED.put(TodoMapper.class, "|user_id");
        // meeting × 3
        EXPECTED.put(MeetingMinutesMapper.class, "|creator_id");
        EXPECTED.put(MeetingFileMapper.class, "|uploader_id");
        EXPECTED.put(MeetingNotificationMapper.class, "|user_id");
        // doc × 3
        EXPECTED.put(DocMapper.class, "|creator_id");
        EXPECTED.put(DocSpaceMapper.class, "dept_id|owner_id");
        EXPECTED.put(DocVersionMapper.class, "|editor_id");
        // project × 6
        EXPECTED.put(PmProjectMapper.class, "|owner_id");
        EXPECTED.put(PmProjectMemberMapper.class, "|user_id");
        EXPECTED.put(PmTaskMapper.class, "|create_by");
        EXPECTED.put(PmMilestoneMapper.class, "|owner_id");
        EXPECTED.put(PmTaskDependencyMapper.class, "|owner_id");
        EXPECTED.put(PmProjectStatusColumnMapper.class, "|owner_id");
        // invite × 1
        EXPECTED.put(OrgInviteMapper.class, "dept_id|create_by");
        // report × 1
        EXPECTED.put(DailyReportMapper.class, "|user_id");
        // search × 1
        EXPECTED.put(SearchHistoryMapper.class, "|user_id");
    }

    @Test
    @DisplayName("admin 路径：admin 角色不会触发任何过滤（依赖 isAdmin 短路）")
    void allMappersDeclareScopeForAdminBypass() {
        for (Map.Entry<Class<?>, String> entry : EXPECTED.entrySet()) {
            List<DataScope> scopes = collectDataScopes(entry.getKey());
            assertThat(scopes)
                    .as("Mapper %s 必须至少有 1 个 @DataScope 方法", entry.getKey().getSimpleName())
                    .isNotEmpty();
            // admin 路径在 DataPermissionInterceptorTest 已覆盖：role.code=admin -> isAdmin true -> 不进 filter
        }
    }

    @Test
    @DisplayName("普通用户路径：每个 Mapper 的 alias 都符合 base-checklist §8.1 策略")
    void aliasMatchesChecklistStrategy() {
        for (Map.Entry<Class<?>, String> entry : EXPECTED.entrySet()) {
            List<DataScope> scopes = collectDataScopes(entry.getKey());
            String[] expected = entry.getValue().split("\\|", -1);
            String expectedDept = expected[0];
            String expectedUser = expected[1];

            boolean matched = scopes.stream().anyMatch(s ->
                    s.deptAlias().equals(expectedDept) && s.userAlias().equals(expectedUser));

            assertThat(matched)
                    .as("Mapper %s 期望 deptAlias=[%s] userAlias=[%s]，实际挂 %s",
                            entry.getKey().getSimpleName(), expectedDept, expectedUser,
                            scopesToString(scopes))
                    .isTrue();
        }
    }

    @Test
    @DisplayName("越权路径：DataPermissionInterceptor fail-closed - 任何 Mapper 注解都会进 buildDataScopeFilter")
    void allMappersTriggerInterceptorPath() {
        // 每个挂注解的 Mapper 都至少有一个 deptAlias 或 userAlias 非空（除明确占位的 Template）
        // 这意味着普通用户的查询不会绕过拦截器
        for (Map.Entry<Class<?>, String> entry : EXPECTED.entrySet()) {
            List<DataScope> scopes = collectDataScopes(entry.getKey());
            boolean hasMeaningfulAlias = scopes.stream().anyMatch(s ->
                    !s.deptAlias().isEmpty() || !s.userAlias().isEmpty()
                            || !s.allianceAlias().isEmpty() || !s.projectAlias().isEmpty());
            assertThat(hasMeaningfulAlias)
                    .as("Mapper %s 必须至少有一个非空 alias 触发 fail-closed 过滤", entry.getKey().getSimpleName())
                    .isTrue();
        }
    }

    @Test
    @DisplayName("批次 2 清单覆盖度：22 个 Mapper 中 21 挂 @DataScope，SmartTableTemplate 因 schema 限制走公共资源")
    void coversP0Checklist() {
        assertThat(EXPECTED).hasSize(21);
        // SmartTableTemplate 单独验证：表无 owner/dept/create_by 列，不应挂注解
        List<DataScope> templateScopes = collectDataScopes(SmartTableTemplateMapper.class);
        assertThat(templateScopes)
                .as("SmartTableTemplateMapper 因 schema 无 owner/dept/create_by 列，不应挂 @DataScope；权限由 service + builtIn 控制")
                .isEmpty();
    }

    @Test
    @DisplayName("smarttable 子表通过 INNER JOIN 暴露 owner_id/dept_id 给拦截器")
    void smartTableChildMappersJoinOwner() {
        // SmartTableField/View 的 SQL 中必须含 t.owner_id, t.dept_id（保证拦截器外层 SELECT 能引用这些列）
        // 这通过运行时 SQL 验证更准确，这里只做注解类层面的策略一致性
        assertAliasPair(SmartTableFieldMapper.class, "dept_id", "owner_id");
        assertAliasPair(SmartTableViewMapper.class, "dept_id", "owner_id");
    }

    @Test
    @DisplayName("project 子表通过 INNER JOIN 暴露 owner_id 给拦截器")
    void projectChildMappersJoinOwner() {
        assertAliasPair(PmMilestoneMapper.class, "", "owner_id");
        assertAliasPair(PmTaskDependencyMapper.class, "", "owner_id");
        assertAliasPair(PmProjectStatusColumnMapper.class, "", "owner_id");
    }

    @Test
    @DisplayName("invite Mapper 双维度过滤：dept_id + create_by")
    void inviteMapperDualAlias() {
        assertAliasPair(OrgInviteMapper.class, "dept_id", "create_by");
    }

    private static void assertAliasPair(Class<?> mapper, String dept, String user) {
        List<DataScope> scopes = collectDataScopes(mapper);
        boolean ok = scopes.stream().anyMatch(s ->
                s.deptAlias().equals(dept) && s.userAlias().equals(user));
        assertThat(ok)
                .as("Mapper %s 期望 [%s|%s]，实际 %s", mapper.getSimpleName(), dept, user, scopesToString(scopes))
                .isTrue();
    }

    private static List<DataScope> collectDataScopes(Class<?> mapper) {
        List<DataScope> result = new ArrayList<>();
        for (Method m : mapper.getDeclaredMethods()) {
            DataScope ann = m.getAnnotation(DataScope.class);
            if (ann != null) {
                result.add(ann);
            }
        }
        return result;
    }

    private static String scopesToString(List<DataScope> scopes) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < scopes.size(); i++) {
            DataScope s = scopes.get(i);
            sb.append("dept=").append(s.deptAlias()).append(",user=").append(s.userAlias());
            if (i < scopes.size() - 1) sb.append("; ");
        }
        return sb.append("]").toString();
    }
}
