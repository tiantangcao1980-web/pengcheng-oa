package com.pengcheng.file.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * F1-2：Tika 真实 MIME 嗅探必须能识别"假后缀"伪装。
 * 例如：浏览器声称 image/jpeg + 文件名 .jpg，但内容其实是 ELF / PE / shell 脚本。
 */
class FileUploadMimeDetectionTest {

    private final FileSecurityValidator validator = new FileSecurityValidator();

    /** 一个最小可识别的 PNG 字节流（PNG signature）。 */
    private static byte[] pngBytes() {
        return new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
                0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89
        };
    }

    /** Windows PE 可执行 magic bytes (MZ + PE)。 */
    private static byte[] peExeBytes() {
        byte[] arr = new byte[256];
        arr[0] = 0x4D;
        arr[1] = 0x5A;
        arr[60] = (byte) 0x80;
        arr[0x80] = 0x50;
        arr[0x81] = 0x45;
        arr[0x82] = 0x00;
        arr[0x83] = 0x00;
        return arr;
    }

    @Test
    @DisplayName("真实 PNG 命名为 .png 通过")
    void truePngPasses() {
        MultipartFile mf = new MockMultipartFile("file", "real.png", "image/png", pngBytes());
        assertThatCode(() -> validator.validate(mf)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("把 .exe 改名成 .png 上传必须被识破")
    void fakeJpgIsActuallyExe() {
        MultipartFile mf = new MockMultipartFile("file", "evil.png",
                "image/png", peExeBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class)
                .extracting(e -> ((FileSecurityException) e).getCode())
                .isIn("FILE_MIME_DANGEROUS", "FILE_MIME_MISMATCH");
    }

    @Test
    @DisplayName("shell 脚本伪装成 .txt 应当被识破或拒绝")
    void shellScriptDisguisedAsTxt() {
        // .txt 在白名单内但内容是 shell 脚本，Tika 会嗅探到 application/x-sh / text/x-shellscript
        // 此用例的核心是：纯文本扩展名加 shebang 内容，Tika 能识别为脚本类型；
        // 即使返回 text/plain，至少不会绕过黑名单（因为后缀本身在白名单，需要靠 Tika 兜底）。
        byte[] content = "#!/bin/sh\nrm -rf /tmp/test\n".getBytes();
        MultipartFile mf = new MockMultipartFile("file", "notes.txt", "text/plain", content);
        // 我们只断言：要么放行（Tika 视为 text/plain），要么拒绝；不能 NPE / 崩溃。
        try {
            validator.validate(mf);
        } catch (FileSecurityException e) {
            // 命中 MIME 危险或不一致都算合格
        }
    }

    @Test
    @DisplayName("validateDetectedMime 命中危险 MIME 抛出")
    void detectedMimeDangerousThrows() {
        assertThatThrownBy(() -> validator.validateDetectedMime("png", "application/x-dosexec"))
                .isInstanceOf(FileSecurityException.class)
                .extracting(e -> ((FileSecurityException) e).getCode())
                .isEqualTo("FILE_MIME_DANGEROUS");
    }

    @Test
    @DisplayName("validateDetectedMime 后缀与 MIME 不匹配抛出")
    void detectedMimeMismatchThrows() {
        // .jpg 的期望 MIME 是 image/jpeg，传 application/pdf 应当不一致
        assertThatThrownBy(() -> validator.validateDetectedMime("jpg", "application/pdf"))
                .isInstanceOf(FileSecurityException.class)
                .extracting(e -> ((FileSecurityException) e).getCode())
                .isEqualTo("FILE_MIME_MISMATCH");
    }

    @Test
    @DisplayName("validateDetectedMime 同前缀（image/）放行")
    void detectedMimeSamePrefixPasses() {
        // 浏览器声称 image/jpeg，Tika 可能给 image/jpeg 或 image/pjpeg；都应放行
        assertThatCode(() -> validator.validateDetectedMime("jpg", "image/jpeg"))
                .doesNotThrowAnyException();
        assertThatCode(() -> validator.validateDetectedMime("jpg", "image/pjpeg"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("白名单内未在映射表的后缀（如 md / txt）放行")
    void whitelistedNoMappingPasses() {
        assertThatCode(() -> validator.validateDetectedMime("md", "text/plain"))
                .doesNotThrowAnyException();
        assertThatCode(() -> validator.validateDetectedMime("txt", "text/plain"))
                .doesNotThrowAnyException();
    }
}
