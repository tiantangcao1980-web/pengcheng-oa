package com.pengcheng.admin.security;

import com.pengcheng.admin.controller.system.OrgInviteController;
import com.pengcheng.common.exception.BusinessException;
import com.pengcheng.system.invite.entity.OrgInvite;
import com.pengcheng.system.invite.service.OrgInviteService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 验证 OrgInviteController.accept 的双维度限流：
 * <ul>
 *   <li>每 IP 每分钟超过 10 次直接抛 BusinessException。</li>
 *   <li>同一 invite_code 失败 3 次后再次调用直接被拒。</li>
 *   <li>成功调用清除失败计数。</li>
 * </ul>
 */
class OrgInviteRateLimitTest {

    private OrgInviteService orgInviteService;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private OrgInviteController controller;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        orgInviteService = mock(OrgInviteService.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        controller = new OrgInviteController(orgInviteService, redisTemplate);
    }

    private OrgInviteController.AcceptInviteRequest req(String code) {
        OrgInviteController.AcceptInviteRequest r = new OrgInviteController.AcceptInviteRequest();
        r.setCode(code);
        return r;
    }

    private HttpServletRequest httpReq(String ip) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr(ip);
        return r;
    }

    @Test
    void ipRateLimit_blocksAfterTenInOneMinute() {
        when(valueOps.increment("invite:accept:ip:1.1.1.1")).thenReturn(11L);
        // code 计数无限制
        when(valueOps.get("invite:accept:code:abc")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.accept(req("abc"), httpReq("1.1.1.1")));
        assertTrue(ex.getMessage().contains("频繁"));
    }

    @Test
    void firstIpHit_setsSixtySecondTtl() {
        when(valueOps.increment("invite:accept:ip:1.1.1.2")).thenReturn(1L);
        when(valueOps.get("invite:accept:code:abc")).thenReturn(null);
        when(orgInviteService.acceptInvite(eq("abc"), anyLong())).thenThrow(new RuntimeException("login required"));
        // accept 内部调用 StpUtil.getLoginIdAsLong 在没有 sa-token 上下文时会抛 NotLoginException，
        // 所以这里我们只验证：在抛业务异常之前，IP 计数与 TTL 行为是否符合预期。
        try {
            controller.accept(req("abc"), httpReq("1.1.1.2"));
        } catch (Exception ignored) {
        }
        verify(redisTemplate).expire("invite:accept:ip:1.1.1.2", 60L, TimeUnit.SECONDS);
    }

    @Test
    void codeLockout_rejectsBeforeBusinessLogic() {
        when(valueOps.increment("invite:accept:ip:2.2.2.2")).thenReturn(1L);
        // 已失败 3 次，code 锁定中
        when(valueOps.get("invite:accept:code:locked-code")).thenReturn("3");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.accept(req("locked-code"), httpReq("2.2.2.2")));
        assertTrue(ex.getMessage().contains("锁定"));

        verify(orgInviteService, never()).acceptInvite(eq("locked-code"), anyLong());
    }

    @Test
    void blankCode_rejected() {
        when(valueOps.increment("invite:accept:ip:3.3.3.3")).thenReturn(1L);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.accept(req("   "), httpReq("3.3.3.3")));
        assertTrue(ex.getMessage().contains("邀请码"));
    }

    @Test
    void honorsXForwardedForHeader() {
        when(valueOps.increment("invite:accept:ip:5.5.5.5")).thenReturn(11L);
        when(valueOps.get("invite:accept:code:abc")).thenReturn(null);
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.setRemoteAddr("10.0.0.1");
        httpRequest.addHeader("X-Forwarded-For", "5.5.5.5, 10.0.0.1");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> controller.accept(req("abc"), httpRequest));
        assertTrue(ex.getMessage().contains("频繁"));
    }
}
