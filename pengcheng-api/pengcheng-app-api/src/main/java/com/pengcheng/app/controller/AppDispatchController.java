package com.pengcheng.app.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pengcheng.app.dto.AppDispatchDTO;
import com.pengcheng.common.result.PageResult;
import com.pengcheng.common.result.Result;
import com.pengcheng.hr.dispatch.dto.DispatchApplyDTO;
import com.pengcheng.hr.dispatch.dto.DispatchListDTO;
import com.pengcheng.hr.dispatch.entity.DispatchRequest;
import com.pengcheng.hr.dispatch.service.DispatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * App端派车申请控制器（V1.1）
 * 联盟商/公司员工申请第三方车辆接送客户，无车辆库 / 无冲突校验，单审批流。
 */
@RestController
@RequestMapping("/app/dispatch")
@RequiredArgsConstructor
@SaCheckLogin
public class AppDispatchController {

    private final DispatchService dispatchService;

    /**
     * 提交派车申请
     */
    @PostMapping("/apply")
    public Result<Long> apply(@RequestBody AppDispatchDTO dto) {
        Long userId = StpUtil.getLoginIdAsLong();
        DispatchApplyDTO applyDTO = DispatchApplyDTO.builder()
                .userId(userId)
                .useTimeStart(dto.getUseTimeStart())
                .useTimeEnd(dto.getUseTimeEnd())
                .startLocation(dto.getStartLocation())
                .endLocation(dto.getEndLocation())
                .customerName(dto.getCustomerName())
                .customerPhone(dto.getCustomerPhone())
                .customerCount(dto.getCustomerCount())
                .purpose(dto.getPurpose())
                .remark(dto.getRemark())
                .build();
        Long id = dispatchService.apply(applyDTO);
        return Result.ok(id);
    }

    /**
     * 自己的申请列表
     */
    @GetMapping("/list")
    public Result<PageResult<DispatchRequest>> list(
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "20") Long pageSize) {
        Long userId = StpUtil.getLoginIdAsLong();
        DispatchListDTO query = DispatchListDTO.builder()
                .userId(userId)
                .status(status)
                .page(page)
                .pageSize(pageSize)
                .build();
        IPage<DispatchRequest> pageResult = dispatchService.listByUser(query);
        return Result.ok(PageResult.of(pageResult));
    }

    /**
     * 申请详情
     */
    @GetMapping("/{id}")
    public Result<DispatchRequest> get(@PathVariable Long id) {
        return Result.ok(dispatchService.getDetail(id));
    }
}
