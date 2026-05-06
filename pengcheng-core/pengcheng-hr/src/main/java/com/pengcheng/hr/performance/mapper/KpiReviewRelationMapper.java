package com.pengcheng.hr.performance.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.performance.entity.KpiReviewRelation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 360 评估关系 Mapper（被评估人 + 评估人/上级）
 * <p>
 * 数据权限：评估人维度精确隔离 — userAlias = manager_id（评估人）。
 * Service 层会进一步用 userId 过滤被评估人范围。
 */
@Mapper
public interface KpiReviewRelationMapper extends BaseMapper<KpiReviewRelation> {

    /**
     * 评估人精确数据权限：仅查到 reviewer = 当前用户的关系记录
     */
    @DataScope(userAlias = "manager_id")
    @Select("SELECT r.*, r.manager_id AS manager_id FROM kpi_review_relation r " +
            "WHERE 1=1 ${ew.customSqlSegment}")
    IPage<KpiReviewRelation> selectPageWithScope(IPage<KpiReviewRelation> page,
                                                 @Param(Constants.WRAPPER) Wrapper<KpiReviewRelation> queryWrapper);

    @DataScope(userAlias = "manager_id")
    @Select("SELECT r.*, r.manager_id AS manager_id FROM kpi_review_relation r " +
            "WHERE 1=1 ${ew.customSqlSegment}")
    List<KpiReviewRelation> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<KpiReviewRelation> queryWrapper);
}
