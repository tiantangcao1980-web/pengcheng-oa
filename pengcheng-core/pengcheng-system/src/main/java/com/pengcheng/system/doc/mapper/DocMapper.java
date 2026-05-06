package com.pengcheng.system.doc.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.doc.entity.Doc;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 文档 Mapper
 *
 * <p>挂 @DataScope userAlias=creator_id：文档按创建人隔离。
 * 跨空间共享通过 sys_doc_space.visibility（service 层）处理。</p>
 */
@Mapper
public interface DocMapper extends BaseMapper<Doc> {

    /**
     * 全文搜索：保留无 @DataScope（service 层会先校验 spaceId 可见性，
     * 直接挂 fail-closed 会导致空间内非作者的合法成员搜不到）。
     */
    @Select("SELECT * FROM sys_doc WHERE deleted = 0 AND MATCH(title, content) AGAINST(#{keyword} IN BOOLEAN MODE) AND space_id = #{spaceId} LIMIT #{limit}")
    List<Doc> searchInSpace(Long spaceId, String keyword, int limit);

    @DataScope(userAlias = "creator_id")
    @Select("SELECT * FROM sys_doc ${ew.customSqlSegment}")
    IPage<Doc> selectScopedPage(IPage<Doc> page,
                                @Param(Constants.WRAPPER) Wrapper<Doc> queryWrapper);

    @DataScope(userAlias = "creator_id")
    @Select("SELECT * FROM sys_doc ${ew.customSqlSegment}")
    List<Doc> selectScopedList(@Param(Constants.WRAPPER) Wrapper<Doc> queryWrapper);
}
