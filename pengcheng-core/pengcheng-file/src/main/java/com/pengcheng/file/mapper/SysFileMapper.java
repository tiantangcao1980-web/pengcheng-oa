package com.pengcheng.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.file.entity.SysFile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 文件信息 Mapper
 *
 * <p>数据权限说明：
 * sys_file.create_by 列为 VARCHAR(64) 存储用户名（非 user_id），
 * 当前 DataPermissionInterceptor 仅支持 BIGINT user_id 比较，
 * 因此不能直接挂 @DataScope(userAlias="create_by")。
 *
 * <p>替代方案：服务层用 {@link #listMineByUsername(String)} 显式按用户名过滤；
 * 后续若收紧到强类型权限，建议把 sys_file 的 create_by 升级成 BIGINT
 * 或新增 create_user_id 列再切换。
 */
@Mapper
public interface SysFileMapper extends BaseMapper<SysFile> {

    /**
     * 按当前用户名查询"我创建的文件"。
     */
    @Select("SELECT * FROM sys_file WHERE create_by = #{username} ORDER BY create_time DESC LIMIT 500")
    List<SysFile> listMineByUsername(@Param("username") String username);
}
