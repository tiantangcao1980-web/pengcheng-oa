package com.pengcheng.system.smarttable.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.smarttable.entity.SmartTableField;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 智能表格字段 Mapper
 *
 * <p>子表本身无 owner / dept 列，权限通过 INNER JOIN smart_table 携带 t.owner_id / t.dept_id，
 * 由 DataPermissionInterceptor 过滤外层 SELECT。</p>
 */
@Mapper
public interface SmartTableFieldMapper extends BaseMapper<SmartTableField> {

    /**
     * 数据权限受限查询：通过 INNER JOIN smart_table 把 owner_id / dept_id 暴露出来，
     * 让 @DataScope 拦截器能基于 owner_id / dept_id 做行过滤。
     */
    @DataScope(deptAlias = "dept_id", userAlias = "owner_id")
    @Select("SELECT f.*, t.owner_id, t.dept_id FROM smart_table_field f " +
            "INNER JOIN smart_table t ON f.table_id = t.id " +
            "WHERE f.table_id = #{tableId} AND t.deleted = 0 " +
            "ORDER BY f.sort_order ASC")
    List<SmartTableField> selectScopedListByTable(@Param("tableId") Long tableId);
}
