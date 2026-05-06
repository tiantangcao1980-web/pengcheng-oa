package com.pengcheng.admin.controller.file;

import com.pengcheng.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 文件预览（对接 kkFileView）。
 * <p>
 * 防 SSRF 三道闸：
 * <ol>
 *     <li>路径穿越拦截：包含 {@code ..} / 绝对路径前导 {@code /} / 反斜杠的 filePath 直接拒。</li>
 *     <li>禁止用户传完整 URL：{@code filePath} 含 {@code ://} 视为外部 URL，拒绝。</li>
 *     <li>主机白名单：拼出来的 fileUrl host 必须在 {@code app.kkfileview.allowed-hosts} 配置中。</li>
 * </ol>
 */
@Slf4j
@RestController
@RequestMapping("/sys/file")
public class FilePreviewController {

    @Value("${kkfileview.url:http://localhost:8012}")
    private String kkFileViewUrl;

    @Value("${app.file-access-url:http://host.docker.internal:8080/api/files}")
    private String fileAccessUrl;

    /**
     * kkFileView 允许回源的 host 白名单（逗号分隔）。
     * 默认仅允许容器内部地址 + localhost。生产建议显式配置。
     */
    @Value("${app.kkfileview.allowed-hosts:localhost,127.0.0.1,host.docker.internal}")
    private String allowedHostsConfig;

    /**
     * 生成文件预览 URL
     *
     * @param filePath 文件相对路径（如 uploads/2026/03/01/xxx.docx）
     * @return 包含 previewUrl 的 Map
     */
    @GetMapping("/preview-url")
    public Result<Map<String, String>> getPreviewUrl(@RequestParam String filePath) {
        if (filePath == null || filePath.isBlank()) {
            return Result.fail("文件路径不能为空");
        }
        // 1) 路径穿越 / 外部 URL 防御
        if (filePath.contains("..") || filePath.contains("\\") || filePath.contains("://")) {
            log.warn("[Preview] 拒绝可疑 filePath: {}", filePath);
            return Result.fail("文件路径不合法");
        }
        String baseUrl = fileAccessUrl.endsWith("/") ? fileAccessUrl.substring(0, fileAccessUrl.length() - 1) : fileAccessUrl;
        String normalizedFilePath = filePath.startsWith("/") ? filePath.substring(1) : filePath;
        String fileUrl = baseUrl + "/" + normalizedFilePath;

        // 2) 主机白名单校验
        String host = extractHost(fileUrl);
        Set<String> allowed = parseAllowed(allowedHostsConfig);
        if (host == null || !allowed.contains(host.toLowerCase(Locale.ROOT))) {
            log.warn("[Preview] fileUrl host 不在白名单: host={} allowed={}", host, allowed);
            return Result.fail("文件来源域名未在白名单内");
        }

        String encodedUrl = URLEncoder.encode(fileUrl, StandardCharsets.UTF_8);
        String previewUrl = kkFileViewUrl + "/onlinePreview?url=" + encodedUrl;

        log.info("生成预览 URL: fileUrl={}, previewUrl={}", fileUrl, previewUrl);
        return Result.ok(Map.of(
                "previewUrl", previewUrl,
                "fileUrl", fileUrl
        ));
    }

    private String extractHost(String url) {
        try {
            URI uri = new URI(url);
            return uri.getHost();
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private Set<String> parseAllowed(String config) {
        if (config == null || config.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(config.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }
}
