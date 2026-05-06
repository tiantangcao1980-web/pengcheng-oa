package com.pengcheng.admin.security.wopi;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WOPI 业务鉴权过滤器
 * <p>
 * 拦截所有 {@code /wopi/files/**}（不含 {@code /wopi/files/editor-url/**}）请求，
 * 必须携带合法的 {@code ?access_token=...} 才能访问。校验通过后将解析出的
 * {@link WopiTokenPayload} 放入 request attribute，供 Controller 取用。
 * <p>
 * 校验失败按 WOPI 协议返回 401（Unauthorized），并写入 JSON 错误体。
 * 因 SaTokenConfig 当前仍把 {@code /api/wopi/**} 排除在登录拦截外，本过滤器是 WOPI
 * 端点能否访问的唯一闸门，必须独立可信。
 */
@Slf4j
public class WopiAuthFilter extends OncePerRequestFilter {

    /**
     * 匹配 /wopi/files/{fileId} 与 /wopi/files/{fileId}/contents
     * （/wopi/files/editor-url/{fileId} 不在这里拦，由登录态 + Controller 自行校验。）
     */
    public static final Pattern PROTECTED_PATTERN = Pattern.compile(
            "^/(?:api/)?wopi/files/(\\d+)(?:/contents)?/?$"
    );

    private final WopiTokenService tokenService;
    private final ObjectMapper objectMapper;

    public WopiAuthFilter(WopiTokenService tokenService, ObjectMapper objectMapper) {
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        Matcher m = PROTECTED_PATTERN.matcher(path);
        if (!m.matches()) {
            filterChain.doFilter(request, response);
            return;
        }
        long pathFileId;
        try {
            pathFileId = Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            writeUnauthorized(response, "WOPI_FILE_ID_INVALID", "fileId 非法");
            return;
        }
        String token = request.getParameter("access_token");
        if (token == null || token.isBlank()) {
            writeUnauthorized(response, "WOPI_TOKEN_MISSING", "缺少 access_token");
            return;
        }
        WopiTokenPayload payload;
        try {
            payload = tokenService.verify(token);
        } catch (WopiTokenException e) {
            log.warn("[WOPI] token 校验失败 path={} code={} reason={}", path, e.getCode(), e.getMessage());
            writeUnauthorized(response, e.getCode(), e.getMessage());
            return;
        }
        if (payload.fileId() != pathFileId) {
            log.warn("[WOPI] token 与 URL fileId 不一致 token={} url={}", payload.fileId(), pathFileId);
            writeUnauthorized(response, "WOPI_FILE_ID_MISMATCH", "access_token 指向的文件与 URL 不一致");
            return;
        }
        // PUT/POST 写文件需要 canWrite=true
        String method = request.getMethod();
        if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))
                && !payload.canWrite()) {
            writeUnauthorized(response, "WOPI_TOKEN_READONLY", "当前 access_token 仅支持读访问");
            return;
        }
        request.setAttribute(WopiTokenService.ATTR_PAYLOAD, payload);
        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response, String code, String message) throws IOException {
        // WOPI 规范在鉴权失败时使用 401，符合 OnlyOffice 的预期
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    /**
     * 注册过滤器。Order 设得很高（早于 Sa-Token），确保即使整个 sa-token 配置变了 WOPI 也不裸露。
     */
    @Configuration
    @RequiredArgsConstructor
    public static class Registrar {

        private final WopiTokenService tokenService;
        private final ObjectMapper objectMapper;

        @Bean
        public FilterRegistrationBean<WopiAuthFilter> wopiAuthFilterRegistration() {
            FilterRegistrationBean<WopiAuthFilter> bean = new FilterRegistrationBean<>();
            bean.setFilter(new WopiAuthFilter(tokenService, objectMapper));
            bean.addUrlPatterns("/wopi/files/*", "/api/wopi/files/*");
            bean.setName("wopiAuthFilter");
            bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 50);
            return bean;
        }
    }
}
