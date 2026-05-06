package com.pengcheng.hr.employee.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.employee.entity.EmployeeProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 员工档案 Mapper
 * <p>
 * 数据权限规则（通过 @DataScope 注解 + DataPermissionInterceptor 自动注入 WHERE 条件）：
 * <ul>
 *   <li>admin → 全公司</li>
 *   <li>本部门 → 仅查本部门员工档案（通过联表 sys_user 取 dept_id）</li>
 *   <li>越权用户 → DENY</li>
 * </ul>
 * <p>
 * 注意：BaseMapper 派生方法（selectList/selectOne/selectPage）无法挂 @DataScope 注解，
 * 需要数据隔离的查询场景请使用此处的自定义方法。
 * 拦截器会包裹 SQL 为 {@code SELECT * FROM (originalSql) WHERE filter}，
 * 因此内层 SELECT 必须把 dept_id / user_id 投影出来。
 */
@Mapper
public interface EmployeeProfileMapper extends BaseMapper<EmployeeProfile> {

    /**
     * 部门级数据权限分页查询员工档案
     * <p>
     * 内层 SELECT 已将 sys_user.dept_id 投影出来，配合
     * {@code @DataScope(deptAlias = "dept_id")} 让拦截器在外层 WHERE 注入部门隔离。
     */
    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT p.*, u.dept_id AS dept_id, p.user_id AS user_id FROM hr_employee_profile p " +
            "LEFT JOIN sys_user u ON p.user_id = u.id " +
            "WHERE p.deleted = 0 ${ew.customSqlSegment}")
    IPage<EmployeeProfile> selectPageWithScope(IPage<EmployeeProfile> page,
                                               @Param(Constants.WRAPPER) Wrapper<EmployeeProfile> queryWrapper);

    /**
     * 部门级数据权限列表查询
     */
    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT p.*, u.dept_id AS dept_id, p.user_id AS user_id FROM hr_employee_profile p " +
            "LEFT JOIN sys_user u ON p.user_id = u.id " +
            "WHERE p.deleted = 0 ${ew.customSqlSegment}")
    List<EmployeeProfile> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<EmployeeProfile> queryWrapper);
}
