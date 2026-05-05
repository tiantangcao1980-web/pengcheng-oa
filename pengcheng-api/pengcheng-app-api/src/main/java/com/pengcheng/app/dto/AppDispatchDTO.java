package com.pengcheng.app.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 派车申请请求 DTO（App 端入参）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppDispatchDTO {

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
