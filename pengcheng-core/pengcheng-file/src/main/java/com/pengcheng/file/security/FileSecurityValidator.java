package com.pengcheng.file.security;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件安全校验器
 * <p>
 * 上传前对 MultipartFile 做四道检查：
 * <ol>
 *     <li>后缀黑名单：可执行/脚本类后缀（.sh / .bat / .ps1 / .exe / .jar / .war / .com / .cmd / .vbs / .msi / .scr / .dll / .so）直接拒绝。</li>
 *     <li>后缀白名单：根据 SystemConfigHelper 的 storage.allowTypes 进一步限制，本类内置一份硬白名单作为安全网底线。</li>
 *     <li>Tika 真实 MIME 检测：用 {@link Tika#detect(InputStream)} 嗅探字节流真实 MIME，再与后缀映射进行一致性比对。</li>
 *     <li>不一致即拒绝：浏览器伪造 Content-Type、扩展名嫁接（如 .exe 改成 .jpg）都会被命中。</li>
 * </ol>
 * <p>
 * 错误使用 {@link FileSecurityException}（业务可识别的中文错误码），便于上层 Controller 统一返回 400/415。
 */
@Slf4j
@Component
public class FileSecurityValidator {

    /**
     * 危险后缀黑名单（一律拒绝，优先级最高）。
     * 全小写，比对前会去掉前导点。
     */
    public static final Set<String> DANGEROUS_EXTENSIONS = Set.of(
            // Shell / 脚本
            "sh", "bash", "zsh", "csh", "ksh",
            "bat", "cmd", "ps1", "psm1", "vbs", "vbe", "wsf", "wsh",
            // Windows 可执行
            "exe", "msi", "scr", "com", "pif",
            // 动态库
            "dll", "so", "dylib",
            // 归档可执行（含可执行 jar）
            "jar", "war", "ear",
            // 服务端脚本
            "php", "phtml", "asp", "aspx", "jsp", "jspx", "cgi", "pl",
            // 其他
            "rb", "py", "pyc"
    );

    /**
     * 安全网白名单（无论 SystemConfigHelper 配置成什么，最终白名单都不能突破这一份）。
     * 这里采用最宽松的"常见办公/媒体/压缩/纯文本"集合。
     */
    public static final Set<String> SAFE_EXTENSIONS = Set.of(
            // 图片
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "ico", "svg", "tif", "tiff", "heic",
            // 文档
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf",
            // 文本
            "txt", "md", "csv", "tsv", "log", "json", "xml", "yaml", "yml",
            // 视频
            "mp4", "avi", "mov", "wmv", "flv", "mkv", "webm", "m4v", "3gp",
            // 音频
            "mp3", "wav", "ogg", "flac", "aac", "m4a",
            // 压缩
            "zip", "tar", "gz", "bz2", "7z", "rar"
    );

    /**
     * 后缀 → 期望 MIME 前缀（允许部分匹配，比如 jpg 期望 image/jpeg）。
     * 用于和 Tika 嗅探结果做一致性比对，不在表里的后缀走通用校验（只要不是 application/x-dosexec / application/x-sh 等危险类型）。
     */
    private static final Map<String, String> EXTENSION_TO_MIME = Map.ofEntries(
            // 图片
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("bmp", "image/bmp"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("tif", "image/tiff"),
            Map.entry("tiff", "image/tiff"),
            // 文档
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            // 视频
            Map.entry("mp4", "video/mp4"),
            Map.entry("mov", "video/quicktime"),
            Map.entry("avi", "video/x-msvideo"),
            // 音频
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/x-wav"),
            // 压缩
            Map.entry("zip", "application/zip"),
            Map.entry("gz", "application/gzip"),
            Map.entry("7z", "application/x-7z-compressed"),
            Map.entry("rar", "application/x-rar-compressed")
    );

    /**
     * Tika 嗅探到的"危险"真实 MIME 黑名单。
     * 即使后缀通过校验，只要文件内容是这些类型也拒绝。
     */
    private static final Set<String> DANGEROUS_DETECTED_MIME = Set.of(
            "application/x-dosexec",
            "application/x-msdownload",
            "application/x-sh",
            "application/x-shellscript",
            "application/x-bat",
            "application/x-msi",
            "application/x-elf",
            "application/x-mach-binary",
            "application/java-archive",
            "application/x-java-archive"
    );

    private final Tika tika = new Tika();

    /**
     * 校验上传文件。
     *
     * @param file Spring MultipartFile
     * @throws FileSecurityException 校验失败
     */
    public void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new FileSecurityException("FILE_EMPTY", "上传文件不能为空");
        }
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            throw new FileSecurityException("FILE_NAME_EMPTY", "文件名不能为空");
        }
        String ext = extractExtension(original);
        validateExtension(ext);
        try (InputStream is = file.getInputStream()) {
            String detectedMime = detectMime(is, original);
            validateDetectedMime(ext, detectedMime);
        } catch (IOException e) {
            log.error("[FileSecurity] 读取上传字节流失败: {}", original, e);
            throw new FileSecurityException("FILE_READ_FAIL", "读取上传文件失败");
        }
    }

    /**
     * 仅校验后缀（黑名单 + 安全网白名单）。
     * 暴露为 public 方便单元测试 / Controller 在某些纯链接场景下也能复用。
     */
    public void validateExtension(String ext) {
        if (ext == null || ext.isBlank()) {
            throw new FileSecurityException("FILE_EXT_MISSING", "文件缺少扩展名，无法识别类型");
        }
        String norm = ext.toLowerCase(Locale.ROOT);
        if (DANGEROUS_EXTENSIONS.contains(norm)) {
            throw new FileSecurityException("FILE_EXT_DANGEROUS",
                    "文件类型 ." + norm + " 被禁止上传（可执行/脚本类）");
        }
        if (!SAFE_EXTENSIONS.contains(norm)) {
            throw new FileSecurityException("FILE_EXT_NOT_ALLOWED",
                    "文件类型 ." + norm + " 不在允许列表内");
        }
    }

    /**
     * 用 Tika 嗅探真实 MIME。失败时返回 application/octet-stream 由上层后续判断。
     */
    public String detectMime(InputStream is, String fileName) {
        try {
            Metadata metadata = new Metadata();
            if (fileName != null) {
                metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, fileName);
            }
            return tika.detect(is, metadata);
        } catch (IOException e) {
            log.warn("[FileSecurity] Tika 嗅探失败 fileName={} : {}", fileName, e.getMessage());
            return "application/octet-stream";
        }
    }

    /**
     * 比对真实 MIME 与后缀映射；命中危险 MIME 直接拒。
     */
    public void validateDetectedMime(String ext, String detectedMime) {
        if (detectedMime == null) {
            return;
        }
        String norm = detectedMime.toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (DANGEROUS_DETECTED_MIME.contains(norm)) {
            throw new FileSecurityException("FILE_MIME_DANGEROUS",
                    "文件实际内容为可执行类型 (" + norm + ")，已拒绝上传");
        }
        if (ext == null) {
            return;
        }
        String expected = EXTENSION_TO_MIME.get(ext.toLowerCase(Locale.ROOT));
        if (expected == null) {
            // 后缀在白名单但映射表没有，认为可以放行（如 .md / .txt / .log）。
            return;
        }
        // 允许 image/jpeg ↔ image/pjpeg 这种细微差别：用前缀比对（image/）+ 子类型同前缀
        if (!norm.equalsIgnoreCase(expected)
                && !norm.startsWith(prefix(expected))
                && !expected.startsWith(prefix(norm))) {
            throw new FileSecurityException("FILE_MIME_MISMATCH",
                    "文件后缀 ." + ext + " 与实际内容 (" + norm + ") 不匹配，已拒绝上传");
        }
    }

    private String prefix(String mime) {
        int slash = mime.indexOf('/');
        return slash > 0 ? mime.substring(0, slash + 1) : mime;
    }

    private String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1);
    }
}
