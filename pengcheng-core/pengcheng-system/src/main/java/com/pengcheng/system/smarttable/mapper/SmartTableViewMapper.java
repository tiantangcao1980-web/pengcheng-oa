package com.pengcheng.system.smarttable.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.smarttable.entity.SmartTableView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 智能表格视图 Mapper
 *
 * <p>视图无 owner / dept 列，权限通过 INNER JOIN smart_table 携带 t.owner_id / t.dept_id。</p>
 */
@Mapper
public interface SmartTableViewMapper extends BaseMapper<SmartTableView> {

    @DataScope(deptAlias = "dept_id", userAlias = "owner_id")
    @Select("SELECT v.*, t.owner_id, t.dept_id FROM smart_table_view v " +
            "INNER JOIN smart_table t ON v.table_id = t.id " +
            "WHERE v.table_id = #{tableId} AND t.deleted = 0 " +
            "ORDER BY v.sort_order ASC")
    List<SmartTableView> selectScopedListByTable(@Param("tableId") Long tableId);
}
