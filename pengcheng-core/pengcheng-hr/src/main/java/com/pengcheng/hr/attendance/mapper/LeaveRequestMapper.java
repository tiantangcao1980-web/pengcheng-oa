package com.pengcheng.hr.attendance.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.attendance.entity.LeaveRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 请假申请 Mapper
 * <p>
 * 数据权限：admin/HR 主管 全量；部门主管 仅本部门；员工 仅自己。
 */
@Mapper
public interface LeaveRequestMapper extends BaseMapper<LeaveRequest> {

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT l.*, u.dept_id AS dept_id, l.user_id AS user_id FROM leave_request l " +
            "LEFT JOIN sys_user u ON l.user_id = u.id " +
            "WHERE l.deleted = 0 ${ew.customSqlSegment}")
    IPage<LeaveRequest> selectPageWithScope(IPage<LeaveRequest> page,
                                            @Param(Constants.WRAPPER) Wrapper<LeaveRequest> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT l.*, u.dept_id AS dept_id, l.user_id AS user_id FROM leave_request l " +
            "LEFT JOIN sys_user u ON l.user_id = u.id " +
            "WHERE l.deleted = 0 ${ew.customSqlSegment}")
    List<LeaveRequest> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<LeaveRequest> queryWrapper);
}
