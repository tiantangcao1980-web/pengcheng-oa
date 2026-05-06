package com.pengcheng.common.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.pengcheng.common.result.Result;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 全局异常处理器单元测试。覆盖：
 * <ul>
 *   <li>BusinessException → code/message 透传</li>
 *   <li>NotLoginException → 401</li>
 *   <li>NotPermissionException → 403</li>
 *   <li>NotRoleException → 403</li>
 *   <li>MethodArgumentNotValid / ConstraintViolation → 400 + 字段错误信息</li>
 *   <li>RuntimeException / IllegalArgumentException / 兜底 Exception → 各自归类码</li>
 * </ul>
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleBusinessException_returnsCodeAndMessage() {
        BusinessException ex = new BusinessException(40010, "邀请码无效");
        Result<Void> result = handler.handleBusinessException(ex);
        assertEquals(40010, result.getCode());
        assertEquals("邀请码无效", result.getMessage());
    }

    @Test
    void handleIllegalState_returns400() {
        Result<Void> result = handler.handleIllegalStateException(new IllegalStateException("state"));
        assertEquals(BizErrorCode.BAD_REQUEST.getCode(), result.getCode());
        assertEquals("state", result.getMessage());
    }

    @Test
    void handleNotLogin_returns401() {
        Result<Void> result = handler.handleNotLoginException(new NotLoginException("not_login", "abc", "kicked-out"));
        assertEquals(BizErrorCode.UNAUTHORIZED.getCode(), result.getCode());
    }

    @Test
    void handleNotPermission_returns403() {
        Result<Void> result = handler.handleNotPermissionException(new NotPermissionException("system:doc:create"));
        assertEquals(BizErrorCode.FORBIDDEN.getCode(), result.getCode());
    }

    @Test
    void handleNotRole_returns403() {
        Result<Void> result = handler.handleNotRoleException(new NotRoleException("admin"));
        assertEquals(BizErrorCode.FORBIDDEN.getCode(), result.getCode());
    }

    @Test
    void handleMethodArgumentNotValid_returnsFieldErrorMessage() throws Exception {
        BeanPropertyBindingResult br = new BeanPropertyBindingResult(new Object(), "form");
        br.addError(new FieldError("form", "phone", "请输入正确的手机号"));
        Method method = SampleTarget.class.getDeclaredMethod("noop");
        org.springframework.core.MethodParameter mp = new org.springframework.core.MethodParameter(method, -1);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(mp, br);
        Result<Void> result = handler.handleValidException(ex);
        assertEquals(BizErrorCode.BAD_REQUEST.getCode(), result.getCode());
        assertEquals("请输入正确的手机号", result.getMessage());
    }

    @Test
    void handleConstraintViolation_joinsMessages() {
        Validator v = Validation.buildDefaultValidatorFactory().getValidator();
        Set<ConstraintViolation<SampleForm>> violations = v.validate(new SampleForm());
        assertFalse(violations.isEmpty());
        Result<Void> result = handler.handleConstraintViolationException(new ConstraintViolationException(violations));
        assertEquals(BizErrorCode.BAD_REQUEST.getCode(), result.getCode());
        assertNotNull(result.getMessage());
        assertFalse(result.getMessage().isBlank());
    }

    @Test
    void handleRuntime_returnsBusinessError() {
        Result<Void> result = handler.handleRuntimeException(new RuntimeException("boom"));
        assertEquals(BizErrorCode.BUSINESS_ERROR.getCode(), result.getCode());
        assertEquals("boom", result.getMessage());
    }

    @Test
    void handleIllegalArgument_returns400() {
        Result<Void> result = handler.handleIllegalArgumentException(new IllegalArgumentException("bad arg"));
        assertEquals(BizErrorCode.BAD_REQUEST.getCode(), result.getCode());
    }

    @Test
    void handleGeneric_returns500() {
        Result<Void> result = handler.handleException(new Exception("kaboom"));
        assertEquals(BizErrorCode.INTERNAL_ERROR.getCode(), result.getCode());
    }

    static class SampleTarget {
        void noop() {}
    }

    static class SampleForm {
        @NotNull
        @NotBlank(message = "用户名必填")
        public String username;
    }
}
