package com.pengcheng.system.project.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.project.entity.PmProject;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 项目 Mapper
 *
 * <p>挂 @DataScope userAlias=owner_id：项目按所有人隔离，
 * 跨成员可见性由 service 层结合 pm_project_member 处理。</p>
 */
@Mapper
public interface PmProjectMapper extends BaseMapper<PmProject> {

    @DataScope(userAlias = "owner_id")
    @Select("SELECT * FROM pm_project ${ew.customSqlSegment}")
    IPage<PmProject> selectScopedPage(IPage<PmProject> page,
                                      @Param(Constants.WRAPPER) Wrapper<PmProject> queryWrapper);

    @DataScope(userAlias = "owner_id")
    @Select("SELECT * FROM pm_project ${ew.customSqlSegment}")
    List<PmProject> selectScopedList(@Param(Constants.WRAPPER) Wrapper<PmProject> queryWrapper);
}
