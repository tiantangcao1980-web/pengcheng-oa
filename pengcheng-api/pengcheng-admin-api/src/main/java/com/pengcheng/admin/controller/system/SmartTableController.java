package com.pengcheng.admin.controller.system;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.pengcheng.common.result.PageResult;
import com.pengcheng.common.result.Result;
import com.pengcheng.system.smarttable.entity.*;
import com.pengcheng.system.smarttable.service.SmartTableService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 智能表格
 *
 * <p>权限码约定：</p>
 * <ul>
 *   <li>{@code system:smart-table:list/get/create/update/delete} 控表本身。</li>
 *   <li>{@code system:smart-table:field:*} 控字段；{@code :record:*} 控记录；{@code :view:*} 控视图。</li>
 *   <li>模板属于全局资源，仅管理员可写：读使用 {@code :template:list/get}，写使用 {@code :template:create/update/delete}。</li>
 * </ul>
 */
@RestController
@RequestMapping("/sys/smart-table")
@RequiredArgsConstructor
@SaCheckLogin
public class SmartTableController {

    private final SmartTableService smartTableService;

    // ==================== 表格 ====================

    @GetMapping("/list")
    @SaCheckPermission("system:smart-table:list")
    public Result<List<SmartTable>> listTables(@RequestParam(required = false) Long deptId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.listMyTables(userId, deptId));
    }

    @GetMapping("/{id}")
    @SaCheckPermission("system:smart-table:get")
    public Result<SmartTable> getTable(@PathVariable Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.getTableById(id, userId));
    }

    @PostMapping
    @SaCheckPermission("system:smart-table:create")
    public Result<SmartTable> createTable(@RequestBody SmartTable table) {
        Long userId = StpUtil.getLoginIdAsLong();
        table.setOwnerId(userId);
        return Result.ok(smartTableService.createTable(table));
    }

    @PutMapping
    @SaCheckPermission("system:smart-table:update")
    public Result<SmartTable> updateTable(@RequestBody SmartTable table) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.updateTable(table, userId));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("system:smart-table:delete")
    public Result<Void> deleteTable(@PathVariable Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.deleteTable(id, userId);
        return Result.ok();
    }

    @PostMapping("/from-template")
    @SaCheckPermission("system:smart-table:create")
    public Result<SmartTable> createFromTemplate(
            @RequestParam Long templateId,
            @RequestParam String name,
            @RequestParam(required = false) Long deptId) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.createFromTemplate(templateId, name, userId, deptId));
    }

    // ==================== 字段 ====================

    @GetMapping("/{tableId}/fields")
    @SaCheckPermission("system:smart-table:field:list")
    public Result<List<SmartTableField>> listFields(@PathVariable Long tableId) {
        return Result.ok(smartTableService.listFields(tableId));
    }

    @PostMapping("/{tableId}/fields")
    @SaCheckPermission("system:smart-table:field:create")
    public Result<SmartTableField> addField(@PathVariable Long tableId, @RequestBody SmartTableField field) {
        Long userId = StpUtil.getLoginIdAsLong();
        field.setTableId(tableId);
        return Result.ok(smartTableService.addField(field, userId));
    }

    @PutMapping("/{tableId}/fields")
    @SaCheckPermission("system:smart-table:field:update")
    public Result<SmartTableField> updateField(@PathVariable Long tableId, @RequestBody SmartTableField field) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.updateField(field, userId));
    }

    @DeleteMapping("/{tableId}/fields/{fieldId}")
    @SaCheckPermission("system:smart-table:field:delete")
    public Result<Void> deleteField(@PathVariable Long tableId, @PathVariable Long fieldId) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.deleteField(fieldId, tableId, userId);
        return Result.ok();
    }

    @PutMapping("/{tableId}/fields/reorder")
    @SaCheckPermission("system:smart-table:field:update")
    public Result<Void> reorderFields(@PathVariable Long tableId, @RequestBody List<Long> fieldIds) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.reorderFields(tableId, fieldIds, userId);
        return Result.ok();
    }

    // ==================== 记录 ====================

    @GetMapping("/{tableId}/records")
    @SaCheckPermission("system:smart-table:record:list")
    public Result<PageResult<SmartTableRecord>> listRecords(
            @PathVariable Long tableId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int pageSize) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.getTableById(tableId, userId);
        var result = smartTableService.listRecords(tableId, page, pageSize, null);
        return Result.ok(PageResult.of(result));
    }

    @PostMapping("/{tableId}/records")
    @SaCheckPermission("system:smart-table:record:create")
    public Result<SmartTableRecord> addRecord(@PathVariable Long tableId, @RequestBody Map<String, Object> data) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.addRecord(tableId, data, userId));
    }

    @PutMapping("/records/{recordId}")
    @SaCheckPermission("system:smart-table:record:update")
    public Result<SmartTableRecord> updateRecord(@PathVariable Long recordId, @RequestBody Map<String, Object> data) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(smartTableService.updateRecord(recordId, data, userId));
    }

    @DeleteMapping("/records/{recordId}")
    @SaCheckPermission("system:smart-table:record:delete")
    public Result<Void> deleteRecord(@PathVariable Long recordId) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.deleteRecord(recordId, userId);
        return Result.ok();
    }

    @DeleteMapping("/records/batch")
    @SaCheckPermission("system:smart-table:record:delete")
    public Result<Void> batchDeleteRecords(@RequestBody List<Long> recordIds) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.batchDeleteRecords(recordIds, userId);
        return Result.ok();
    }

    // ==================== 视图 ====================

    @GetMapping("/{tableId}/views")
    @SaCheckPermission("system:smart-table:view:list")
    public Result<List<SmartTableView>> listViews(@PathVariable Long tableId) {
        return Result.ok(smartTableService.listViews(tableId));
    }

    @PostMapping("/{tableId}/views")
    @SaCheckPermission("system:smart-table:view:create")
    public Result<SmartTableView> createView(@PathVariable Long tableId, @RequestBody SmartTableView view) {
        Long userId = StpUtil.getLoginIdAsLong();
        view.setTableId(tableId);
        return Result.ok(smartTableService.createView(view, userId));
    }

    @PutMapping("/views/{viewId}")
    @SaCheckPermission("system:smart-table:view:update")
    public Result<SmartTableView> updateView(@PathVariable Long viewId, @RequestBody SmartTableView view) {
        Long userId = StpUtil.getLoginIdAsLong();
        view.setId(viewId);
        return Result.ok(smartTableService.updateView(view, userId));
    }

    @DeleteMapping("/views/{viewId}")
    @SaCheckPermission("system:smart-table:view:delete")
    public Result<Void> deleteView(@PathVariable Long viewId) {
        Long userId = StpUtil.getLoginIdAsLong();
        smartTableService.deleteView(viewId, userId);
        return Result.ok();
    }

    // ==================== 模板 ====================

    @GetMapping("/templates")
    @SaCheckPermission("system:smart-table:template:list")
    public Result<List<SmartTableTemplate>> listTemplates(@RequestParam(required = false) String category) {
        return Result.ok(smartTableService.listTemplates(category));
    }

    @GetMapping("/templates/{id}")
    @SaCheckPermission("system:smart-table:template:list")
    public Result<SmartTableTemplate> getTemplate(@PathVariable Long id) {
        return Result.ok(smartTableService.getTemplate(id));
    }

    @PostMapping("/templates")
    @SaCheckPermission("system:smart-table:template:create")
    public Result<SmartTableTemplate> createTemplate(@RequestBody SmartTableTemplate template) {
        return Result.ok(smartTableService.createTemplate(template));
    }

    @PutMapping("/templates")
    @SaCheckPermission("system:smart-table:template:update")
    public Result<Void> updateTemplate(@RequestBody SmartTableTemplate template) {
        smartTableService.updateTemplate(template);
        return Result.ok();
    }

    @DeleteMapping("/templates/{id}")
    @SaCheckPermission("system:smart-table:template:delete")
    public Result<Void> deleteTemplate(@PathVariable Long id) {
        smartTableService.deleteTemplate(id);
        return Result.ok();
    }
}
