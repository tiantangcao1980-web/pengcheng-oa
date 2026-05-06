package com.pengcheng.system.project.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.project.entity.PmProjectMember;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 项目成员 Mapper
 *
 * <p>挂 @DataScope userAlias=user_id：成员关联按用户隔离，
 * 防止跨项目枚举其他人的项目身份。</p>
 */
@Mapper
public interface PmProjectMemberMapper extends BaseMapper<PmProjectMember> {

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM pm_project_member ${ew.customSqlSegment}")
    IPage<PmProjectMember> selectScopedPage(IPage<PmProjectMember> page,
                                            @Param(Constants.WRAPPER) Wrapper<PmProjectMember> queryWrapper);

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM pm_project_member ${ew.customSqlSegment}")
    List<PmProjectMember> selectScopedList(@Param(Constants.WRAPPER) Wrapper<PmProjectMember> queryWrapper);
}
