package com.pengcheng.hr.performance.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.performance.entity.KpiScore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * KPI 评分 Mapper
 * <p>
 * 数据权限：admin/HR 总监 全量；部门主管 仅本部门；员工 仅自己。
 */
@Mapper
public interface KpiScoreMapper extends BaseMapper<KpiScore> {

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT s.*, u.dept_id AS dept_id, s.user_id AS user_id FROM hr_kpi_score s " +
            "LEFT JOIN sys_user u ON s.user_id = u.id " +
            "WHERE s.deleted = 0 ${ew.customSqlSegment}")
    IPage<KpiScore> selectPageWithScope(IPage<KpiScore> page,
                                        @Param(Constants.WRAPPER) Wrapper<KpiScore> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT s.*, u.dept_id AS dept_id, s.user_id AS user_id FROM hr_kpi_score s " +
            "LEFT JOIN sys_user u ON s.user_id = u.id " +
            "WHERE s.deleted = 0 ${ew.customSqlSegment}")
    List<KpiScore> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<KpiScore> queryWrapper);
}
