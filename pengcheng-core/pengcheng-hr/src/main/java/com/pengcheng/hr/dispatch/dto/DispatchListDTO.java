package com.pengcheng.hr.dispatch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 派车申请列表查询参数 DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DispatchListDTO {

    /** 申请人ID（必填，由 Controller 从登录态注入） */
    private Long userId;

    /** 状态筛选：0=待审批 1=通过 2=驳回；为空表示不限 */
    private Integer status;

    /** 页码，从 1 开始 */
    private Long page;

    /** 每页大小 */
    private Long pageSize;
}
