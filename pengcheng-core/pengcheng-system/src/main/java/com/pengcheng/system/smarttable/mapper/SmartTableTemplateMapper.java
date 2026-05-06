package com.pengcheng.system.smarttable.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.system.smarttable.entity.SmartTableTemplate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 智能表格模板 Mapper
 *
 * <p>权限模型：模板表无 owner / dept / create_by 列，属于「公共资源」语义；
 * 内置模板（built_in=1）全员可读，自定义模板（built_in=0）需 service 层校验。
 * 因此本 Mapper <strong>不挂 @DataScope</strong>（参考 SceneTemplateMapper 处理方式），
 * 而是通过 {@link #selectByBuiltIn(boolean)} / {@link #selectByCategory(String)}
 * 显式表达可见性，并由 service 层叠加创建人校验。</p>
 *
 * <p>未来若需要按用户隔离自定义模板，需先通过 Flyway 增列 create_by / dept_id，
 * 然后再切到 @DataScope。</p>
 */
@Mapper
public interface SmartTableTemplateMapper extends BaseMapper<SmartTableTemplate> {

    /**
     * 仅返回内置模板（built_in=1）。
     * 内置模板属公共可读资源，不受数据权限拦截。
     */
    @Select("SELECT * FROM smart_table_template WHERE built_in = 1 ORDER BY usage_count DESC")
    List<SmartTableTemplate> selectBuiltInList();

    /**
     * 按分类查询所有可见模板（含内置 + 自定义）。
     * 自定义模板的所属用户隔离需 service 层在 wrapper 中追加 creator_id 条件。
     */
    @Select("SELECT * FROM smart_table_template WHERE category = #{category} ORDER BY built_in DESC, usage_count DESC")
    List<SmartTableTemplate> selectByCategory(@Param("category") String category);
}
