package com.pengcheng.hr.dispatch.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pengcheng.hr.dispatch.dto.DispatchApplyDTO;
import com.pengcheng.hr.dispatch.dto.DispatchListDTO;
import com.pengcheng.hr.dispatch.entity.DispatchRequest;

/**
 * 派车申请服务（V1.1）
 * 单审批流，无车辆库 / 无冲突校验。
 */
public interface DispatchService {

    /** 状态：待审批 */
    int STATUS_PENDING = 0;
    /** 状态：通过 */
    int STATUS_APPROVED = 1;
    /** 状态：驳回 */
    int STATUS_REJECTED = 2;

    /**
     * 提交派车申请
     * @return 申请记录ID
     */
    Long apply(DispatchApplyDTO dto);

    /**
     * 申请人自己的申请列表（分页）
     */
    IPage<DispatchRequest> listByUser(DispatchListDTO query);

    /**
     * 详情查询
     */
    DispatchRequest getDetail(Long id);

    /**
     * 审批（通过 / 驳回）
     * @param id 申请ID
     * @param approverId 审批人ID
     * @param approved true=通过 false=驳回
     * @param approveRemark 审批意见
     */
    void approve(Long id, Long approverId, Boolean approved, String approveRemark);
}
