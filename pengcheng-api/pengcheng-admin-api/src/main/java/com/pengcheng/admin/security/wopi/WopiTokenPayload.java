package com.pengcheng.admin.security.wopi;

/**
 * 解析后的 WOPI token 载荷。
 */
public record WopiTokenPayload(long fileId, String userId, boolean canWrite, long expiresAt) {
}
