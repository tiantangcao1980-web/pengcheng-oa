package com.pengcheng.hr.dispatch.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pengcheng.hr.dispatch.dto.DispatchApplyDTO;
import com.pengcheng.hr.dispatch.dto.DispatchListDTO;
import com.pengcheng.hr.dispatch.entity.DispatchRequest;
import com.pengcheng.hr.dispatch.mapper.DispatchRequestMapper;
import com.pengcheng.hr.dispatch.service.DispatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 派车申请服务实现（V1.1）
 */
@Service
@RequiredArgsConstructor
public class DispatchServiceImpl implements DispatchService {

    private final DispatchRequestMapper dispatchRequestMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long apply(DispatchApplyDTO dto) {
        if (dto.getUserId() == null) {
            throw new IllegalArgumentException("申请人ID不能为空");
        }
        if (dto.getUseTimeStart() == null || dto.getUseTimeEnd() == null) {
            throw new IllegalArgumentException("用车起止时间不能为空");
        }
        if (!dto.getUseTimeStart().isBefore(dto.getUseTimeEnd())) {
            throw new IllegalArgumentException("用车开始时间必须早于结束时间");
        }
        if (dto.getStartLocation() == null || dto.getStartLocation().isBlank()) {
            throw new IllegalArgumentException("起点不能为空");
        }
        if (dto.getEndLocation() == null || dto.getEndLocation().isBlank()) {
            throw new IllegalArgumentException("终点不能为空");
        }

        DispatchRequest entity = DispatchRequest.builder()
                .userId(dto.getUserId())
                .useTimeStart(dto.getUseTimeStart())
                .useTimeEnd(dto.getUseTimeEnd())
                .startLocation(dto.getStartLocation())
                .endLocation(dto.getEndLocation())
                .customerName(dto.getCustomerName())
                .customerPhone(dto.getCustomerPhone())
                .customerCount(dto.getCustomerCount() == null ? 1 : dto.getCustomerCount())
                .purpose(dto.getPurpose())
                .remark(dto.getRemark())
                .status(STATUS_PENDING)
                .build();
        dispatchRequestMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public IPage<DispatchRequest> listByUser(DispatchListDTO query) {
        if (query.getUserId() == null) {
            throw new IllegalArgumentException("申请人ID不能为空");
        }
        long pageNum = query.getPage() == null || query.getPage() < 1 ? 1L : query.getPage();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1 ? 20L : query.getPageSize();
        Page<DispatchRequest> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<DispatchRequest> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DispatchRequest::getUserId, query.getUserId());
        if (query.getStatus() != null) {
            wrapper.eq(DispatchRequest::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(DispatchRequest::getCreateTime);
        return dispatchRequestMapper.selectPage(page, wrapper);
    }

    @Override
    public DispatchRequest getDetail(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("ID不能为空");
        }
        DispatchRequest entity = dispatchRequestMapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("派车申请不存在");
        }
        return entity;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, Long approverId, Boolean approved, String approveRemark) {
        if (id == null) {
            throw new IllegalArgumentException("ID不能为空");
        }
        if (approverId == null) {
            throw new IllegalArgumentException("审批人ID不能为空");
        }
        if (approved == null) {
            throw new IllegalArgumentException("审批结果不能为空");
        }
        DispatchRequest entity = dispatchRequestMapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("派车申请不存在");
        }
        if (entity.getStatus() == null || entity.getStatus() != STATUS_PENDING) {
            throw new IllegalStateException("该申请已完成审批，不可重复操作");
        }
        entity.setStatus(approved ? STATUS_APPROVED : STATUS_REJECTED);
        entity.setApproverId(approverId);
        entity.setApproveTime(LocalDateTime.now());
        entity.setApproveRemark(approveRemark);
        dispatchRequestMapper.updateById(entity);
    }
}
