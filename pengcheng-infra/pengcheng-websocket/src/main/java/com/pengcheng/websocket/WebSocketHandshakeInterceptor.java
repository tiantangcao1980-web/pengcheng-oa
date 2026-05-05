package com.pengcheng.websocket;

import cn.dev33.satoken.stp.StpUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * WebSocket握手拦截器
 * <p>
 * 鉴权策略：
 * <ol>
 *   <li>优先校验 query 参数 {@code ticket}：通过 {@link WsTicketStore} 一次性消费，
 *       避免 sa-token 长期 token 出现在 nginx/代理 access_log。</li>
 *   <li>若 ticket 不存在或校验失败，回退到旧的 {@code token} 参数兼容分支，仅用于灰度过渡。
 *       打 WARN 日志便于线上观察未升级的客户端。</li>
 * </ol>
 * <p>
 * TODO: V1.2 删除 token 兼容分支（确认所有前端均已切换到 ticket 后移除 {@link #legacyTokenAuth}）
 */
@Slf4j
@Component
public class WebSocketHandshakeInterceptor implements HandshakeInterceptor {

    /** ticket 存储；若上下文未注入实现则保留 null，仅走旧 token 兼容路径。 */
    private final WsTicketStore ticketStore;

    @Autowired
    public WebSocketHandshakeInterceptor(@Nullable WsTicketStore ticketStore) {
        this.ticketStore = ticketStore;
        if (ticketStore == null) {
            log.warn("WsTicketStore 未注入，WebSocket 握手将仅支持旧 token 鉴权（建议尽快升级）");
        }
    }

    @Override
    public boolean beforeHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
                                   @NonNull WebSocketHandler wsHandler, @NonNull Map<String, Object> attributes) {
        try {
            if (!(request instanceof ServletServerHttpRequest servletRequest)) {
                log.warn("WebSocket握手失败，非 Servlet 请求");
                return false;
            }

            // 1) 优先消费一次性 ticket
            String ticket = servletRequest.getServletRequest().getParameter("ticket");
            if (ticket != null && !ticket.isEmpty() && ticketStore != null) {
                Long userId = ticketStore.consume(ticket);
                if (userId != null) {
                    attributes.put("userId", userId);
                    attributes.put("authMode", "ticket");
                    log.info("WebSocket握手成功（ticket），用户ID: {}", userId);
                    return true;
                }
                log.warn("WebSocket握手失败，ticket 无效或已过期");
                // ticket 显式失败时不再回退 token，避免攻击者拿无效 ticket+长期 token 重放
                return false;
            }

            // 2) 兼容旧的 ?token= 路径（灰度过渡，待 V1.2 移除）
            return legacyTokenAuth(servletRequest, attributes);
        } catch (Exception e) {
            log.error("WebSocket握手异常", e);
            return false;
        }
    }

    /**
     * 旧的 sa-token URL 鉴权分支。
     * <p>
     * 警告：sa-token 长期 token 会被 nginx/代理 access_log 持久记录，
     * 升级完成后请通过删除本方法及上面的兼容调用关闭该入口。
     */
    @Deprecated
    private boolean legacyTokenAuth(ServletServerHttpRequest servletRequest, Map<String, Object> attributes) {
        String token = servletRequest.getServletRequest().getParameter("token");
        if (token == null || token.isEmpty()) {
            log.warn("WebSocket握手失败，缺少 ticket / token 参数");
            return false;
        }
        Object loginId = StpUtil.getLoginIdByToken(token);
        if (loginId == null) {
            log.warn("WebSocket握手失败，token 无效");
            return false;
        }
        attributes.put("userId", Long.parseLong(loginId.toString()));
        attributes.put("token", token);
        attributes.put("authMode", "token-legacy");
        log.warn("WebSocket握手使用旧 token 鉴权（建议升级到 ticket），用户ID: {}", loginId);
        return true;
    }

    @Override
    public void afterHandshake(@NonNull ServerHttpRequest request, @NonNull ServerHttpResponse response,
                               @NonNull WebSocketHandler wsHandler, @Nullable Exception exception) {
        // 握手完成后的处理
    }
}
