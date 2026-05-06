package com.pengcheng.admin.security.wopi;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WOPI 鉴权过滤器测试。
 * <p>
 * 覆盖：
 * <ul>
 *   <li>无 token → 401 + WOPI_TOKEN_MISSING</li>
 *   <li>token 错误 → 401 + WOPI_TOKEN_BAD_SIGNATURE</li>
 *   <li>token 正确 → 放行 + payload 注入 attribute</li>
 *   <li>token fileId 与 URL 不一致 → 401 + WOPI_FILE_ID_MISMATCH（跨用户/跨文件越权）</li>
 *   <li>token canWrite=false 走 POST → 401 + WOPI_TOKEN_READONLY</li>
 *   <li>非 /wopi 路径 → 直接放行</li>
 * </ul>
 */
class WopiAuthFilterTest {

    private WopiTokenService tokenService;
    private WopiAuthFilter filter;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        tokenService = new WopiTokenService();
        ReflectionTestUtils.setField(tokenService, "secret", "test-secret");
        filter = new WopiAuthFilter(tokenService, objectMapper);
    }

    @Test
    @DisplayName("无 access_token → 401")
    void noToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/wopi/files/1");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(401);
        assertThat(resp.getContentAsString()).contains("WOPI_TOKEN_MISSING");
    }

    @Test
    @DisplayName("错误签名 token → 401")
    void badToken() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/wopi/files/1");
        req.setParameter("access_token", "garbage.value");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("正确 token → 放行 + payload 注入 request attribute")
    void goodTokenPasses() throws Exception {
        String token = tokenService.issue(42L, "user-1", true);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/wopi/files/42");
        req.setParameter("access_token", token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(200);
        Object attr = req.getAttribute(WopiTokenService.ATTR_PAYLOAD);
        assertThat(attr).isInstanceOf(WopiTokenPayload.class);
        WopiTokenPayload payload = (WopiTokenPayload) attr;
        assertThat(payload.fileId()).isEqualTo(42L);
        assertThat(payload.userId()).isEqualTo("user-1");
    }

    @Test
    @DisplayName("跨用户越权：token 指向 fileId=10，但 URL 访问 fileId=20 → 401")
    void crossFileIdRejected() throws Exception {
        String token = tokenService.issue(10L, "u", true);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/wopi/files/20");
        req.setParameter("access_token", token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(401);
        assertThat(resp.getContentAsString()).contains("WOPI_FILE_ID_MISMATCH");
    }

    @Test
    @DisplayName("/contents 路径同样会被拦截校验")
    void contentsPathChecked() throws Exception {
        String token = tokenService.issue(7L, "u", true);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/wopi/files/7/contents");
        req.setParameter("access_token", token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("只读 token POST 写入 → 401 WOPI_TOKEN_READONLY")
    void readOnlyTokenCannotWrite() throws Exception {
        String token = tokenService.issue(7L, "u", false);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/wopi/files/7/contents");
        req.setParameter("access_token", token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(401);
        assertThat(resp.getContentAsString()).contains("WOPI_TOKEN_READONLY");
    }

    @Test
    @DisplayName("非 /wopi 路径直接放行不校验 token")
    void nonWopiPathPasses() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/sys/user/1");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("editor-url 不被本过滤器拦（由 sa-token 登录态保护）")
    void editorUrlNotIntercepted() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/wopi/files/editor-url/42");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        // 不返回 401，因为 PROTECTED_PATTERN 不会匹配 editor-url
        assertThat(resp.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("/api 前缀路径同样被拦截")
    void apiPrefixIntercepted() throws Exception {
        String token = tokenService.issue(99L, "u", true);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/wopi/files/99");
        req.setParameter("access_token", token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, resp, chain);
        assertThat(resp.getStatus()).isEqualTo(200);
    }
}
