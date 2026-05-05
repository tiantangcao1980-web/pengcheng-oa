package com.pengcheng.hr.dispatch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 派车申请请求 DTO（用于 Service.apply 入参）
 * 字段契约见 V1.1 文档。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DispatchApplyDTO {

    /** 申请人ID（由 Controller 从登录态注入，前端无需传） */
    private Long userId;

    /** 用车开始时间 */
    private LocalDateTime useTimeStart;

    /** 用车结束时间 */
    private LocalDateTime useTimeEnd;

    /** 起点 */
    private String startLocation;

    /** 终点 */
    private String endLocation;

    /** 客户姓名（可脱敏） */
    private String customerName;

    /** 客户手机号 */
    private String customerPhone;

    /** 乘车人数 */
    private Integer customerCount;

    /** 用车事由（带看/接机/送站/其他） */
    private String purpose;

    /** 备注 */
    private String remark;
}
