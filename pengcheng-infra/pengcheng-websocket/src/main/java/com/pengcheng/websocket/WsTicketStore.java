package com.pengcheng.websocket;

/**
 * WebSocket 一次性鉴权 ticket 存储抽象。
 * <p>
 * 用于解决 sa-token 长期 token 直接出现在 WebSocket URL（被 nginx/代理 access_log
 * 持久记录）的安全问题。前端通过已认证的 HTTP 接口换取一次性 ticket（5 分钟过期），
 * 仅 ticket 出现在 ws 连接 URL，握手成功后立即从存储中失效。
 * <p>
 * 实现由具体应用模块（已具备 Redis / Caffeine 基础设施）提供。如果未提供实现，
 * 握手拦截器将仅保留旧的 token 兼容路径，并在日志中提示。
 */
public interface WsTicketStore {

    /** 默认 ticket 存活时间（秒），与前端 `expiresIn` 对齐。 */
    long DEFAULT_TTL_SECONDS = 300L;

    /**
     * 颁发一次性 ticket。
     *
     * @param userId        登录用户 ID
     * @param ttlSeconds    生存时间（秒）
     * @return 32 字符随机串
     */
    String issue(long userId, long ttlSeconds);

    /**
     * 校验并立即作废 ticket（一次性）。
     *
     * @param ticket 客户端在 ws 连接 URL 中携带的 ticket
     * @return 对应的 userId；若 ticket 不存在或已过期返回 null
     */
    Long consume(String ticket);
}
