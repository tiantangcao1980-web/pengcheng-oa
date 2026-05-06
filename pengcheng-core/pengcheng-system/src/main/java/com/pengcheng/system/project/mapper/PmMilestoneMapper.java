package com.pengcheng.system.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.project.entity.PmMilestone;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 里程碑 Mapper
 *
 * <p>子表无 owner / dept 列，权限通过 INNER JOIN pm_project 携带 p.owner_id，
 * 由 DataPermissionInterceptor 基于 owner_id 做行过滤。</p>
 */
@Mapper
public interface PmMilestoneMapper extends BaseMapper<PmMilestone> {

    /**
     * 数据权限受限的项目里程碑列表（按所属项目的 owner_id 隔离）。
     */
    @DataScope(userAlias = "owner_id")
    @Select("SELECT m.*, p.owner_id FROM pm_milestone m " +
            "INNER JOIN pm_project p ON m.project_id = p.id " +
            "WHERE m.project_id = #{projectId} AND m.deleted = 0 AND p.deleted = 0 " +
            "ORDER BY m.sort_order ASC, m.due_date ASC")
    List<PmMilestone> selectScopedListByProject(@Param("projectId") Long projectId);
}
