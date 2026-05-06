package com.pengcheng.hr.attendance.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.hr.attendance.entity.CompensateRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 调休申请 Mapper
 * <p>
 * 数据权限：admin/HR 主管 全量；部门主管 仅本部门；员工 仅自己。
 */
@Mapper
public interface CompensateRequestMapper extends BaseMapper<CompensateRequest> {

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT c.*, u.dept_id AS dept_id, c.user_id AS user_id FROM realty_compensate_request c " +
            "LEFT JOIN sys_user u ON c.user_id = u.id " +
            "WHERE c.deleted = 0 ${ew.customSqlSegment}")
    IPage<CompensateRequest> selectPageWithScope(IPage<CompensateRequest> page,
                                                 @Param(Constants.WRAPPER) Wrapper<CompensateRequest> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "user_id")
    @Select("SELECT c.*, u.dept_id AS dept_id, c.user_id AS user_id FROM realty_compensate_request c " +
            "LEFT JOIN sys_user u ON c.user_id = u.id " +
            "WHERE c.deleted = 0 ${ew.customSqlSegment}")
    List<CompensateRequest> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<CompensateRequest> queryWrapper);
}
