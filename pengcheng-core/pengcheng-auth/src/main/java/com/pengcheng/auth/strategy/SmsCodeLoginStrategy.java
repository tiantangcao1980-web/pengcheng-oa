package com.pengcheng.auth.strategy;

import cn.hutool.crypto.digest.BCrypt;
import com.pengcheng.auth.LoginHelper;
import com.pengcheng.auth.LoginRequest;
import com.pengcheng.auth.LoginResult;
import com.pengcheng.auth.LoginStrategy;
import com.pengcheng.auth.enums.ClientType;
import com.pengcheng.auth.enums.LoginType;
import com.pengcheng.common.exception.BusinessException;
import com.pengcheng.system.entity.SysUser;
import com.pengcheng.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * 手机验证码登录策略（App端）
 *
 * <p>手机号+短信验证码，未注册自动注册。安全策略：</p>
 * <ul>
 *   <li>每个手机号在 10 分钟滑动窗口内连续失败 ≥ {@value #MAX_FAILS} 次后，
 *       将被锁定 {@value #LOCK_MINUTES} 分钟（计数键 {@code login:sms:fail:<phone>}）。</li>
 *   <li>验证码本身的发送频率由 {@code AdminAuthController.sendSmsCode} 限速。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsCodeLoginStrategy implements LoginStrategy {

    private static final SecureRandom PASSWORD_RANDOM = new SecureRandom();

    private final SysUserService userService;
    private final StringRedisTemplate redisTemplate;
    private final LoginHelper loginHelper;

    private static final String SMS_CODE_KEY = "sms:login:";
    static final String FAIL_KEY = "login:sms:fail:";
    static final int MAX_FAILS = 5;
    static final long FAIL_WINDOW_MINUTES = 10;
    static final long LOCK_MINUTES = 30;

    @Override
    public LoginType getType() {
        return LoginType.SMS;
    }

    @Override
    public ClientType[] supportedClients() {
        return new ClientType[]{ClientType.APP, ClientType.WEB};
    }

    @Override
    public LoginResult login(LoginRequest request) {
        String phone = request.getPhone();
        String smsCode = request.getSmsCode();

        if (phone == null || !phone.matches("^1[3-9]\\d{9}$")) {
            throw new BusinessException("请输入正确的手机号");
        }
        if (smsCode == null || smsCode.isEmpty()) {
            throw new BusinessException("请输入验证码");
        }

        checkFailLock(phone);

        // 校验验证码
        String cacheCode = redisTemplate.opsForValue().get(SMS_CODE_KEY + phone);
        if (cacheCode == null || !cacheCode.equals(smsCode)) {
            int fails = recordFail(phone);
            if (fails >= MAX_FAILS) {
                throw new BusinessException("验证码连续错误，账号已锁定，请 " + LOCK_MINUTES + " 分钟后重试");
            }
            int remaining = MAX_FAILS - fails;
            throw new BusinessException("验证码错误或已过期，还剩 " + remaining + " 次机会");
        }
        redisTemplate.delete(SMS_CODE_KEY + phone);
        // 校验成功后清空失败计数
        redisTemplate.delete(FAIL_KEY + phone);

        // 查找用户，不存在则自动注册
        SysUser user = userService.lambdaQuery()
                .eq(SysUser::getPhone, phone)
                .one();
        if (user == null) {
            String userType = request.getClientType() == ClientType.APP ? "app" : "pc";
            user = autoRegister(phone, userType);
        }

        if (user.getStatus() != 1) {
            throw new BusinessException("用户已被禁用");
        }

        return loginHelper.doLogin(user);
    }

    /**
     * 失败计数已达阈值时直接拒绝。
     */
    private void checkFailLock(String phone) {
        String key = FAIL_KEY + phone;
        String failedStr = redisTemplate.opsForValue().get(key);
        if (failedStr == null) return;
        int failed = Integer.parseInt(failedStr);
        if (failed >= MAX_FAILS) {
            Long ttl = redisTemplate.getExpire(key, TimeUnit.MINUTES);
            String suffix = (ttl == null || ttl < 0) ? "" : "，请 " + ttl + " 分钟后重试";
            throw new BusinessException("验证码错误次数过多，账号已锁定" + suffix);
        }
    }

    /**
     * 累加失败计数；首次失败建立 10 分钟滑动窗口；达到阈值后将 TTL 拉长到 30 分钟锁定期。
     */
    private int recordFail(String phone) {
        String key = FAIL_KEY + phone;
        Long count = redisTemplate.opsForValue().increment(key);
        int failed = count == null ? 1 : count.intValue();
        if (failed == 1) {
            redisTemplate.expire(key, FAIL_WINDOW_MINUTES, TimeUnit.MINUTES);
        }
        if (failed >= MAX_FAILS) {
            redisTemplate.expire(key, LOCK_MINUTES, TimeUnit.MINUTES);
            log.warn("[SmsCodeLogin] 手机号 {} 因连续失败 {} 次被锁定 {} 分钟", phone, failed, LOCK_MINUTES);
        }
        return failed;
    }

    private SysUser autoRegister(String phone, String userType) {
        SysUser user = new SysUser();
        user.setUsername(phone);
        user.setPhone(phone);
        user.setNickname("用户" + phone.substring(7));
        user.setPassword(hashRandomPassword());
        user.setStatus(1);
        user.setGender(0);
        user.setUserType(userType);
        userService.save(user);
        log.info("手机号登录自动注册: phone={}, userType={}", phone, userType);
        return user;
    }

    private String hashRandomPassword() {
        byte[] rawPassword = new byte[24];
        PASSWORD_RANDOM.nextBytes(rawPassword);
        return BCrypt.hashpw(Base64.getUrlEncoder().withoutPadding().encodeToString(rawPassword));
    }
}
