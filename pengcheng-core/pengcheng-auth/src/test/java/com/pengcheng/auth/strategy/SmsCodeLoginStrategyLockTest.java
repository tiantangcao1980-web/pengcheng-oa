package com.pengcheng.auth.strategy;

import com.pengcheng.auth.LoginHelper;
import com.pengcheng.auth.LoginRequest;
import com.pengcheng.auth.enums.ClientType;
import com.pengcheng.common.exception.BusinessException;
import com.pengcheng.system.service.SysUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 验证 SmsCodeLoginStrategy 失败计数与锁定逻辑：
 * <ul>
 *   <li>首次失败：建立 10 分钟滑动窗口，提示「还剩 X 次机会」。</li>
 *   <li>第 5 次失败：提示账号已锁定，TTL 拉长到 30 分钟。</li>
 *   <li>已锁定状态：直接拒绝，不再走验证码比对逻辑。</li>
 * </ul>
 */
class SmsCodeLoginStrategyLockTest {

    private SysUserService userService;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private LoginHelper loginHelper;
    private SmsCodeLoginStrategy strategy;

    private static final String PHONE = "13800138000";
    private static final String FAIL_KEY = "login:sms:fail:" + PHONE;
    private static final String SMS_CODE_KEY = "sms:login:" + PHONE;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        userService = mock(SysUserService.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        loginHelper = mock(LoginHelper.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        strategy = new SmsCodeLoginStrategy(userService, redisTemplate, loginHelper);
    }

    private LoginRequest req(String code) {
        LoginRequest r = new LoginRequest();
        r.setPhone(PHONE);
        r.setSmsCode(code);
        r.setClientType(ClientType.APP);
        return r;
    }

    @Test
    void firstFailure_setsTenMinuteWindow_andCountsRemaining() {
        // 当前失败计数为 null，验证码不匹配
        when(valueOps.get(FAIL_KEY)).thenReturn(null);
        when(valueOps.get(SMS_CODE_KEY)).thenReturn("000000");
        when(valueOps.increment(FAIL_KEY)).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class, () -> strategy.login(req("999999")));
        assertTrue(ex.getMessage().contains("还剩"));

        // 滑动窗口设为 10 分钟
        verify(redisTemplate).expire(FAIL_KEY, SmsCodeLoginStrategy.FAIL_WINDOW_MINUTES, TimeUnit.MINUTES);
    }

    @Test
    void fifthFailure_locksAccountWithThirtyMinuteTtl() {
        when(valueOps.get(FAIL_KEY)).thenReturn(null);
        when(valueOps.get(SMS_CODE_KEY)).thenReturn("000000");
        when(valueOps.increment(FAIL_KEY)).thenReturn((long) SmsCodeLoginStrategy.MAX_FAILS);

        BusinessException ex = assertThrows(BusinessException.class, () -> strategy.login(req("999999")));
        assertTrue(ex.getMessage().contains("锁定"));

        ArgumentCaptor<Long> ttlCaptor = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<TimeUnit> unitCaptor = ArgumentCaptor.forClass(TimeUnit.class);
        verify(redisTemplate, atLeast(1)).expire(eq(FAIL_KEY), ttlCaptor.capture(), unitCaptor.capture());
        // 至少有一次设置成 30 分钟（锁定 TTL）
        assertTrue(ttlCaptor.getAllValues().contains(SmsCodeLoginStrategy.LOCK_MINUTES));
    }

    @Test
    void alreadyLocked_rejectsBeforeCheckingCode() {
        when(valueOps.get(FAIL_KEY)).thenReturn(String.valueOf(SmsCodeLoginStrategy.MAX_FAILS));
        when(redisTemplate.getExpire(FAIL_KEY, TimeUnit.MINUTES)).thenReturn(15L);

        BusinessException ex = assertThrows(BusinessException.class, () -> strategy.login(req("123456")));
        assertTrue(ex.getMessage().contains("锁定"));
        // 已锁定时不应去读短信验证码键
        verify(valueOps, never()).get(SMS_CODE_KEY);
    }

    @Test
    void invalidPhone_rejectedBeforeRedis() {
        LoginRequest r = req("123456");
        r.setPhone("not-a-phone");
        BusinessException ex = assertThrows(BusinessException.class, () -> strategy.login(r));
        assertTrue(ex.getMessage().contains("手机号"));
        verifyNoInteractions(valueOps);
    }

    @Test
    void blankSmsCode_rejected() {
        LoginRequest r = req("");
        BusinessException ex = assertThrows(BusinessException.class, () -> strategy.login(r));
        assertTrue(ex.getMessage().contains("验证码"));
    }
}
