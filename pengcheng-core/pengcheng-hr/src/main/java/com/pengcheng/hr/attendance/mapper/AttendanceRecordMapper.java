package com.pengcheng.hr.attendance.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.attendance.entity.AttendanceRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 考勤记录 Mapper
 * <p>
 * 数据权限：admin/HR 主管 全量；部门主管 仅本部门；员工 仅自己。
 */
@Mapper
public interface AttendanceRecordMapper extends BaseMapper<AttendanceRecord> {

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT a.*, u.dept_id AS dept_id, a.user_id AS user_id FROM attendance_record a " +
            "LEFT JOIN sys_user u ON a.user_id = u.id " +
            "WHERE a.deleted = 0 ${ew.customSqlSegment}")
    IPage<AttendanceRecord> selectPageWithScope(IPage<AttendanceRecord> page,
                                                @Param(Constants.WRAPPER) Wrapper<AttendanceRecord> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT a.*, u.dept_id AS dept_id, a.user_id AS user_id FROM attendance_record a " +
            "LEFT JOIN sys_user u ON a.user_id = u.id " +
            "WHERE a.deleted = 0 ${ew.customSqlSegment}")
    List<AttendanceRecord> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<AttendanceRecord> queryWrapper);
}
