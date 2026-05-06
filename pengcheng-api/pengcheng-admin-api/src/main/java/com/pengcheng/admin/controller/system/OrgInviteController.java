package com.pengcheng.admin.controller.system;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.pengcheng.common.exception.BusinessException;
import com.pengcheng.common.result.Result;
import com.pengcheng.system.annotation.Log;
import com.pengcheng.system.annotation.RepeatSubmit;
import com.pengcheng.system.annotation.Log.BusinessType;
import com.pengcheng.system.invite.entity.OrgInvite;
import com.pengcheng.system.invite.service.OrgInviteService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 组织邀请控制器
 *
 * <p>权限码：</p>
 * <ul>
 *   <li>{@code system:org:invite:list} 列表</li>
 *   <li>{@code system:org:invite:create} 创建</li>
 *   <li>{@code system:org:invite:revoke} 撤销</li>
 *   <li>{@code accept} 端点不要求权限码（受邀人尚未拥有任何权限），但增加 IP 与 invite_code 双维度限流，
 *       防御暴力枚举接管账号。</li>
 * </ul>
 *
 * <p>限流策略：</p>
 * <ul>
 *   <li>每 IP 每 60s 最多 10 次（key: {@code invite:accept:ip:<ip>}）。</li>
 *   <li>每 invite_code 失败 3 次锁定 30 分钟（key: {@code invite:accept:code:<code>}）。</li>
 * </ul>
 */
@RestController
@RequestMapping("/sys/org/invite")
@RequiredArgsConstructor
public class OrgInviteController {

    private final OrgInviteService orgInviteService;
    private final StringRedisTemplate redisTemplate;

    private static final String IP_LIMIT_KEY = "invite:accept:ip:";
    private static final String CODE_FAIL_KEY = "invite:accept:code:";
    private static final int IP_MAX_PER_MINUTE = 10;
    private static final int CODE_MAX_FAILS = 3;
    private static final long CODE_LOCK_MINUTES = 30;

    @GetMapping("/list")
    @SaCheckLogin
    @SaCheckPermission("system:org:invite:list")
    public Result<List<OrgInvite>> list(@RequestParam(required = false) Integer status) {
        return Result.ok(orgInviteService.listInvites(status));
    }

    @PostMapping
    @SaCheckLogin
    @SaCheckPermission("system:org:invite:create")
    @RepeatSubmit
    @Log(title = "组织邀请", businessType = BusinessType.INSERT)
    public Result<OrgInvite> create(@RequestBody CreateInviteRequest request) {
        return Result.ok(orgInviteService.createInvite(
                request.getEmail(),
                request.getPhone(),
                request.getRoleIds(),
                request.getDeptId(),
                request.getExpiresAt()
        ));
    }

    @PostMapping("/{id}/revoke")
    @SaCheckLogin
    @SaCheckPermission("system:org:invite:revoke")
    @Log(title = "组织邀请", businessType = BusinessType.UPDATE)
    public Result<Void> revoke(@PathVariable Long id) {
        orgInviteService.revokeInvite(id);
        return Result.ok();
    }

    /**
     * 接受邀请。该端点的鉴权特点是受邀人此时可能还没有任何业务权限，所以仅要求登录态。
     *
     * <p>本端点不能依赖 {@link RepeatSubmit}（同 token 的去重），因为攻击者每次都会换 invite_code，
     * 所以这里手工实现 IP + invite_code 双维度限流。</p>
     */
    @PostMapping("/accept")
    @SaCheckLogin
    @RepeatSubmit
    @Log(title = "组织邀请", businessType = BusinessType.UPDATE)
    public Result<OrgInvite> accept(@RequestBody AcceptInviteRequest request, HttpServletRequest httpRequest) {
        enforceIpRateLimit(httpRequest);
        enforceCodeRateLimit(request.getCode());
        try {
            OrgInvite invite = orgInviteService.acceptInvite(request.getCode(), StpUtil.getLoginIdAsLong());
            // 成功后清掉失败计数
            redisTemplate.delete(CODE_FAIL_KEY + safeCode(request.getCode()));
            return Result.ok(invite);
        } catch (RuntimeException ex) {
            incrementCodeFailures(request.getCode());
            throw ex;
        }
    }

    private void enforceIpRateLimit(HttpServletRequest request) {
        String ip = resolveClientIp(request);
        if (ip == null || ip.isBlank()) {
            return;
        }
        String key = IP_LIMIT_KEY + ip;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, 60, TimeUnit.SECONDS);
        }
        if (count != null && count > IP_MAX_PER_MINUTE) {
            throw new BusinessException("操作过于频繁，请稍后再试");
        }
    }

    private void enforceCodeRateLimit(String rawCode) {
        String code = safeCode(rawCode);
        if (code == null) {
            throw new BusinessException("邀请码不能为空");
        }
        String key = CODE_FAIL_KEY + code;
        String failed = redisTemplate.opsForValue().get(key);
        if (failed != null && Integer.parseInt(failed) >= CODE_MAX_FAILS) {
            throw new BusinessException("该邀请码已临时锁定，请稍后再试");
        }
    }

    private void incrementCodeFailures(String rawCode) {
        String code = safeCode(rawCode);
        if (code == null) return;
        String key = CODE_FAIL_KEY + code;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, CODE_LOCK_MINUTES, TimeUnit.MINUTES);
        }
    }

    private static String safeCode(String code) {
        if (code == null) return null;
        String trimmed = code.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 解析客户端 IP，兼容 nginx 反向代理。
     */
    private static String resolveClientIp(HttpServletRequest request) {
        String[] headers = {"X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP"};
        for (String name : headers) {
            String value = request.getHeader(name);
            if (value != null && !value.isBlank() && !"unknown".equalsIgnoreCase(value)) {
                int comma = value.indexOf(',');
                return (comma > 0 ? value.substring(0, comma) : value).trim();
            }
        }
        return request.getRemoteAddr();
    }

    @Data
    public static class CreateInviteRequest {
        private String email;
        private String phone;
        private List<Long> roleIds;
        private Long deptId;
        private LocalDateTime expiresAt;
    }

    @Data
    public static class AcceptInviteRequest {
        private String code;
    }
}
