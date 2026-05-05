package com.pengcheng.hr.dispatch.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.pengcheng.common.entity.BaseEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 派车申请实体（V1.1）
 * 联盟商/公司员工申请第三方车辆接送客户，无车辆库 / 无冲突校验，单审批流。
 *
 * 状态值：
 *   0 = 待审批
 *   1 = 通过
 *   2 = 驳回
 *
 * MyBatis-Plus 默认下划线转驼峰：dispatch_request 表与字段无需 @TableField。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("dispatch_request")
public class DispatchRequest extends BaseEntity {

    /** 申请人ID */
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

    /** 审批状态：0=待审批 1=通过 2=驳回 */
    private Integer status;

    /** 审批人ID */
    private Long approverId;

    /** 审批时间 */
    private LocalDateTime approveTime;

    /** 审批意见 */
    private String approveRemark;
}
