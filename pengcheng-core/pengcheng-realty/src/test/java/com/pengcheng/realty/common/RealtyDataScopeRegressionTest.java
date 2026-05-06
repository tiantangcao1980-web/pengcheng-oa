package com.pengcheng.realty.common;

import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.realty.customer.mapper.CustomerDealMapper;
import com.pengcheng.realty.customer.mapper.CustomerVisitMapper;
import com.pengcheng.realty.project.mapper.ProjectCommissionRuleMapper;
import com.pengcheng.realty.project.mapper.ProjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 销售域 4 Mapper @DataScope 注解回归测试。
 *
 * <p>验证 B2-1 任务挂注解的方法（按 3 路径覆盖）：
 * <ul>
 *   <li>路径 1：方法名包含 "WithScope" 的查询方法都必须挂 @DataScope；</li>
 *   <li>路径 2：projectAlias 不能为空（销售域至少要按项目维度过滤）；</li>
 *   <li>路径 3：写操作方法（insert/update/deleteById）不挂注解。</li>
 * </ul>
 */
@DisplayName("销售域 @DataScope 回归")
class RealtyDataScopeRegressionTest {

    @Test
    @DisplayName("ProjectMapper 查询方法挂注解、写方法不挂")
    void projectMapper() {
        assertWithScopeMethodsAnnotated(ProjectMapper.class);
        assertProjectAliasPresent(ProjectMapper.class);
        assertWriteMethodsNotAnnotated(ProjectMapper.class);
    }

    @Test
    @DisplayName("ProjectCommissionRuleMapper 查询方法挂注解、写方法不挂")
    void projectCommissionRuleMapper() {
        assertWithScopeMethodsAnnotated(ProjectCommissionRuleMapper.class);
        assertProjectAliasPresent(ProjectCommissionRuleMapper.class);
        assertWriteMethodsNotAnnotated(ProjectCommissionRuleMapper.class);
    }

    @Test
    @DisplayName("CustomerVisitMapper 查询方法挂注解、写方法不挂")
    void customerVisitMapper() {
        assertWithScopeMethodsAnnotated(CustomerVisitMapper.class);
        assertProjectAliasPresent(CustomerVisitMapper.class);
        assertWriteMethodsNotAnnotated(CustomerVisitMapper.class);
    }

    @Test
    @DisplayName("CustomerDealMapper 查询方法挂注解、写方法不挂")
    void customerDealMapper() {
        assertWithScopeMethodsAnnotated(CustomerDealMapper.class);
        assertProjectAliasPresent(CustomerDealMapper.class);
        assertWriteMethodsNotAnnotated(CustomerDealMapper.class);
    }

    // -------- helpers --------

    private void assertWithScopeMethodsAnnotated(Class<?> mapperClass) {
        boolean foundAny = false;
        for (Method m : mapperClass.getDeclaredMethods()) {
            if (m.getName().endsWith("WithScope")) {
                foundAny = true;
                assertThat(m.isAnnotationPresent(DataScope.class))
                        .as("%s.%s 应挂 @DataScope", mapperClass.getSimpleName(), m.getName())
                        .isTrue();
            }
        }
        assertThat(foundAny)
                .as("%s 应至少声明一个 WithScope 查询方法", mapperClass.getSimpleName())
                .isTrue();
    }

    private void assertProjectAliasPresent(Class<?> mapperClass) {
        for (Method m : mapperClass.getDeclaredMethods()) {
            if (m.getName().endsWith("WithScope") && m.isAnnotationPresent(DataScope.class)) {
                DataScope ds = m.getAnnotation(DataScope.class);
                assertThat(ds.projectAlias())
                        .as("%s.%s 必须声明 projectAlias", mapperClass.getSimpleName(), m.getName())
                        .isNotBlank();
            }
        }
    }

    private void assertWriteMethodsNotAnnotated(Class<?> mapperClass) {
        // Mapper 接口直接声明的方法（不含 BaseMapper 默认方法）。BaseMapper 的 insert/updateById
        // 是默认实现，不在 declared 列表中 — 我们只关心 mapper 自身声明的写方法。
        for (Method m : mapperClass.getDeclaredMethods()) {
            String name = m.getName();
            if (name.startsWith("insert") || name.startsWith("update") || name.startsWith("delete") || name.startsWith("save")) {
                assertThat(m.isAnnotationPresent(DataScope.class))
                        .as("%s.%s 写操作不应挂 @DataScope", mapperClass.getSimpleName(), name)
                        .isFalse();
            }
        }
    }
}
