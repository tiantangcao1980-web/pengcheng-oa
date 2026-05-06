package com.pengcheng.system.smarttable.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.smarttable.entity.SmartTable;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 智能表格 Mapper
 *
 * <p>挂 @DataScope：智能表格按「创建人 + 部门」隔离（owner_id + dept_id），
 * 防止跨部门 / 跨用户列出他人私人表。</p>
 */
@Mapper
public interface SmartTableMapper extends BaseMapper<SmartTable> {

    /**
     * 数据权限分页查询智能表格列表（受 DataPermissionInterceptor 拦截过滤）
     */
    @DataScope(deptAlias = "dept_id", userAlias = "owner_id")
    @Select("SELECT * FROM smart_table ${ew.customSqlSegment}")
    IPage<SmartTable> selectScopedPage(IPage<SmartTable> page,
                                       @Param(Constants.WRAPPER) Wrapper<SmartTable> queryWrapper);

    /**
     * 数据权限列表查询（受 DataPermissionInterceptor 拦截过滤）
     */
    @DataScope(deptAlias = "dept_id", userAlias = "owner_id")
    @Select("SELECT * FROM smart_table ${ew.customSqlSegment}")
    List<SmartTable> selectScopedList(@Param(Constants.WRAPPER) Wrapper<SmartTable> queryWrapper);
}
