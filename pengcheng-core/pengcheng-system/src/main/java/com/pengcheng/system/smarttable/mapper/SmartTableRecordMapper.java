package com.pengcheng.system.smarttable.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.smarttable.entity.SmartTableRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 智能表格记录 Mapper
 *
 * <p>挂 @DataScope userAlias=creator_id：智能表格行数据按「记录创建人」隔离。
 * 注意：表本身的 owner / dept 隔离由 SmartTableMapper 完成；记录层进一步限制创建人。</p>
 */
@Mapper
public interface SmartTableRecordMapper extends BaseMapper<SmartTableRecord> {

    @DataScope(userAlias = "creator_id")
    @Select("SELECT * FROM smart_table_record ${ew.customSqlSegment}")
    IPage<SmartTableRecord> selectScopedPage(IPage<SmartTableRecord> page,
                                             @Param(Constants.WRAPPER) Wrapper<SmartTableRecord> queryWrapper);

    @DataScope(userAlias = "creator_id")
    @Select("SELECT * FROM smart_table_record ${ew.customSqlSegment}")
    List<SmartTableRecord> selectScopedList(@Param(Constants.WRAPPER) Wrapper<SmartTableRecord> queryWrapper);
}
