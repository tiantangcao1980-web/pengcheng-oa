package com.pengcheng.realty.commission.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 佣金自动结算失败台账。
 * <p>不继承 BaseEntity（无 deleted 字段），便于被月末 cron 反复 upsert。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("commission_create_failed")
public class CommissionCreateFailed {

    @TableId
    private Long id;

    private Long dealId;

    private String batchNo;

    private String failureReason;

    private LocalDateTime lastAttemptAt;

    private Integer attemptCount;

    /** 0=未修复 1=已生成佣金 */
    private Integer resolved;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
