package com.pengcheng.hr.employee.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.employee.entity.EmployeeChange;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 人事异动 Mapper
 * <p>
 * 数据权限规则（@DataScope + DataPermissionInterceptor）：
 * <ul>
 *   <li>admin → 全公司</li>
 *   <li>HR 主管 / 部门主管 → 仅本部门员工的异动</li>
 *   <li>普通员工 → 仅自己的异动 (userAlias = user_id)</li>
 * </ul>
 */
@Mapper
public interface EmployeeChangeMapper extends BaseMapper<EmployeeChange> {

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT c.*, u.dept_id AS dept_id, c.user_id AS user_id FROM hr_employee_change c " +
            "LEFT JOIN sys_user u ON c.user_id = u.id " +
            "WHERE c.deleted = 0 ${ew.customSqlSegment}")
    IPage<EmployeeChange> selectPageWithScope(IPage<EmployeeChange> page,
                                              @Param(Constants.WRAPPER) Wrapper<EmployeeChange> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT c.*, u.dept_id AS dept_id, c.user_id AS user_id FROM hr_employee_change c " +
            "LEFT JOIN sys_user u ON c.user_id = u.id " +
            "WHERE c.deleted = 0 ${ew.customSqlSegment}")
    List<EmployeeChange> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<EmployeeChange> queryWrapper);
}
