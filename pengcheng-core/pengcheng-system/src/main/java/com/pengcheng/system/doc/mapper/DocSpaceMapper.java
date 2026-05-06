package com.pengcheng.system.doc.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.doc.entity.DocSpace;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 文档空间 Mapper
 *
 * <p>挂 @DataScope deptAlias=dept_id, userAlias=owner_id：
 * 文档空间按「所有人 + 部门」双维度隔离；visibility=public 的空间需 service 层叠加 OR。</p>
 */
@Mapper
public interface DocSpaceMapper extends BaseMapper<DocSpace> {

    @DataScope(deptAlias = "dept_id", userAlias = "owner_id")
    @Select("SELECT * FROM sys_doc_space ${ew.customSqlSegment}")
    IPage<DocSpace> selectScopedPage(IPage<DocSpace> page,
                                     @Param(Constants.WRAPPER) Wrapper<DocSpace> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "owner_id")
    @Select("SELECT * FROM sys_doc_space ${ew.customSqlSegment}")
    List<DocSpace> selectScopedList(@Param(Constants.WRAPPER) Wrapper<DocSpace> queryWrapper);
}
