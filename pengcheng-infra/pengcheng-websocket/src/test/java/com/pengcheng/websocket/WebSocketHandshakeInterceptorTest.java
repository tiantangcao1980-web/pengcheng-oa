package com.pengcheng.websocket;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Track K - {@link WebSocketHandshakeInterceptor} 单元测试。
 * <p>
 * 覆盖鉴权链路：
 * <ul>
 *     <li>ticket 模式成功 → 消费 ticket 并写入 attributes(userId, authMode=ticket)</li>
 *     <li>ticket 显式失败 → 直接拒绝握手（不回退 token，避免重放攻击）</li>
 *     <li>无 ticket 也无 token → 拒绝握手，attributes 不写 userId</li>
 *     <li>ticket 错误格式（短串）但 store 返回 null → 拒绝握手</li>
 *     <li>WsTicketStore 未注入时（旧灰度路径）无 ticket 无 token → 拒绝握手</li>
 * </ul>
 * <p>
 * 注意：旧 token 兼容分支调用 {@code StpUtil.getLoginIdByToken}（静态方法）。
 * 项目未引入 mockito-inline，无法 mock 静态方法，因此这里仅验证拒绝/异常兜底
 * 行为，不验证 token 鉴权成功的正面用例（已有
 * {@code MessageWebSocketHandlerIntegrationTest} 通过自定义 HandshakeInterceptor
 * 覆盖了 token 路径的端到端验证）。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("WebSocketHandshakeInterceptor")
class WebSocketHandshakeInterceptorTest {

    @Mock
    private WsTicketStore ticketStore;

    @Mock
    private ServletServerHttpRequest servletRequest;

    @Mock
    private HttpServletRequest httpServletRequest;

    @Mock
    private ServerHttpResponse response;

    @Mock
    private WebSocketHandler wsHandler;

    private Map<String, Object> attributes;

    private WebSocketHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        attributes = new HashMap<>();
        interceptor = new WebSocketHandshakeInterceptor(ticketStore);
        // 多数测试需要 servletRequest.getServletRequest() → httpServletRequest 的桥接，
        // 但 nonServletRequest 测试用不到，所以用 lenient 避免 strict mode 误报。
        lenient().when(servletRequest.getServletRequest()).thenReturn(httpServletRequest);
    }

    @Test
    @DisplayName("ticket 模式：消费成功应写入 attributes(userId, authMode=ticket) 并放行")
    void beforeHandshake_ticketSuccess_shouldPutUserIdAndPass() {
        String ticket = "abcdefghijklmnopqrstuvwxyz012345"; // 32 字符
        when(httpServletRequest.getParameter("ticket")).thenReturn(ticket);
        when(ticketStore.consume(ticket)).thenReturn(456L);

        boolean ok = interceptor.beforeHandshake(servletRequest, response, wsHandler, attributes);

        assertThat(ok).isTrue();
        assertThat(attributes).containsEntry("userId", 456L);
        assertThat(attributes).containsEntry("authMode", "ticket");
        verify(ticketStore, times(1)).consume(ticket);
    }

    @Test
    @DisplayName("ticket 显式失败：不应回退 token 兼容分支，直接拒绝握手")
    void beforeHandshake_ticketInvalid_shouldRejectWithoutTokenFallback() {
        String ticket = "invalidTicketAAAAAAAAAAAAAAAAAAAA"; // 32 字符，但 store 返回 null
        when(httpServletRequest.getParameter("ticket")).thenReturn(ticket);
        when(ticketStore.consume(ticket)).thenReturn(null);

        boolean ok = interceptor.beforeHandshake(servletRequest, response, wsHandler, attributes);

        assertThat(ok).isFalse();
        assertThat(attributes).doesNotContainKey("userId");
        // 安全约束：ticket 显式失败时禁止再读取 token（避免攻击者拿无效 ticket+长期 token 重放）
        verify(httpServletRequest, never()).getParameter("token");
    }

    @Test
    @DisplayName("无 ticket 也无 token：应拒绝握手，attributes 不写 userId")
    void beforeHandshake_noTicketNoToken_shouldReject() {
        when(httpServletRequest.getParameter("ticket")).thenReturn(null);
        when(httpServletRequest.getParameter("token")).thenReturn(null);

        boolean ok = interceptor.beforeHandshake(servletRequest, response, wsHandler, attributes);

        assertThat(ok).isFalse();
        assertThat(attributes).doesNotContainKey("userId");
        // 没有 ticket 时不应该调用 store.consume
        verify(ticketStore, never()).consume(anyString());
    }

    @Test
    @DisplayName("ticket 为空字符串：应回退到 token 分支（视同未提供 ticket），无 token 时拒绝")
    void beforeHandshake_ticketEmpty_shouldFallthroughToTokenBranchAndReject() {
        when(httpServletRequest.getParameter("ticket")).thenReturn("");
        when(httpServletRequest.getParameter("token")).thenReturn(null);

        boolean ok = interceptor.beforeHandshake(servletRequest, response, wsHandler, attributes);

        assertThat(ok).isFalse();
        assertThat(attributes).doesNotContainKey("userId");
        // 空字符串 ticket 走 token 分支，不调 store.consume
        verify(ticketStore, never()).consume(anyString());
    }

    @Test
    @DisplayName("ticket 错误格式（短串）：store.consume 返回 null 时应拒绝握手")
    void beforeHandshake_ticketTooShort_shouldReject() {
        String ticket = "tooshort";
        when(httpServletRequest.getParameter("ticket")).thenReturn(ticket);
        // 真实 store 对未注册 key 会返回 null，这里 mock 同样行为
        when(ticketStore.consume(ticket)).thenReturn(null);

        boolean ok = interceptor.beforeHandshake(servletRequest, response, wsHandler, attributes);

        assertThat(ok).isFalse();
        assertThat(attributes).doesNotContainKey("userId");
    }

    @Test
    @DisplayName("非 Servlet 请求：应直接拒绝握手")
    void beforeHandshake_nonServletRequest_shouldReject() {
        // 用普通的 ServerHttpRequest mock（不是 ServletServerHttpRequest）
        org.springframework.http.server.ServerHttpRequest nonServletRequest =
                mock(org.springframework.http.server.ServerHttpRequest.class);

        boolean ok = interceptor.beforeHandshake(nonServletRequest, response, wsHandler, attributes);

        assertThat(ok).isFalse();
        assertThat(attributes).doesNotContainKey("userId");
        verify(ticketStore, never()).consume(anyString());
    }

    @Test
    @DisplayName("WsTicketStore 未注入：仅走旧 token 兼容路径，无 token 时拒绝")
    void beforeHandshake_storeNull_shouldFallbackToTokenBranchAndRejectWhenAbsent() {
        WebSocketHandshakeInterceptor noStoreInterceptor = new WebSocketHandshakeInterceptor(null);
        when(httpServletRequest.getParameter("ticket")).thenReturn(null);
        when(httpServletRequest.getParameter("token")).thenReturn(null);

        boolean ok = noStoreInterceptor.beforeHandshake(servletRequest, response, wsHandler, attributes);

        assertThat(ok).isFalse();
        assertThat(attributes).doesNotContainKey("userId");
    }
}
