package com.pengcheng.admin.controller.auth;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import com.pengcheng.common.result.Result;
import com.pengcheng.crypto.CryptoService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 加密控制器
 *
 * <p>历史上 {@code /api/crypto/**} 整体处于 Sa-Token 免登录列表中，
 * 包括 {@code /api/crypto/decrypt} —— 这等价于把一个 RSA 解密
 * oracle 暴露给任意未登录调用者。本次收口将 decrypt 端点收敛为
 * 必须登录 + 具备 {@code system:crypto:decrypt} 权限，并由
 * {@link com.pengcheng.system.config.SaTokenConfig} 把 decrypt 子路径从
 * 免登录排除列表中移除。
 */
@RestController
@RequestMapping("/crypto")
@RequiredArgsConstructor
public class CryptoController {

    private final CryptoService cryptoService;

    /**
     * 获取加密配置（公钥、AES密钥和是否启用）
     *
     * <p>登录页加载前需要拿公钥/AES 密钥来加密提交体，因此本端点继续允许免登录访问。
     */
    @GetMapping("/config")
    public Result<Map<String, Object>> getConfig() {
        Map<String, Object> result = new HashMap<>();
        result.put("enabled", cryptoService.isEnabled());
        result.put("publicKey", cryptoService.getPublicKey());
        result.put("aesKey", cryptoService.getEncryptedAesKey());
        return Result.ok(result);
    }

    /**
     * 获取公钥
     *
     * <p>同 {@link #getConfig()}，登录前需要使用，保持免登录可访问。
     */
    @GetMapping("/publicKey")
    public Result<String> getPublicKey() {
        return Result.ok(cryptoService.getPublicKey());
    }

    /**
     * 解密数据（运维/调试用途）
     *
     * <p>必须登录 + 具备 {@code system:crypto:decrypt} 权限才能调用。
     * 同时已在 SaTokenConfig 的免登录排除清单里移除 {@code /api/crypto/decrypt}。
     */
    @PostMapping("/decrypt")
    @SaCheckLogin
    @SaCheckPermission("system:crypto:decrypt")
    public Result<String> decrypt(@RequestBody DecryptRequest request) {
        String decrypted = cryptoService.decrypt(request.getData());
        return Result.ok(decrypted);
    }

    @Data
    public static class DecryptRequest {
        private String data;
    }
}
