package com.pengcheng.realty.project.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.realty.project.entity.ProjectCommissionRule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 项目佣金规则 Mapper 接口
 * <p>
 * 数据权限规则（通过 @DataScope 注解 + DataPermissionInterceptor 自动注入 WHERE 条件）：
 * <ul>
 *   <li>驻场：仅负责项目的佣金规则（通过 project_commission_rule.project_id 关联）</li>
 *   <li>驻场总监/渠道总监/行政总监/行政文员：全部</li>
 *   <li>其他角色：拒绝访问</li>
 * </ul>
 * <p>
 * 写操作（save/saveBatch/updateById）属于审批流，不挂数据权限注解。
 */
@Mapper
public interface ProjectCommissionRuleMapper extends BaseMapper<ProjectCommissionRule> {

    /**
     * 分页查询项目佣金规则（带数据权限过滤）
     */
    @Select("SELECT * FROM project_commission_rule ${ew.customSqlSegment}")
    @DataScope(projectAlias = "project_id")
    IPage<ProjectCommissionRule> selectPageWithScope(IPage<ProjectCommissionRule> page,
                                                     @Param(Constants.WRAPPER) Wrapper<ProjectCommissionRule> queryWrapper);

    /**
     * 查询项目佣金规则列表（带数据权限过滤）
     */
    @Select("SELECT * FROM project_commission_rule ${ew.customSqlSegment}")
    @DataScope(projectAlias = "project_id")
    List<ProjectCommissionRule> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<ProjectCommissionRule> queryWrapper);
}
