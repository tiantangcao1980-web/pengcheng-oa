package com.pengcheng.admin.security;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.pengcheng.admin.controller.auth.AdminAuthController;
import com.pengcheng.admin.controller.auth.CryptoController;
import com.pengcheng.admin.controller.monitor.DashboardController;
import com.pengcheng.admin.controller.monitor.HeartbeatController;
import com.pengcheng.admin.controller.system.CalendarController;
import com.pengcheng.admin.controller.system.ChannelController;
import com.pengcheng.admin.controller.system.DocController;
import com.pengcheng.admin.controller.system.OrgInviteController;
import com.pengcheng.admin.controller.system.SmartTableController;
import com.pengcheng.admin.controller.system.SysConfigGroupController;
import com.pengcheng.admin.controller.system.TodoController;
import com.pengcheng.admin.controller.system.meeting.MeetingCalendarController;
import com.pengcheng.admin.controller.system.GlobalSearchController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 回归测试：验证 13 个之前零权限的 Controller 现在每个写操作都挂上了 @SaCheckPermission。
 *
 * <p>原则：
 * <ul>
 *   <li>POST/PUT/DELETE 端点必须有 {@link SaCheckPermission} 显式声明（accept 类邀请等特殊端点白名单除外）。</li>
 *   <li>读端点：要么类级 @SaCheckLogin 覆盖、要么端点上有 @SaCheckPermission。</li>
 * </ul>
 */
class SaCheckPermissionRegressionTest {

    private static final List<Class<?>> CONTROLLERS = List.of(
            CryptoController.class,
            SmartTableController.class,
            DocController.class,
            CalendarController.class,
            TodoController.class,
            ChannelController.class,
            SysConfigGroupController.class,
            MeetingCalendarController.class,
            HeartbeatController.class,
            DashboardController.class,
            OrgInviteController.class,
            AdminAuthController.class,
            GlobalSearchController.class
            // WechatMpAuthController 受 @ConditionalOnProperty 保护，未启用时不会装配，
            // 类元数据本身存在，但其 GET 端点已加 @SaCheckLogin（不计写端点），故仅靠 @SaCheckLogin 类级覆盖。
    );

    /** 这些写端点是登录态/匿名态业务白名单，不应强制 @SaCheckPermission。 */
    private static final List<String> WRITE_ENDPOINT_WHITELIST = List.of(
            // 登录前流程
            AdminAuthController.class.getName() + "#login",
            AdminAuthController.class.getName() + "#sendSmsCode",
            AdminAuthController.class.getName() + "#register",
            // 登录态自助操作（业务上属于自服务，不需要权限码）
            AdminAuthController.class.getName() + "#logout",
            AdminAuthController.class.getName() + "#updateProfile",
            AdminAuthController.class.getName() + "#updatePassword",
            // 受邀人接受邀请：尚未拥有任何权限码，但限流在 controller 内部强制执行
            OrgInviteController.class.getName() + "#accept"
    );

    @Test
    @DisplayName("所有 POST/PUT/DELETE 端点都必须显式 @SaCheckPermission（白名单除外）")
    void allWriteEndpointsHavePermissionAnnotation() {
        List<String> missing = new ArrayList<>();
        for (Class<?> ctrl : CONTROLLERS) {
            for (Method m : ctrl.getDeclaredMethods()) {
                if (!isWriteMapping(m)) continue;
                String key = ctrl.getName() + "#" + m.getName();
                if (WRITE_ENDPOINT_WHITELIST.contains(key)) continue;
                if (!m.isAnnotationPresent(SaCheckPermission.class)) {
                    missing.add(key);
                }
            }
        }
        assertTrue(missing.isEmpty(),
                "以下写端点缺失 @SaCheckPermission：\n  - " + String.join("\n  - ", missing));
    }

    @Test
    @DisplayName("CryptoController.decrypt 必须同时有 @SaCheckLogin 与 system:crypto:decrypt")
    void cryptoDecryptIsLockedDown() throws Exception {
        Method decrypt = CryptoController.class.getMethod("decrypt", CryptoController.DecryptRequest.class);
        assertTrue(decrypt.isAnnotationPresent(SaCheckLogin.class), "CryptoController.decrypt 必须 @SaCheckLogin");
        SaCheckPermission ann = decrypt.getAnnotation(SaCheckPermission.class);
        assertNotNull(ann, "CryptoController.decrypt 必须 @SaCheckPermission");
        assertArrayEquals(new String[]{"system:crypto:decrypt"}, ann.value());
    }

    @Test
    @DisplayName("OrgInviteController 三个管理端点的权限码已迁移到 system:org:invite:* 命名空间")
    void orgInvitePermissionCodesUseNewNamespace() throws Exception {
        assertCodeContains(OrgInviteController.class.getMethod("list", Integer.class),
                "system:org:invite:list");
        assertCodeContains(
                OrgInviteController.class.getMethod("create", OrgInviteController.CreateInviteRequest.class),
                "system:org:invite:create");
        assertCodeContains(OrgInviteController.class.getMethod("revoke", Long.class),
                "system:org:invite:revoke");
    }

    @Test
    @DisplayName("12 个之前零权限的 Controller 类至少有一个写端点声明了权限码")
    void coveredControllersHaveAtLeastOnePermissionCode() {
        // SaTokenConfig 的 /api/crypto/decrypt 加入登录拦截后，这个声明性自检确保未来回滚不会悄悄绕过。
        for (Class<?> ctrl : CONTROLLERS) {
            // AdminAuthController 的写操作都是登录态自助操作（在白名单），允许没有权限码
            // GlobalSearchController 全部为读端点，仅靠 @SaCheckLogin 类级覆盖
            if (ctrl == AdminAuthController.class || ctrl == GlobalSearchController.class) continue;
            boolean hasOne = false;
            for (Method m : ctrl.getDeclaredMethods()) {
                if (m.isAnnotationPresent(SaCheckPermission.class)) {
                    hasOne = true;
                    break;
                }
            }
            assertTrue(hasOne, ctrl.getSimpleName() + " 至少要有 1 个 @SaCheckPermission 端点");
        }
    }

    private static boolean isWriteMapping(Method m) {
        return m.isAnnotationPresent(PostMapping.class)
                || m.isAnnotationPresent(PutMapping.class)
                || m.isAnnotationPresent(DeleteMapping.class);
    }

    private static void assertCodeContains(Method m, String code) {
        SaCheckPermission ann = m.getAnnotation(SaCheckPermission.class);
        assertNotNull(ann, m + " 缺失 @SaCheckPermission");
        boolean match = false;
        for (String v : ann.value()) {
            if (v.equals(code)) {
                match = true;
                break;
            }
        }
        assertTrue(match, m + " 期望权限码 " + code + "，实际：" + String.join(",", ann.value()));
    }
}
