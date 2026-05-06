package com.pengcheng.realty.common.handler;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PhoneEncryptTypeHandler — AES GCM/ECB 兼容 + SHA-256 hash 单元测试。
 *
 * <p>覆盖 V47 升级要点：
 * <ul>
 *   <li>新数据走 GCM（前缀 {@code GCM:}），同明文每次密文不同（IV 随机）。</li>
 *   <li>老数据继续可读（ECB 直接 base64 无前缀）。</li>
 *   <li>{@link PhoneEncryptTypeHandler#hashPhone(String)} 满足 SHA-256 长度与一致性约束。</li>
 * </ul>
 */
@DisplayName("PhoneEncryptTypeHandler V47 升级")
class PhoneEncryptTypeHandlerTest {

    private static final String KEY = "MarsRealty@2024!!";
    private static final String PHONE = "13800001111";

    @Nested
    @DisplayName("AES-GCM 默认加密")
    class GcmEncryption {

        @Test
        @DisplayName("加密后带 GCM: 前缀，解密回原文")
        void encryptDecryptRoundTripGcm() {
            PhoneEncryptTypeHandler handler = new PhoneEncryptTypeHandler(KEY);
            String cipher = handler.encrypt(PHONE);
            assertThat(cipher).startsWith("GCM:");
            assertThat(handler.decrypt(cipher)).isEqualTo(PHONE);
        }

        @Test
        @DisplayName("同明文每次密文不同（IV 随机）")
        void gcmGeneratesDistinctCiphertexts() {
            PhoneEncryptTypeHandler handler = new PhoneEncryptTypeHandler(KEY);
            String c1 = handler.encrypt(PHONE);
            String c2 = handler.encrypt(PHONE);
            assertThat(c1).isNotEqualTo(c2);
            assertThat(handler.decrypt(c1)).isEqualTo(PHONE);
            assertThat(handler.decrypt(c2)).isEqualTo(PHONE);
        }

        @Test
        @DisplayName("空值 / null 直接透传")
        void emptyPassthrough() {
            PhoneEncryptTypeHandler handler = new PhoneEncryptTypeHandler(KEY);
            assertThat(handler.encrypt(null)).isNull();
            assertThat(handler.encrypt("")).isEmpty();
            assertThat(handler.decrypt(null)).isNull();
            assertThat(handler.decrypt("")).isEmpty();
        }
    }

    @Nested
    @DisplayName("ECB 老数据兼容")
    class EcbBackwardsCompat {

        @Test
        @DisplayName("通过 encryptLegacyEcb 写入的老数据可被 decrypt 正确解出")
        void decryptLegacyEcbCipher() {
            PhoneEncryptTypeHandler handler = new PhoneEncryptTypeHandler(KEY);
            String legacy = handler.encryptLegacyEcb(PHONE);
            assertThat(legacy).doesNotStartWith("GCM:");
            assertThat(handler.decrypt(legacy)).isEqualTo(PHONE);
        }

        @Test
        @DisplayName("ECB 模式下同明文 -> 同密文（用于诊断老数据）")
        void ecbDeterministic() {
            PhoneEncryptTypeHandler handler = new PhoneEncryptTypeHandler(KEY);
            assertThat(handler.encryptLegacyEcb(PHONE))
                    .isEqualTo(handler.encryptLegacyEcb(PHONE));
        }

        @Test
        @DisplayName("非法密文应抛异常")
        void invalidCiphertextThrows() {
            PhoneEncryptTypeHandler handler = new PhoneEncryptTypeHandler(KEY);
            assertThatThrownBy(() -> handler.decrypt("GCM:not-valid-base64!!"))
                    .isInstanceOf(RuntimeException.class);
            assertThatThrownBy(() -> handler.decrypt("not-base64-at-all-%%"))
                    .isInstanceOf(RuntimeException.class);
        }
    }

    @Nested
    @DisplayName("SHA-256 hashPhone")
    class HashPhone {

        @Test
        @DisplayName("hash 长度 64，相同明文 hash 一致")
        void hashIsDeterministic() {
            String h1 = PhoneEncryptTypeHandler.hashPhone(PHONE);
            String h2 = PhoneEncryptTypeHandler.hashPhone(PHONE);
            assertThat(h1).hasSize(64);
            assertThat(h1).isEqualTo(h2);
            assertThat(h1).matches("[0-9a-f]{64}");
        }

        @Test
        @DisplayName("不同手机号 hash 不同")
        void differentPhonesProduceDifferentHash() {
            assertThat(PhoneEncryptTypeHandler.hashPhone("13800001111"))
                    .isNotEqualTo(PhoneEncryptTypeHandler.hashPhone("13800002222"));
        }

        @Test
        @DisplayName("null/空 返回 null")
        void nullEmpty() {
            assertThat(PhoneEncryptTypeHandler.hashPhone(null)).isNull();
            assertThat(PhoneEncryptTypeHandler.hashPhone("")).isNull();
        }
    }
}
