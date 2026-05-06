package com.pengcheng.system.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.project.entity.PmProjectStatusColumn;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 项目看板状态列配置 Mapper（V24）
 *
 * <p>子表无 owner / dept 列，权限通过 INNER JOIN pm_project 携带 p.owner_id。</p>
 */
@Mapper
public interface PmProjectStatusColumnMapper extends BaseMapper<PmProjectStatusColumn> {

    /**
     * 数据权限受限的项目看板列配置（按所属项目的 owner_id 隔离）。
     */
    @DataScope(userAlias = "owner_id")
    @Select("SELECT c.*, p.owner_id FROM pm_project_status_column c " +
            "INNER JOIN pm_project p ON c.project_id = p.id " +
            "WHERE c.project_id = #{projectId} AND c.deleted = 0 AND p.deleted = 0 " +
            "ORDER BY c.sort_order ASC")
    List<PmProjectStatusColumn> selectScopedListByProject(@Param("projectId") Long projectId);
}
