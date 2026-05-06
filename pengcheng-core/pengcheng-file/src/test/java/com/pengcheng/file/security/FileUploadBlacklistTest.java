package com.pengcheng.file.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * F1-1：危险后缀黑名单（.sh / .bat / .ps1 / .exe / .jar / .war 等）必须直接拒绝。
 */
class FileUploadBlacklistTest {

    private final FileSecurityValidator validator = new FileSecurityValidator();

    @Test
    @DisplayName("拒绝 .sh 脚本上传")
    void rejectShellScript() {
        MultipartFile mf = new MockMultipartFile("file", "evil.sh",
                "application/octet-stream", "#!/bin/sh\nrm -rf /\n".getBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class)
                .extracting(e -> ((FileSecurityException) e).getCode())
                .isEqualTo("FILE_EXT_DANGEROUS");
    }

    @Test
    @DisplayName("拒绝 .bat 批处理")
    void rejectBat() {
        MultipartFile mf = new MockMultipartFile("file", "run.bat",
                "application/octet-stream", "echo hi".getBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class);
    }

    @Test
    @DisplayName("拒绝 .ps1 PowerShell")
    void rejectPs1() {
        MultipartFile mf = new MockMultipartFile("file", "tool.ps1",
                "application/octet-stream", "Write-Output 'hi'".getBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class);
    }

    @Test
    @DisplayName("拒绝 .exe 可执行")
    void rejectExe() {
        MultipartFile mf = new MockMultipartFile("file", "evil.exe",
                "application/octet-stream", new byte[]{(byte) 0xCA, (byte) 0xFE});
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class);
    }

    @Test
    @DisplayName("拒绝 .jar / .war")
    void rejectJarWar() {
        MultipartFile jar = new MockMultipartFile("file", "app.jar",
                "application/java-archive", new byte[]{0x50, 0x4B});
        assertThatThrownBy(() -> validator.validate(jar))
                .isInstanceOf(FileSecurityException.class);
        MultipartFile war = new MockMultipartFile("file", "app.war",
                "application/java-archive", new byte[]{0x50, 0x4B});
        assertThatThrownBy(() -> validator.validate(war))
                .isInstanceOf(FileSecurityException.class);
    }

    @Test
    @DisplayName("不在白名单的后缀也拒绝（例如 .ini）")
    void rejectNonWhitelisted() {
        MultipartFile mf = new MockMultipartFile("file", "settings.ini",
                "text/plain", "key=value".getBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class)
                .extracting(e -> ((FileSecurityException) e).getCode())
                .isEqualTo("FILE_EXT_NOT_ALLOWED");
    }

    @Test
    @DisplayName("空文件直接拒")
    void rejectEmpty() {
        MultipartFile mf = new MockMultipartFile("file", "x.png", "image/png", new byte[0]);
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class)
                .extracting(e -> ((FileSecurityException) e).getCode())
                .isEqualTo("FILE_EMPTY");
    }

    @Test
    @DisplayName("无后缀也拒")
    void rejectNoExt() {
        MultipartFile mf = new MockMultipartFile("file", "noext",
                "application/octet-stream", "hello".getBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class);
    }

    @Test
    @DisplayName("黑名单后缀大小写不敏感")
    void caseInsensitiveBlacklist() {
        MultipartFile mf = new MockMultipartFile("file", "Evil.SH",
                "application/octet-stream", "echo".getBytes());
        assertThatThrownBy(() -> validator.validate(mf))
                .isInstanceOf(FileSecurityException.class);
    }

    @Test
    @DisplayName("黑名单常量包含全部高危后缀")
    void blacklistContainsAll() {
        assertThat(FileSecurityValidator.DANGEROUS_EXTENSIONS)
                .contains("sh", "bat", "ps1", "exe", "jar", "war",
                        "vbs", "msi", "scr", "dll", "so", "php", "jsp");
    }
}
