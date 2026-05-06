package com.pengcheng.system.report.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.report.entity.DailyReport;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * AI 日报 Mapper
 *
 * <p>挂 @DataScope userAlias=user_id：日报按用户隔离，部门视图由 dept_id 角色规则补充。</p>
 */
@Mapper
public interface DailyReportMapper extends BaseMapper<DailyReport> {

    @Select("SELECT * FROM sys_daily_report WHERE user_id = #{userId} AND report_date = #{reportDate}")
    DailyReport findByUserAndDate(Long userId, String reportDate);

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_daily_report ${ew.customSqlSegment}")
    IPage<DailyReport> selectScopedPage(IPage<DailyReport> page,
                                        @Param(Constants.WRAPPER) Wrapper<DailyReport> queryWrapper);

    @DataScope(userAlias = "user_id")
    @Select("SELECT * FROM sys_daily_report ${ew.customSqlSegment}")
    List<DailyReport> selectScopedList(@Param(Constants.WRAPPER) Wrapper<DailyReport> queryWrapper);
}
