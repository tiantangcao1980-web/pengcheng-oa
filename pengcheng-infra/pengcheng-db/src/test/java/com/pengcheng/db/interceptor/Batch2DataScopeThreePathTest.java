package com.pengcheng.db.interceptor;

import com.pengcheng.common.annotation.DataScope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 批次 2 任务 A2 · @DataScope 三路径行为测试
 *
 * <p>覆盖场景：
 * <ul>
 *   <li>admin 路径：admin 角色（code=admin）→ isAdmin 短路 → 不进 filter（行为由
 *       {@link DataPermissionInterceptor#beforeQuery} 主路径判断，本测试通过 buildDataScopeFilter
 *       间接验证：scope=1 → "" 不过滤）</li>
 *   <li>普通用户路径：scope=3（本部门）→ deptAlias = userDeptId；scope=5（仅本人）→ userAlias = userId</li>
 *   <li>越权路径：未匹配任何角色规则（无角色 / scope 不识别）→ DENY_ALL_FILTER (1=0)</li>
 * </ul>
 *
 * <p>每种 alias 配置都跑一遍三路径，覆盖批次 2 的 6 类策略组合：
 * <ul>
 *   <li>(dept=dept_id, user=owner_id) — SmartTable / DocSpace</li>
 *   <li>(dept="", user=owner_id) — PmProject 子表</li>
 *   <li>(dept="", user=user_id) — Calendar / Todo / DailyReport / SearchHistory</li>
 *   <li>(dept="", user=creator_id) — SmartTableRecord / MeetingMinutes / Doc</li>
 *   <li>(dept="", user=create_by) — PmTask</li>
 *   <li>(dept=dept_id, user=create_by) — OrgInvite</li>
 * </ul>
 */
@DisplayName("批次 2 · 22 P0 Mapper @DataScope 三路径行为")
class Batch2DataScopeThreePathTest {

    private final DataPermissionInterceptor interceptor = new DataPermissionInterceptor();

    private static final Map<String, String[]> STRATEGY_TABLE = new LinkedHashMap<>();

    static {
        STRATEGY_TABLE.put("smart_table", new String[]{"dept_id", "owner_id"});
        STRATEGY_TABLE.put("doc_space", new String[]{"dept_id", "owner_id"});
        STRATEGY_TABLE.put("pm_project", new String[]{"", "owner_id"});
        STRATEGY_TABLE.put("calendar", new String[]{"", "user_id"});
        STRATEGY_TABLE.put("todo", new String[]{"", "user_id"});
        STRATEGY_TABLE.put("doc_creator", new String[]{"", "creator_id"});
        STRATEGY_TABLE.put("meeting_minutes", new String[]{"", "creator_id"});
        STRATEGY_TABLE.put("meeting_file", new String[]{"", "uploader_id"});
        STRATEGY_TABLE.put("doc_version", new String[]{"", "editor_id"});
        STRATEGY_TABLE.put("pm_task", new String[]{"", "create_by"});
        STRATEGY_TABLE.put("org_invite", new String[]{"dept_id", "create_by"});
    }

    @Test
    @DisplayName("路径 1 admin：data_scope=1 → 返回空过滤 → 全部数据可见")
    void adminScopeReturnsEmptyFilter() {
        for (Map.Entry<String, String[]> entry : STRATEGY_TABLE.entrySet()) {
            String[] aliases = entry.getValue();
            DataScope scope = scope(aliases[0], aliases[1], "", "");

            String filter = ReflectionTestUtils.invokeMethod(
                    interceptor, "buildDataScopeFilter",
                    100L, scope,
                    new FakeRoleMapper(List.of(role("admin", 1, 1L))),
                    new FakeUserMapper(user(200L)));

            assertThat(filter)
                    .as("admin 角色 (scope=1) 不应注入过滤；策略 %s", entry.getKey())
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("路径 2A 普通用户·本部门 (scope=3)：用 deptAlias = userDeptId 过滤")
    void normalUserDeptScopeFilters() {
        // 仅对配置了 deptAlias 的策略起效
        for (Map.Entry<String, String[]> entry : STRATEGY_TABLE.entrySet()) {
            String[] aliases = entry.getValue();
            String deptAlias = aliases[0];
            DataScope scope = scope(deptAlias, aliases[1], "", "");

            String filter = ReflectionTestUtils.invokeMethod(
                    interceptor, "buildDataScopeFilter",
                    101L, scope,
                    new FakeRoleMapper(List.of(role("staff", 3, 2L))),
                    new FakeUserMapper(user(300L)));

            String effectiveDept = deptAlias.isEmpty() ? "dept_id" : deptAlias;
            assertThat(filter)
                    .as("普通用户·本部门 (scope=3) 期望含 %s = 300；策略 %s", effectiveDept, entry.getKey())
                    .contains(effectiveDept + " = 300");
        }
    }

    @Test
    @DisplayName("路径 2B 普通用户·仅本人 (scope=5)：用 userAlias = userId 过滤")
    void normalUserSelfScopeFilters() {
        for (Map.Entry<String, String[]> entry : STRATEGY_TABLE.entrySet()) {
            String[] aliases = entry.getValue();
            String userAlias = aliases[1];
            DataScope scope = scope(aliases[0], userAlias, "", "");

            String filter = ReflectionTestUtils.invokeMethod(
                    interceptor, "buildDataScopeFilter",
                    102L, scope,
                    new FakeRoleMapper(List.of(role("self", 5, 3L))),
                    new FakeUserMapper(user(300L)));

            String effectiveUser = userAlias.isEmpty() ? "create_by" : userAlias;
            assertThat(filter)
                    .as("普通用户·仅本人 (scope=5) 期望含 %s = 102；策略 %s", effectiveUser, entry.getKey())
                    .contains(effectiveUser + " = 102");
        }
    }

    @Test
    @DisplayName("路径 3 越权：无角色 → DENY_ALL_FILTER (1=0)")
    void unauthorizedReturnsDenyAll() {
        for (Map.Entry<String, String[]> entry : STRATEGY_TABLE.entrySet()) {
            String[] aliases = entry.getValue();
            DataScope scope = scope(aliases[0], aliases[1], "", "");

            String filter = ReflectionTestUtils.invokeMethod(
                    interceptor, "buildDataScopeFilter",
                    103L, scope,
                    new FakeRoleMapper(Collections.emptyList()),
                    new FakeUserMapper(user(300L)));

            assertThat(filter)
                    .as("越权用户（无角色）应 fail-closed 1=0；策略 %s", entry.getKey())
                    .isEqualTo("1=0");
        }
    }

    @Test
    @DisplayName("路径 3·变体：未识别 scope 也走 fail-closed")
    void unrecognizedScopeReturnsDenyAll() {
        for (Map.Entry<String, String[]> entry : STRATEGY_TABLE.entrySet()) {
            String[] aliases = entry.getValue();
            DataScope scope = scope(aliases[0], aliases[1], "", "");

            String filter = ReflectionTestUtils.invokeMethod(
                    interceptor, "buildDataScopeFilter",
                    104L, scope,
                    new FakeRoleMapper(List.of(role("unknown", 99, 4L))),
                    new FakeUserMapper(user(300L)));

            assertThat(filter)
                    .as("scope=99 未识别 → fail-closed；策略 %s", entry.getKey())
                    .isEqualTo("1=0");
        }
    }

    @Test
    @DisplayName("路径 2C 普通用户·部门及子部门 (scope=4)：递归过滤含 FIND_IN_SET")
    void normalUserDeptAndSubScopeFilters() {
        DataScope scope = scope("dept_id", "owner_id", "", "");

        String filter = ReflectionTestUtils.invokeMethod(
                interceptor, "buildDataScopeFilter",
                105L, scope,
                new FakeRoleMapper(List.of(role("manager", 4, 5L))),
                new FakeUserMapper(user(300L)));

        assertThat(filter)
                .contains("dept_id IN")
                .contains("FIND_IN_SET(300, ancestors)");
    }

    @Test
    @DisplayName("路径 2D 普通用户·自定义部门列表 (scope=2)：用角色绑定的 dept 列表过滤")
    void normalUserCustomDeptListScopeFilters() {
        DataScope scope = scope("dept_id", "owner_id", "", "");

        String filter = ReflectionTestUtils.invokeMethod(
                interceptor, "buildDataScopeFilter",
                106L, scope,
                new FakeRoleMapper(List.of(role("custom", 2, 6L))),
                new FakeUserMapper(user(300L)));

        assertThat(filter)
                .contains("dept_id IN (SELECT dept_id FROM sys_role_dept WHERE role_id = 6)");
    }

    // ----- helpers -----

    private static DataScope scope(String deptAlias, String userAlias, String allianceAlias, String projectAlias) {
        return new DataScope() {
            @Override
            public String deptAlias() { return deptAlias; }
            @Override
            public String userAlias() { return userAlias; }
            @Override
            public String allianceAlias() { return allianceAlias; }
            @Override
            public String projectAlias() { return projectAlias; }
            @Override
            public Class<DataScope> annotationType() { return DataScope.class; }
        };
    }

    private static FakeRole role(String code, Integer dataScope, Long id) {
        FakeRole role = new FakeRole();
        role.code = code;
        role.dataScope = dataScope;
        role.id = id;
        return role;
    }

    private static FakeUser user(Long deptId) {
        FakeUser user = new FakeUser();
        user.deptId = deptId;
        return user;
    }

    public static class FakeRoleMapper {
        private final List<FakeRole> roles;
        public FakeRoleMapper(List<FakeRole> roles) { this.roles = roles; }
        public List<FakeRole> selectRolesByUserId(Long userId) { return roles; }
    }

    public static class FakeUserMapper {
        private final FakeUser user;
        public FakeUserMapper(FakeUser user) { this.user = user; }
        public FakeUser selectById(Serializable id) { return user; }
    }

    public static class FakeRole {
        public Long id;
        public String code;
        public Integer dataScope;
        public Long getId() { return id; }
        public String getCode() { return code; }
        public Integer getDataScope() { return dataScope; }
    }

    public static class FakeUser {
        public Long deptId;
        public Long getDeptId() { return deptId; }
    }
}
