package com.pengcheng.system.project.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.project.entity.PmTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 任务 Mapper
 *
 * <p>挂 @DataScope userAlias=create_by：任务按创建人隔离。
 * Assignee 视图由 service 层叠加 OR assignee_id = ? 实现。</p>
 */
@Mapper
public interface PmTaskMapper extends BaseMapper<PmTask> {

    @DataScope(userAlias = "create_by")
    @Select("SELECT * FROM pm_task ${ew.customSqlSegment}")
    IPage<PmTask> selectScopedPage(IPage<PmTask> page,
                                   @Param(Constants.WRAPPER) Wrapper<PmTask> queryWrapper);

    @DataScope(userAlias = "create_by")
    @Select("SELECT * FROM pm_task ${ew.customSqlSegment}")
    List<PmTask> selectScopedList(@Param(Constants.WRAPPER) Wrapper<PmTask> queryWrapper);
}
