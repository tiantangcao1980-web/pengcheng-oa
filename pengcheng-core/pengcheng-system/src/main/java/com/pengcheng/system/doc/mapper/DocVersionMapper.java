package com.pengcheng.system.doc.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.doc.entity.DocVersion;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 文档版本 Mapper
 *
 * <p>挂 @DataScope userAlias=editor_id：版本记录按编辑者隔离。
 * 注意：版本可见性应受所属文档的可见性约束，由 service 层先校验 docId。</p>
 */
@Mapper
public interface DocVersionMapper extends BaseMapper<DocVersion> {

    @DataScope(userAlias = "editor_id")
    @Select("SELECT * FROM sys_doc_version ${ew.customSqlSegment}")
    IPage<DocVersion> selectScopedPage(IPage<DocVersion> page,
                                       @Param(Constants.WRAPPER) Wrapper<DocVersion> queryWrapper);

    @DataScope(userAlias = "editor_id")
    @Select("SELECT * FROM sys_doc_version ${ew.customSqlSegment}")
    List<DocVersion> selectScopedList(@Param(Constants.WRAPPER) Wrapper<DocVersion> queryWrapper);
}
