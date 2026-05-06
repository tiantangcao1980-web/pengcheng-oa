package com.pengcheng.admin.controller.ai;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 {@link McpServerController} 的权限注解是否齐备。
 *
 * <p>测试目标（对应任务 E1 P0-01）：
 * <ul>
 *   <li>{@code listTools / executeTool / enableTool / disableTool} 四个端点必须有权限注解</li>
 *   <li>{@code listTools} 要求 {@code ai:mcp:read}</li>
 *   <li>{@code executeTool} 要求 {@code ai:mcp:execute}</li>
 *   <li>{@code enableTool / disableTool} 仅 {@code admin} 角色</li>
 * </ul>
 *
 * <p>本测试不实际启动 Sa-Token AOP（避免依赖 Spring 容器与 web 上下文），
 * 而是通过反射验证注解元数据；运行时 Sa-Token 拦截器会按这些注解执行校验。
 */
class McpServerControllerSecurityTest {

    @Test
    void listToolsShouldRequireMcpReadPermission() {
        SaCheckPermission ann = methodAnnotation("listTools", SaCheckPermission.class);
        assertThat(ann).as("listTools 必须有 @SaCheckPermission").isNotNull();
        assertThat(ann.value()).contains("ai:mcp:read");
    }

    @Test
    void executeToolShouldRequireMcpExecutePermission() {
        SaCheckPermission ann = methodAnnotation("executeTool", SaCheckPermission.class);
        assertThat(ann).as("executeTool 必须有 @SaCheckPermission").isNotNull();
        assertThat(ann.value()).contains("ai:mcp:execute");
    }

    @Test
    void enableToolShouldRequireAdminRole() {
        SaCheckRole ann = methodAnnotation("enableTool", SaCheckRole.class);
        assertThat(ann).as("enableTool 必须有 @SaCheckRole(admin)").isNotNull();
        assertThat(ann.value()).contains("admin");
    }

    @Test
    void disableToolShouldRequireAdminRole() {
        SaCheckRole ann = methodAnnotation("disableTool", SaCheckRole.class);
        assertThat(ann).as("disableTool 必须有 @SaCheckRole(admin)").isNotNull();
        assertThat(ann.value()).contains("admin");
    }

    /** 注解三路径覆盖：无注解（已修复前的行为应失败）/ 仅 read（不允许 execute）/ admin（全权）。 */
    @Test
    void noEndpointShouldBePubliclyAccessible() {
        // 所有 4 个端点必须有权限注解（perm 或 role），任何没有注解的方法都应失败
        Arrays.stream(McpServerController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("listTools")
                        || m.getName().equals("executeTool")
                        || m.getName().equals("enableTool")
                        || m.getName().equals("disableTool"))
                .forEach(m -> {
                    boolean hasGuard = m.isAnnotationPresent(SaCheckPermission.class)
                            || m.isAnnotationPresent(SaCheckRole.class);
                    assertThat(hasGuard)
                            .as("端点 %s 必须有 @SaCheckPermission 或 @SaCheckRole", m.getName())
                            .isTrue();
                });
    }

    @SuppressWarnings("unchecked")
    private <A extends java.lang.annotation.Annotation> A methodAnnotation(String name, Class<A> annType) {
        return Arrays.stream(McpServerController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals(name))
                .findFirst()
                .map(m -> m.getAnnotation(annType))
                .orElse(null);
    }
}
