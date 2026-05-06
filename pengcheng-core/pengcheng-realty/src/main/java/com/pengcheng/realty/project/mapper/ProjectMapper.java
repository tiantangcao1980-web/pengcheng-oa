package com.pengcheng.realty.project.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.realty.project.entity.Project;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 代理项目 Mapper 接口
 * <p>
 * 数据权限规则（通过 @DataScope 注解 + DataPermissionInterceptor 自动注入 WHERE 条件）：
 * <ul>
 *   <li>驻场：仅负责项目（projectAlias 走 project.id）</li>
 *   <li>渠道/联盟商负责人：通常不查项目，遇到时通过 alliance 关联或拒绝访问</li>
 *   <li>驻场总监/渠道总监/行政总监/行政文员：全部</li>
 * </ul>
 * <p>
 * 仅查询方法挂注解；写操作（insert/update/deleteById）不依赖数据权限。
 */
@Mapper
public interface ProjectMapper extends BaseMapper<Project> {

    /**
     * 分页查询项目列表（带数据权限过滤）
     */
    @Select("SELECT * FROM project ${ew.customSqlSegment}")
    @DataScope(projectAlias = "id")
    IPage<Project> selectPageWithScope(IPage<Project> page, @Param(Constants.WRAPPER) Wrapper<Project> queryWrapper);

    /**
     * 查询项目列表（带数据权限过滤）
     */
    @Select("SELECT * FROM project ${ew.customSqlSegment}")
    @DataScope(projectAlias = "id")
    List<Project> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<Project> queryWrapper);
}
