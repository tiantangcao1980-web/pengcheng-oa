package com.pengcheng.system.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.project.entity.PmTaskDependency;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 任务依赖 Mapper
 *
 * <p>子表无 owner / dept 列，权限通过两次 INNER JOIN pm_task -> pm_project
 * 携带 p.owner_id，由 DataPermissionInterceptor 基于 owner_id 做行过滤。</p>
 */
@Mapper
public interface PmTaskDependencyMapper extends BaseMapper<PmTaskDependency> {

    /**
     * 数据权限受限的任务依赖列表（按所属项目的 owner_id 隔离）。
     */
    @DataScope(userAlias = "owner_id")
    @Select("SELECT d.*, p.owner_id FROM pm_task_dependency d " +
            "INNER JOIN pm_task t ON d.task_id = t.id " +
            "INNER JOIN pm_project p ON t.project_id = p.id " +
            "WHERE d.task_id = #{taskId} AND t.deleted = 0 AND p.deleted = 0")
    List<PmTaskDependency> selectScopedListByTask(@Param("taskId") Long taskId);
}
