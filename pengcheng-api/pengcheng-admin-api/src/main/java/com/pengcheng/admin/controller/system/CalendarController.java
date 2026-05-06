package com.pengcheng.admin.controller.system;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.pengcheng.common.result.Result;
import com.pengcheng.system.calendar.entity.CalendarEvent;
import com.pengcheng.system.calendar.service.CalendarService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 销售日历接口
 *
 * <p>权限码：{@code system:calendar:list/create/update/delete}；团队视图额外要求 {@code system:calendar:team}。</p>
 */
@RestController
@RequestMapping("/calendar")
@RequiredArgsConstructor
@SaCheckLogin
public class CalendarController {

    private final CalendarService calendarService;

    @GetMapping("/events")
    @SaCheckPermission("system:calendar:list")
    public Result<List<CalendarEvent>> getEvents(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(calendarService.getEvents(userId, start, end));
    }

    @GetMapping("/month")
    @SaCheckPermission("system:calendar:list")
    public Result<List<CalendarEvent>> getMonthEvents(@RequestParam int year, @RequestParam int month) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(calendarService.getMonthEvents(userId, year, month));
    }

    @GetMapping("/today")
    @SaCheckPermission("system:calendar:list")
    public Result<List<CalendarEvent>> getTodayEvents() {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(calendarService.getTodayEvents(userId));
    }

    @PostMapping("/event")
    @SaCheckPermission("system:calendar:create")
    public Result<CalendarEvent> createEvent(@RequestBody CalendarEvent event) {
        event.setUserId(StpUtil.getLoginIdAsLong());
        return Result.ok(calendarService.createEvent(event));
    }

    @PutMapping("/event")
    @SaCheckPermission("system:calendar:update")
    public Result<Void> updateEvent(@RequestBody CalendarEvent event) {
        calendarService.updateEvent(event);
        return Result.ok();
    }

    @DeleteMapping("/event/{id}")
    @SaCheckPermission("system:calendar:delete")
    public Result<Void> cancelEvent(@PathVariable Long id) {
        Long userId = StpUtil.getLoginIdAsLong();
        calendarService.cancelEvent(id, userId);
        return Result.ok();
    }

    /**
     * 合并视图（手动事件 + 客户拜访 + 合同/回款节点）
     */
    @GetMapping("/merged")
    @SaCheckPermission("system:calendar:list")
    public Result<List<CalendarEvent>> getMergedEvents(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        Long userId = StpUtil.getLoginIdAsLong();
        return Result.ok(calendarService.getMergedEvents(userId, start, end));
    }

    /**
     * 团队日程共享（经理/管理员可查看团队成员日程）
     */
    @GetMapping("/team")
    @SaCheckPermission("system:calendar:team")
    public Result<List<CalendarEvent>> getTeamEvents(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) Long deptId) {
        return Result.ok(calendarService.getTeamEvents(deptId, start, end));
    }
}
