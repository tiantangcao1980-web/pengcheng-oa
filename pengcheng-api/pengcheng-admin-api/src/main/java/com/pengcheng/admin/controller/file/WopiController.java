package com.pengcheng.admin.controller.file;

import cn.dev33.satoken.stp.StpUtil;
import com.pengcheng.admin.security.wopi.WopiTokenPayload;
import com.pengcheng.admin.security.wopi.WopiTokenService;
import com.pengcheng.common.result.Result;
import com.pengcheng.file.service.SysFileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * WOPI (Web Application Open Platform Interface) 端点
 * 供 OnlyOffice Document Server 回调访问文件内容
 *
 * <p>WOPI 协议规定了三个核心端点：
 * <ul>
 *   <li>CheckFileInfo: GET /wopi/files/{fileId} — 返回文件元数据</li>
 *   <li>GetFile: GET /wopi/files/{fileId}/contents — 返回文件二进制</li>
 *   <li>PutFile: POST /wopi/files/{fileId}/contents — 保存文件</li>
 * </ul>
 *
 * <p>所有端点都通过 {@link com.pengcheng.admin.security.wopi.WopiAuthFilter} 强制校验
 * {@code ?access_token=...} HMAC-SHA256 签名。校验失败会被 filter 直接 401，本 Controller
 * 仅在校验通过的情况下被调用，并从 request attribute 取出已解析的 {@link WopiTokenPayload}
 * 用于回填 OwnerId / UserId / UserCanWrite 等 WOPI 字段。
 */
@Slf4j
@RestController
@RequestMapping("/wopi/files")
@RequiredArgsConstructor
public class WopiController {

    private final SysFileService fileService;
    private final WopiTokenService tokenService;

    /**
     * CheckFileInfo — 返回文件元数据
     * OnlyOffice 编辑器首先调用此接口获取文件信息
     */
    @GetMapping(value = "/{fileId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> checkFileInfo(
            @PathVariable Long fileId,
            HttpServletRequest request,
            @RequestHeader(value = "X-WOPI-Override", required = false) String wopiOverride) {

        WopiTokenPayload payload = (WopiTokenPayload) request.getAttribute(WopiTokenService.ATTR_PAYLOAD);
        var file = fileService.getById(fileId);
        if (file == null) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("BaseFileName", file.getOriginalName());
        info.put("Size", file.getFileSize() != null ? file.getFileSize() : 0L);
        info.put("OwnerId", file.getCreateBy() != null ? file.getCreateBy() : "system");
        // 真实用户 ID 来自 token 而非硬编码
        String userId = payload != null && payload.userId() != null && !payload.userId().isBlank()
                ? payload.userId() : "anonymous";
        info.put("UserId", userId);
        info.put("UserFriendlyName", userId);
        info.put("Version", "1");
        info.put("UserCanWrite", payload != null && payload.canWrite());
        info.put("UserCanNotWriteRelative", false);
        info.put("SupportsUpdate", payload != null && payload.canWrite());
        info.put("SupportsLocks", false);

        String ext = getFileExtension(file.getOriginalName());
        info.put("FileExtension", "." + ext);

        return ResponseEntity.ok(info);
    }

    /**
     * GetFile — 返回文件二进制内容
     */
    @GetMapping(value = "/{fileId}/contents", produces = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Resource> getFile(@PathVariable Long fileId, HttpServletRequest request) {
        WopiTokenPayload payload = (WopiTokenPayload) request.getAttribute(WopiTokenService.ATTR_PAYLOAD);
        if (payload == null || payload.fileId() != fileId) {
            // filter 已挡住，但兜底再判一次
            log.warn("[WOPI] getFile 缺少有效 token: fileId={}", fileId);
            return ResponseEntity.status(401).build();
        }
        var file = fileService.getById(fileId);
        if (file == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] bytes = fileService.getFileBytes(fileId);
            Resource resource = new ByteArrayResource(bytes);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(resource);
        } catch (Exception e) {
            log.error("[WOPI] 加载文件失败: fileId={}", fileId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * PutFile — 保存文件
     * OnlyOffice 编辑完成后回调此接口写入文件。要求 token canWrite=true（filter 已校验）。
     */
    @PostMapping(value = "/{fileId}/contents", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Map<String, Object>> putFile(
            @PathVariable Long fileId,
            @RequestBody byte[] content,
            HttpServletRequest request) {

        WopiTokenPayload payload = (WopiTokenPayload) request.getAttribute(WopiTokenService.ATTR_PAYLOAD);
        if (payload == null || payload.fileId() != fileId || !payload.canWrite()) {
            log.warn("[WOPI] putFile 缺少写入权限: fileId={}", fileId);
            return ResponseEntity.status(401).build();
        }
        var file = fileService.getById(fileId);
        if (file == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            fileService.updateFileContent(fileId, content);
            log.info("[WOPI] 文件保存成功: fileId={}, userId={}, size={}",
                    fileId, payload.userId(), content.length);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("LastModifiedTime", java.time.Instant.now().toString());
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            log.error("[WOPI] 文件保存失败: fileId={}", fileId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 生成 OnlyOffice 编辑器配置（返回 Result 便于前端统一解析）
     * <p>
     * 此接口位于 {@code /wopi/files/editor-url/**}，{@link com.pengcheng.admin.security.wopi.WopiAuthFilter}
     * 不会拦截，必须由 sa-token 登录态保护。需要把 {@code /api/wopi/files/editor-url/**} 重新放回
     * SaTokenConfig 的拦截范围（A1 任务负责），目前依赖最外层的 sa-token 拦截器。
     */
    @GetMapping("/editor-url/{fileId}")
    public Result<Map<String, Object>> getEditorUrl(
            @PathVariable Long fileId,
            @Value("${onlyoffice.server-url:}") String serverUrl,
            @Value("${app.wopi-access-url:}") String wopiAccessUrl,
            HttpServletRequest request) {

        var file = fileService.getById(fileId);
        if (file == null) {
            return Result.fail("文件不存在");
        }

        // 当前登录用户：优先 sa-token，否则匿名
        String userId;
        try {
            userId = StpUtil.getLoginIdAsString();
        } catch (Exception e) {
            userId = "anonymous";
        }
        // 业务侧 access token：4h 默认有效期
        String accessToken = tokenService.issue(fileId, userId, true);

        String ext = getFileExtension(file.getOriginalName());
        String documentType = getDocumentType(ext);
        String requestBaseUrl = request.getScheme() + "://" + request.getServerName()
                + ((request.getServerPort() == 80 || request.getServerPort() == 443) ? "" : ":" + request.getServerPort());
        String wopiBaseUrl = (wopiAccessUrl == null || wopiAccessUrl.isBlank())
                ? requestBaseUrl + "/api"
                : wopiAccessUrl.replaceAll("/$", "");

        Map<String, Object> config = new LinkedHashMap<>();
        config.put("documentServerUrl", (serverUrl == null || serverUrl.isBlank()) ? "" : serverUrl.replaceAll("/$", ""));
        config.put("documentType", documentType);
        config.put("accessToken", accessToken);

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("fileType", ext);
        document.put("key", fileId + "_" + System.currentTimeMillis());
        document.put("title", file.getOriginalName());
        document.put("url", wopiBaseUrl + "/wopi/files/" + fileId + "/contents?access_token=" + accessToken);
        config.put("document", document);

        Map<String, Object> editorConfig = new LinkedHashMap<>();
        editorConfig.put("callbackUrl", wopiBaseUrl + "/wopi/files/" + fileId + "/contents?access_token=" + accessToken);
        editorConfig.put("lang", "zh-CN");
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", userId);
        user.put("name", userId);
        editorConfig.put("user", user);
        config.put("editorConfig", editorConfig);

        return Result.ok(config);
    }

    private String getFileExtension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot >= 0 ? filename.substring(dot + 1).toLowerCase() : "";
    }

    private String getDocumentType(String ext) {
        return switch (ext) {
            case "doc", "docx", "odt", "rtf", "txt" -> "word";
            case "xls", "xlsx", "ods", "csv" -> "cell";
            case "ppt", "pptx", "odp" -> "slide";
            default -> "word";
        };
    }
}
