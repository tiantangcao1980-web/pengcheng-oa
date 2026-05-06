# 任务 F1 · 协作 / 文件 + WOPI 安全收口 — 2026-05-05 修复记录

> 分支 `worktree-agent-a934a37cd09da98c7`（在 worktree `agent-a934a37cd09da98c7`，最终合并到 `audit/F-collab`）
> 范围：阶段 1 诊断 §7 + §8 + §9（WopiController 鉴权空挂、kkFileView SSRF、Tika MIME 缺失）

## 1. WOPI 业务鉴权

### 漏洞回顾
- `WopiController.jwtSecret` 字段读了 `${onlyoffice.jwt-secret}` 但**整个类零处使用**。
- `SaTokenConfig` 把 `/api/wopi/**` 全量排除登录拦截。
- 综合结果：**未登录请求即可任意 GET / PUT 任意 fileId**。

### 修复方案
1. **新增 `WopiTokenService`**（`pengcheng-api/pengcheng-admin-api/.../security/wopi/`）
   - 自实现 HMAC-SHA256 token，载荷 `fileId:userId:canWrite:expiresAt`，URL-safe base64 + 常量时间比对。
   - 不引入 jjwt，避免增加依赖与版本管理负担；JDK `javax.crypto.Mac` 足够。
   - 对外 API：`issue(fileId, userId, canWrite [, ttlSec])` / `verify(token)` → `WopiTokenPayload`。
2. **新增 `WopiAuthFilter`** —— Servlet `OncePerRequestFilter`，注册 order = `HIGHEST_PRECEDENCE+50`，拦截 `/wopi/files/{id}` 与 `/wopi/files/{id}/contents`（含 `/api/` 前缀）：
   - 无 `?access_token` → **401 + WOPI_TOKEN_MISSING**。
   - 签名错误 / 过期 → **401 + WOPI_TOKEN_BAD_SIGNATURE / EXPIRED**。
   - token 中的 `fileId` 与 URL 不一致 → **401 + WOPI_FILE_ID_MISMATCH**（防越权）。
   - POST/PUT 但 token `canWrite=false` → **401 + WOPI_TOKEN_READONLY**。
   - 通过校验后把 `WopiTokenPayload` 注入 request attribute（`wopi.payload`），Controller 直接取用。
   - **不影响 SaTokenConfig**：A1 还没改 `/api/wopi/**` 排除列表，本过滤器在 sa-token 之前独立把关，是 WOPI 唯一闸门。
3. **重写 `WopiController`**：
   - `CheckFileInfo` / `GetFile` / `PutFile` 取 `request.getAttribute(WopiTokenService.ATTR_PAYLOAD)`；`UserId` / `UserCanWrite` / `SupportsUpdate` 全部来自 token，不再硬编码 `system` / `true`。
   - `editor-url/{fileId}` 在生成配置时**签发 access_token**（4h 默认有效），把 token 拼到 `document.url` / `editorConfig.callbackUrl`；OnlyOffice 客户端会自动带回。

### 标准化错误码
| code | 含义 | HTTP |
|---|---|---|
| `WOPI_TOKEN_MISSING` | 缺 access_token | 401 |
| `WOPI_TOKEN_MALFORMED` | 格式错误 | 401 |
| `WOPI_TOKEN_BAD_SIGNATURE` | 签名错误 | 401 |
| `WOPI_TOKEN_EXPIRED` | 已过期 | 401 |
| `WOPI_FILE_ID_MISMATCH` | token vs URL fileId 不一致 | 401 |
| `WOPI_TOKEN_READONLY` | 只读 token POST | 401 |
| `WOPI_FILE_ID_INVALID` | 路径 fileId 非数字 | 401 |

均在 401 响应体内以 `{"code":"...","message":"..."}` 返回，符合 OnlyOffice 对 WOPI 401 的预期处理（弹错误而不是无声崩溃）。

## 2. 文件上传 Tika MIME 检测

### 漏洞回顾
- `SysFileServiceImpl#upload` 仅 `configHelper.validateFileType(originalName)`（按后缀字符串）。
- `sysFile.setFileType(file.getContentType())` 直接用浏览器 Content-Type。
- 默认 `storage.allowTypes` 默认包含 `sh / bat / ps1`。

### 修复方案
1. **`pengcheng-core/pengcheng-file/pom.xml`** 新增依赖：
   - `org.apache.tika:tika-core`（root `dependencyManagement` 已声明 2.9.1，子模块直接引用即可）。
   - 同时显式声明 `spring-boot-starter-test`（测试依赖）。
2. **新增 `FileSecurityValidator`**（`pengcheng-core/pengcheng-file/.../security/`）：
   - **黑名单**：`sh / bash / zsh / csh / ksh / bat / cmd / ps1 / psm1 / vbs / vbe / wsf / wsh / exe / msi / scr / com / pif / dll / so / dylib / jar / war / ear / php / phtml / asp / aspx / jsp / jspx / cgi / pl / rb / py / pyc` —— 一律拒绝。
   - **安全网白名单**：图片 / 文档 / 纯文本 / 视频 / 音频 / 压缩 共约 50 个后缀；不在表中即使 SystemConfig 放行也拒。
   - **Tika 嗅探**：`Tika.detect(InputStream)` 拿真实 MIME，比对 `EXTENSION_TO_MIME` 映射表；后缀与真实 MIME 不一致 → 拒；命中 `application/x-dosexec / x-msdownload / x-sh / java-archive / x-elf / x-mach-binary` 等危险 MIME → 拒。
   - 对外抛 `FileSecurityException`（带稳定 code 与中文 message）。
3. **`SysFileServiceImpl#upload`** 在 `configHelper.validateFileSize` 之后立刻调 `securityValidator.validate(file)`。
4. **`SystemConfigHelper#getStorageAllowTypes` 默认值收紧**：移除 `sh / bat / ps1 / sql / java / py / go / rs / c / cpp / cs / php / ...` 以及前端源代码后缀；仅保留常见的图片 / 文档 / 文本 / 视频 / 音频 / 压缩。

### 黑名单清单（核心）
`sh, bash, zsh, csh, ksh, bat, cmd, ps1, psm1, vbs, vbe, wsf, wsh, exe, msi, scr, com, pif, dll, so, dylib, jar, war, ear, php, phtml, asp, aspx, jsp, jspx, cgi, pl, rb, py, pyc`

### 白名单清单（核心）
- 图片：`jpg/jpeg/png/gif/webp/bmp/ico/svg/tif/tiff/heic`
- 文档：`pdf/doc/docx/xls/xlsx/ppt/pptx/odt/ods/odp/rtf`
- 文本：`txt/md/csv/tsv/log/json/xml/yaml/yml`
- 视频：`mp4/avi/mov/wmv/flv/mkv/webm/m4v/3gp`
- 音频：`mp3/wav/ogg/flac/aac/m4a`
- 压缩：`zip/tar/gz/bz2/7z/rar`

## 3. kkFileView SSRF 防护

`FilePreviewController#getPreviewUrl(filePath)` 三道防御：
1. **路径穿越拦截**：`filePath` 包含 `..` / `\\` / `://` 直接拒（防外部 URL 注入与父级穿透）。
2. **主机白名单**：拼出来的 fileUrl 解析出的 host 必须在 `app.kkfileview.allowed-hosts`（逗号分隔，默认 `localhost,127.0.0.1,host.docker.internal`）内。
3. 只接受相对路径，把 host 从 `app.file-access-url` 配置读取，绝不让用户控制。

后续：阶段 2 P1 仍要落地"`filePath` 改成只接 fileId，再服务端查表拼 URL + HMAC 签名 + 时效"，本批次先把最关键的白名单堵住。

## 4. 测试矩阵

| 测试 | 路径 | 用例 |
|---|---|---|
| `WopiTokenServiceTest` | `pengcheng-api/.../security/wopi/` | issue+verify 往返、空 token、格式错误、payload 篡改、错密钥、过期 |
| `WopiAuthFilterTest` | 同上 | 无 token、错 token、正确 token 放行 + payload 注入、跨 fileId 越权、`/contents` 路径、只读 token POST、非 wopi 路径放行、`editor-url` 不被拦、`/api/` 前缀路径同样拦 |
| `FileUploadBlacklistTest` | `pengcheng-core/pengcheng-file/.../security/` | `.sh / .bat / .ps1 / .exe / .jar / .war`、非白名单后缀（`.ini`）、空文件、无后缀、大小写不敏感、黑名单常量自检 |
| `FileUploadMimeDetectionTest` | 同上 | 真 PNG 通过、PE exe 改名 .png 被识破、shebang 脚本被识别或拒、危险 MIME 抛出、后缀-MIME 不匹配抛出、同前缀放行、白名单内未在映射表的后缀放行 |

## 5. 强约束遵守情况

- `SaTokenConfig` 未改：A1 负责 `/api/wopi/**` 排除列表，F1 仅在 controller / filter 层落鉴权。
- `application-prod.yml`、Flyway V*.sql、AI 模块、前端、IM / 智能表格 / 文档 — 均未触碰。
- WOPI 鉴权失败按规范返回 401（OnlyOffice 处理路径），Body 含 code 便于排查。

## 6. 跑测情况

- 本 worktree 内 mvn 命令在沙箱环境被禁用，未在本 agent 内实际执行。
- 用户可在主 worktree 执行：
  ```bash
  mvn -pl pengcheng-core/pengcheng-file,pengcheng-core/pengcheng-system,pengcheng-api/pengcheng-admin-api -am test
  mvn verify
  ```
- 编译阻断风险评估：所有新文件仅依赖既有 starter（`spring-boot-starter-web` 来自 `pengcheng-crypto` 传递；`tika-core` 在 root BOM 已管理；`spring-test` 来自 `spring-boot-starter-test`）。

## 7. 文件清单

新增：
- `pengcheng-core/pengcheng-file/src/main/java/com/pengcheng/file/security/FileSecurityValidator.java`
- `pengcheng-core/pengcheng-file/src/main/java/com/pengcheng/file/security/FileSecurityException.java`
- `pengcheng-core/pengcheng-file/src/test/java/com/pengcheng/file/security/FileUploadBlacklistTest.java`
- `pengcheng-core/pengcheng-file/src/test/java/com/pengcheng/file/security/FileUploadMimeDetectionTest.java`
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/security/wopi/WopiTokenService.java`
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/security/wopi/WopiTokenPayload.java`
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/security/wopi/WopiTokenException.java`
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/security/wopi/WopiAuthFilter.java`
- `pengcheng-api/pengcheng-admin-api/src/test/java/com/pengcheng/admin/security/wopi/WopiTokenServiceTest.java`
- `pengcheng-api/pengcheng-admin-api/src/test/java/com/pengcheng/admin/security/wopi/WopiAuthFilterTest.java`
- `doc/audit/collab-file-fix-2026-05-05.md`（本文）

修改：
- `pengcheng-core/pengcheng-file/pom.xml`（新增 tika-core + test starter）
- `pengcheng-core/pengcheng-file/src/main/java/com/pengcheng/file/service/impl/SysFileServiceImpl.java`（接入 validator）
- `pengcheng-core/pengcheng-system/src/main/java/com/pengcheng/system/helper/SystemConfigHelper.java`（默认 allowTypes 收紧）
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/file/WopiController.java`（接入 token 服务）
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/file/FilePreviewController.java`（SSRF 白名单）
