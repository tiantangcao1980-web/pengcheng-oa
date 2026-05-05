package com.pengcheng.admin.controller.file;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pengcheng.common.result.PageResult;
import com.pengcheng.common.result.Result;
import com.pengcheng.system.annotation.Log;
import com.pengcheng.system.annotation.Log.BusinessType;
import com.pengcheng.file.entity.SysFile;
import com.pengcheng.file.mapper.SysFileMapper;
import com.pengcheng.file.service.SysFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 文件管理
 */
@RestController
@RequestMapping("/sys/file")
@RequiredArgsConstructor
public class SysFileController {

    private final SysFileService fileService;
    private final SysFileMapper fileMapper;

    /**
     * 分页查询文件列表
     */
    @GetMapping("/page")
    @SaCheckPermission("sys:file:list")
    public Result<PageResult<SysFile>> page(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String originalName,
            @RequestParam(required = false) String fileType) {
        var result = fileService.page(page, pageSize, originalName, fileType);
        return Result.ok(PageResult.of(result));
    }

    /**
     * 分页查询文件列表（支持分组和类型过滤）
     */
    @GetMapping("/page-by-group")
    @SaCheckPermission("sys:file:list")
    public Result<PageResult<SysFile>> pageByGroup(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) Long groupId,
            @RequestParam(required = false) String fileCategory,
            @RequestParam(required = false) String originalName) {
        var result = fileService.pageByGroup(page, pageSize, groupId, fileCategory, originalName);
        return Result.ok(PageResult.of(result));
    }

    /**
     * 获取文件详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission("sys:file:list")
    public Result<SysFile> detail(@PathVariable Long id) {
        return Result.ok(fileService.getById(id));
    }

    /**
     * 上传文件
     */
    @PostMapping("/upload")
    @SaCheckPermission("sys:file:upload")
    @Log(title = "上传文件", businessType = BusinessType.INSERT)
    public Result<SysFile> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String path,
            @RequestParam(required = false) Long groupId) {
        return Result.ok(fileService.upload(file, path, groupId));
    }

    /**
     * 上传图片
     */
    @PostMapping("/upload/image")
    @SaCheckPermission("sys:file:upload")
    @Log(title = "上传图片", businessType = BusinessType.INSERT)
    public Result<SysFile> uploadImage(@RequestParam("file") MultipartFile file) {
        return Result.ok(fileService.uploadImage(file));
    }

    /**
     * 下载文件
     */
    @GetMapping("/download/{id}")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        SysFile sysFile = fileService.getById(id);
        if (sysFile == null) {
            return ResponseEntity.notFound().build();
        }

        byte[] bytes = fileService.getFileBytes(id);

        String encodedName = URLEncoder.encode(sysFile.getOriginalName(), StandardCharsets.UTF_8)
                .replaceAll("\\+", "%20");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                .header(HttpHeaders.CONTENT_TYPE, sysFile.getFileType())
                .body(bytes);
    }

    /**
     * 预览文件
     */
    @GetMapping("/preview/{id}")
    public ResponseEntity<byte[]> preview(@PathVariable Long id) {
        SysFile sysFile = fileService.getById(id);
        if (sysFile == null) {
            return ResponseEntity.notFound().build();
        }

        byte[] bytes = fileService.getFileBytes(id);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, sysFile.getFileType())
                .body(bytes);
    }

    /**
     * 获取文本文件内容
     */
    @GetMapping("/text/{id}")
    @SaCheckPermission("sys:file:list")
    public Result<String> getTextContent(@PathVariable Long id) {
        SysFile sysFile = fileService.getById(id);
        if (sysFile == null) {
            return Result.fail("文件不存在");
        }

        // 限制文件大小，避免内存溢出（最大 5MB）
        if (sysFile.getFileSize() > 5 * 1024 * 1024) {
            return Result.fail("文件过大，无法预览");
        }

        byte[] bytes = fileService.getFileBytes(id);
        String content = new String(bytes, StandardCharsets.UTF_8);
        return Result.ok(content);
    }

    /**
     * 保存文本文件内容
     */
    @PutMapping("/text/{id}")
    @SaCheckPermission("sys:file:upload")
    @Log(title = "编辑文本文件", businessType = BusinessType.UPDATE)
    public Result<Void> updateTextContent(@PathVariable Long id, @RequestBody UpdateTextRequest request) {
        SysFile sysFile = fileService.getById(id);
        if (sysFile == null) {
            return Result.fail("文件不存在");
        }
        if (request == null || request.getContent() == null) {
            return Result.fail("文件内容不能为空");
        }

        byte[] bytes = request.getContent().getBytes(StandardCharsets.UTF_8);
        // 文本在线编辑限制 5MB，避免误编辑超大文件
        if (bytes.length > 5 * 1024 * 1024) {
            return Result.fail("文件过大，无法在线编辑");
        }

        fileService.updateFileContent(id, bytes);
        return Result.ok();
    }

    /**
     * 删除文件
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission("sys:file:delete")
    @Log(title = "删除文件", businessType = BusinessType.DELETE)
    public Result<Void> delete(@PathVariable Long id) {
        fileService.delete(id);
        return Result.ok();
    }

    /**
     * 按 URL 清理孤儿文件（仅删除调用者本人上传、且未被业务引用的临时文件）
     * 用途：拍照打卡、签到等场景，用户重拍 / 取消 / 退出页面时清理已上传但未提交的图片
     * 与 /{id} 删除区别：
     *   - 不要求 sys:file:delete 权限（普通员工没有该权限）
     *   - 通过 createBy 校验只能删自己上传的文件，避免越权
     */
    @DeleteMapping("/by-url")
    @SaCheckLogin
    @Log(title = "清理孤儿文件", businessType = BusinessType.DELETE)
    public Result<Void> deleteByUrl(@RequestParam("url") String url) {
        if (!StringUtils.hasText(url)) {
            return Result.fail("url 不能为空");
        }

        // 通过 url 字段精确匹配文件记录
        SysFile file = fileMapper.selectOne(
                new LambdaQueryWrapper<SysFile>().eq(SysFile::getUrl, url).last("LIMIT 1"));
        if (file == null) {
            // 已删除或不存在，幂等返回成功
            return Result.ok();
        }

        // 仅允许文件创建者删除，避免越权清理别人的文件
        String currentUserId = StpUtil.getLoginIdAsString();
        if (file.getCreateBy() != null && !file.getCreateBy().equals(currentUserId)) {
            return Result.fail("无权清理他人上传的文件");
        }

        fileService.delete(file.getId());
        return Result.ok();
    }

    /**
     * 批量删除文件
     */
    @DeleteMapping("/batch")
    @SaCheckPermission("sys:file:delete")
    @Log(title = "批量删除文件", businessType = BusinessType.DELETE)
    public Result<Void> deleteBatch(@RequestBody Long[] ids) {
        fileService.deleteBatch(ids);
        return Result.ok();
    }

    /**
     * 移动文件到分组
     */
    @PostMapping("/move")
    @SaCheckPermission("sys:file:upload")
    @Log(title = "移动文件", businessType = BusinessType.UPDATE)
    public Result<Void> moveToGroup(@RequestBody MoveFileRequest request) {
        fileService.moveToGroup(request.getFileIds(), request.getGroupId());
        return Result.ok();
    }

    /**
     * 重命名文件
     */
    @PutMapping("/{id}/rename")
    @SaCheckPermission("sys:file:upload")
    @Log(title = "重命名文件", businessType = BusinessType.UPDATE)
    public Result<Void> rename(@PathVariable Long id, @RequestBody RenameRequest request) {
        fileService.rename(id, request.getNewName());
        return Result.ok();
    }

    /**
     * 移动文件请求
     */
    @lombok.Data
    public static class MoveFileRequest {
        private Long[] fileIds;
        private Long groupId;
    }

    /**
     * 重命名请求
     */
    @lombok.Data
    public static class RenameRequest {
        private String newName;
    }

    /**
     * 文本内容更新请求
     */
    @lombok.Data
    public static class UpdateTextRequest {
        private String content;
    }
}
