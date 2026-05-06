package com.pengcheng.realty.common.handler;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 手机号 AES 加密/解密 TypeHandler（GCM 模式 + ECB 兼容）
 *
 * <p>升级说明（V47）：
 * <ul>
 *   <li>新数据使用 AES-GCM (随机 12 字节 IV + 128bit AuthTag)，密文格式：
 *       {@code "GCM:" + base64(IV || ciphertext+tag)}。前缀 {@code "GCM:"} 用于
 *       区分新老数据。</li>
 *   <li>老数据沿用 AES-ECB 直接 base64（无前缀），解密时若无 GCM 前缀回退 ECB。</li>
 *   <li>UNIQUE 防抢报通过 {@link #hashPhone(String)} 计算 SHA-256，由
 *       Customer.phoneHash 列承接（见 V47 迁移）。</li>
 * </ul>
 *
 * <p>密钥通过系统属性 {@code realty.phone.encrypt.key} 配置，默认使用内置密钥。
 */
@MappedTypes(String.class)
@MappedJdbcTypes(JdbcType.VARCHAR)
public class PhoneEncryptTypeHandler extends BaseTypeHandler<String> {

    private static final String ALGORITHM = "AES";
    private static final String GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String ECB_TRANSFORMATION = "AES/ECB/PKCS5Padding";
    private static final String GCM_PREFIX = "GCM:";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BIT_LENGTH = 128;
    private static final String DEFAULT_KEY = "MarsRealty@2024!!";

    private final SecretKeySpec secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public PhoneEncryptTypeHandler() {
        this(System.getProperty("realty.phone.encrypt.key", DEFAULT_KEY));
    }

    /**
     * Visible-for-testing constructor that accepts a custom key.
     */
    public PhoneEncryptTypeHandler(String encryptKey) {
        byte[] keyBytes = new byte[16];
        byte[] raw = encryptKey.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(raw, 0, keyBytes, 0, Math.min(raw.length, 16));
        this.secretKey = new SecretKeySpec(keyBytes, ALGORITHM);
    }

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setString(i, encrypt(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decrypt(rs.getString(columnName));
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decrypt(rs.getString(columnIndex));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decrypt(cs.getString(columnIndex));
    }

    /**
     * AES-GCM 加密（新数据）
     */
    public String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty()) {
            return plainText;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(GCM_TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_BIT_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec);
            byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            byte[] combined = new byte[iv.length + cipherBytes.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherBytes, 0, combined, iv.length, cipherBytes.length);

            return GCM_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt phone number (GCM)", e);
        }
    }

    /**
     * AES 解密：自动识别 GCM (有 {@value #GCM_PREFIX} 前缀) 与历史 ECB 数据。
     */
    public String decrypt(String cipherText) {
        if (cipherText == null || cipherText.isEmpty()) {
            return cipherText;
        }
        try {
            if (cipherText.startsWith(GCM_PREFIX)) {
                return decryptGcm(cipherText.substring(GCM_PREFIX.length()));
            }
            // 兼容老数据：AES-ECB 直接 base64（无前缀）
            return decryptEcb(cipherText);
        } catch (Exception e) {
            throw new RuntimeException("Failed to decrypt phone number", e);
        }
    }

    private String decryptGcm(String base64Combined) throws Exception {
        byte[] combined = Base64.getDecoder().decode(base64Combined);
        if (combined.length <= GCM_IV_LENGTH) {
            throw new IllegalArgumentException("GCM ciphertext too short");
        }
        byte[] iv = new byte[GCM_IV_LENGTH];
        byte[] ct = new byte[combined.length - GCM_IV_LENGTH];
        System.arraycopy(combined, 0, iv, 0, iv.length);
        System.arraycopy(combined, iv.length, ct, 0, ct.length);

        Cipher cipher = Cipher.getInstance(GCM_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BIT_LENGTH, iv));
        byte[] decrypted = cipher.doFinal(ct);
        return new String(decrypted, StandardCharsets.UTF_8);
    }

    private String decryptEcb(String base64) throws Exception {
        Cipher cipher = Cipher.getInstance(ECB_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, secretKey);
        byte[] decoded = Base64.getDecoder().decode(base64);
        byte[] decrypted = cipher.doFinal(decoded);
        return new String(decrypted, StandardCharsets.UTF_8);
    }

    /**
     * 仅供测试与一次性数据迁移使用：以老 ECB 模式加密，返回与历史数据兼容的密文。
     */
    public String encryptLegacyEcb(String plainText) {
        if (plainText == null || plainText.isEmpty()) {
            return plainText;
        }
        try {
            Cipher cipher = Cipher.getInstance(ECB_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey);
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(encrypted);
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt phone number (legacy ECB)", e);
        }
    }

    /**
     * 计算手机号明文的 SHA-256 hash（小写 hex）。
     * <p>用于 customer.phone_hash UNIQUE 索引，防止同一明文被两人同时报备。
     *
     * @param plainPhone 手机号明文（已经 trim/normalized）
     * @return 64 位小写 hex
     */
    public static String hashPhone(String plainPhone) {
        if (plainPhone == null || plainPhone.isEmpty()) {
            return null;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(plainPhone.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("Failed to hash phone number", e);
        }
    }
}
