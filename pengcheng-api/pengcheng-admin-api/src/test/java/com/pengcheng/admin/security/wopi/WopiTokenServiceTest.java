package com.pengcheng.admin.security.wopi;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * WOPI token 单元测试：签发 → 校验 → 拒绝错签 / 过期 / 篡改。
 */
class WopiTokenServiceTest {

    private WopiTokenService service;

    @BeforeEach
    void setUp() {
        service = new WopiTokenService();
        ReflectionTestUtils.setField(service, "secret", "unit-test-secret-please-rotate");
    }

    @Test
    @DisplayName("签发的 token 可被同实例校验")
    void issueAndVerify() {
        String token = service.issue(123L, "user-7", true);
        WopiTokenPayload payload = service.verify(token);
        assertThat(payload.fileId()).isEqualTo(123L);
        assertThat(payload.userId()).isEqualTo("user-7");
        assertThat(payload.canWrite()).isTrue();
    }

    @Test
    @DisplayName("空 token 报 WOPI_TOKEN_MISSING")
    void missingToken() {
        assertThatThrownBy(() -> service.verify(null))
                .isInstanceOfSatisfying(WopiTokenException.class,
                        e -> assertThat(e.getCode()).isEqualTo("WOPI_TOKEN_MISSING"));
        assertThatThrownBy(() -> service.verify(""))
                .isInstanceOf(WopiTokenException.class);
    }

    @Test
    @DisplayName("缺签名段报 WOPI_TOKEN_MALFORMED")
    void malformed() {
        assertThatThrownBy(() -> service.verify("noDotSegment"))
                .isInstanceOfSatisfying(WopiTokenException.class,
                        e -> assertThat(e.getCode()).isEqualTo("WOPI_TOKEN_MALFORMED"));
    }

    @Test
    @DisplayName("篡改 payload 后签名校验失败")
    void tamperedPayload() {
        String token = service.issue(1L, "u", true);
        // 把 payload 段重写一下，签名段保留
        int dot = token.indexOf('.');
        String fakePayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                "999:hacker:1:99999999999".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String tampered = fakePayload + "." + token.substring(dot + 1);
        assertThatThrownBy(() -> service.verify(tampered))
                .isInstanceOfSatisfying(WopiTokenException.class,
                        e -> assertThat(e.getCode()).isEqualTo("WOPI_TOKEN_BAD_SIGNATURE"));
    }

    @Test
    @DisplayName("使用错误密钥的另一实例签的 token 校验失败")
    void wrongSecret() {
        WopiTokenService other = new WopiTokenService();
        ReflectionTestUtils.setField(other, "secret", "different-secret");
        String foreign = other.issue(10L, "u", true);
        assertThatThrownBy(() -> service.verify(foreign))
                .isInstanceOf(WopiTokenException.class)
                .extracting(e -> ((WopiTokenException) e).getCode())
                .isEqualTo("WOPI_TOKEN_BAD_SIGNATURE");
    }

    @Test
    @DisplayName("过期 token 报 WOPI_TOKEN_EXPIRED")
    void expired() {
        String token = service.issue(1L, "u", true, -1L); // 已过期
        assertThatThrownBy(() -> service.verify(token))
                .isInstanceOfSatisfying(WopiTokenException.class,
                        e -> assertThat(e.getCode()).isEqualTo("WOPI_TOKEN_EXPIRED"));
    }
}
