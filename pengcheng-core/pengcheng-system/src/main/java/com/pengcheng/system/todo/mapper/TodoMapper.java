package com.pengcheng.system.todo.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.todo.entity.Todo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 待办事项 Mapper
 *
 * <p>挂 @DataScope userAlias=user_id：待办按用户隔离（私人待办）。</p>
 */
@Mapper
public interface TodoMapper extends BaseMapper<Todo> {

    @Select("SELECT COUNT(*) FROM sys_todo WHERE user_id = #{userId} AND status IN (0, 1)")
    int countPending(Long userId);

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_todo ${ew.customSqlSegment}")
    IPage<Todo> selectScopedPage(IPage<Todo> page,
                                 @Param(Constants.WRAPPER) Wrapper<Todo> queryWrapper);

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_todo ${ew.customSqlSegment}")
    List<Todo> selectScopedList(@Param(Constants.WRAPPER) Wrapper<Todo> queryWrapper);
}
