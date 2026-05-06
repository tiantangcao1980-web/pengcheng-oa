package com.pengcheng.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.file.entity.SysFileGroup;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 文件分组 Mapper
 *
 * <p>数据权限说明：与 {@link SysFileMapper} 同源问题——sys_file_group.create_by 是
 * VARCHAR 用户名而非 BIGINT user_id，不能挂 @DataScope。建议在服务层做用户名过滤。
 */
@Mapper
public interface SysFileGroupMapper extends BaseMapper<SysFileGroup> {

    /**
     * 查询所有分组并统计文件数量
     */
    @Select("""
        SELECT g.*, 
               (SELECT COUNT(*) FROM sys_file f WHERE f.group_id = g.id) as file_count
        FROM sys_file_group g 
        ORDER BY g.sort ASC, g.id ASC
    """)
    List<SysFileGroup> selectListWithFileCount();

    /**
     * 获取未分组文件数量
     */
    @Select("SELECT COUNT(*) FROM sys_file WHERE group_id IS NULL")
    Integer selectUngroupedFileCount();
}
