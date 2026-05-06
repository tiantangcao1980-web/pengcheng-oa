package com.pengcheng.admin.security.wopi;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * WOPI Access Token 服务（签发 / 校验）
 * <p>
 * Token 内置载荷（payload）使用 URL 安全 base64 编码：
 * <pre>
 *     fileId:userId:canWrite:expiresAt
 *     例：123:456:1:1730000000
 *     canWrite = 1 表示可写，0 表示只读
 *     expiresAt = 秒级 UNIX 时间戳
 * </pre>
 * Token 完整格式：{@code base64Url(payload) + "." + base64Url(HmacSHA256(payload, secret))}
 * <p>
 * 不引入 jjwt 等额外依赖，使用 JDK 自带的 javax.crypto.Mac 实现 HMAC-SHA256，足以抵抗篡改。
 */
@Slf4j
@Service
public class WopiTokenService {

    public static final String HMAC_ALG = "HmacSHA256";
    public static final String ATTR_PAYLOAD = "wopi.payload";
    public static final long DEFAULT_TTL_SECONDS = 4 * 60 * 60; // 4h

    @Value("${onlyoffice.jwt-secret:masterlife_onlyoffice_secret}")
    private String secret;

    /**
     * 签发新 token。
     */
    public String issue(long fileId, String userId, boolean canWrite, long ttlSeconds) {
        long expiresAt = System.currentTimeMillis() / 1000 + ttlSeconds;
        String payload = fileId + ":" + (userId == null ? "" : userId) + ":" + (canWrite ? "1" : "0") + ":" + expiresAt;
        String signature = sign(payload);
        return base64Url(payload.getBytes(StandardCharsets.UTF_8)) + "." + signature;
    }

    public String issue(long fileId, String userId, boolean canWrite) {
        return issue(fileId, userId, canWrite, DEFAULT_TTL_SECONDS);
    }

    /**
     * 校验 token；成功返回解析出的 {@link WopiTokenPayload}，否则抛 {@link WopiTokenException}。
     */
    public WopiTokenPayload verify(String token) {
        if (token == null || token.isBlank()) {
            throw new WopiTokenException("WOPI_TOKEN_MISSING", "缺少 access_token");
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot == token.length() - 1) {
            throw new WopiTokenException("WOPI_TOKEN_MALFORMED", "access_token 格式错误");
        }
        String payloadB64 = token.substring(0, dot);
        String givenSig = token.substring(dot + 1);
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(payloadB64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new WopiTokenException("WOPI_TOKEN_MALFORMED", "access_token base64 无效");
        }
        String expectedSig = sign(payload);
        if (!constantTimeEquals(expectedSig, givenSig)) {
            throw new WopiTokenException("WOPI_TOKEN_BAD_SIGNATURE", "access_token 签名校验失败");
        }
        WopiTokenPayload parsed = parsePayload(payload);
        if (parsed.expiresAt() < System.currentTimeMillis() / 1000) {
            throw new WopiTokenException("WOPI_TOKEN_EXPIRED", "access_token 已过期");
        }
        return parsed;
    }

    private WopiTokenPayload parsePayload(String payload) {
        String[] parts = payload.split(":", -1);
        if (parts.length != 4) {
            throw new WopiTokenException("WOPI_TOKEN_MALFORMED", "access_token 载荷不完整");
        }
        try {
            long fileId = Long.parseLong(parts[0]);
            String userId = parts[1];
            boolean canWrite = "1".equals(parts[2]);
            long expiresAt = Long.parseLong(parts[3]);
            return new WopiTokenPayload(fileId, userId, canWrite, expiresAt);
        } catch (NumberFormatException e) {
            throw new WopiTokenException("WOPI_TOKEN_MALFORMED", "access_token 载荷数值无效");
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALG));
            byte[] sig = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return base64Url(sig);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("[WOPI] HMAC 初始化失败", e);
            throw new WopiTokenException("WOPI_TOKEN_INTERNAL", "Token 内部签名失败");
        }
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 常量时间字符串比较，避免 timing attack。
     */
    private static boolean constantTimeEquals(String a, String b) {
        byte[] ab = a.getBytes(StandardCharsets.UTF_8);
        byte[] bb = b.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(ab, bb);
    }
}
