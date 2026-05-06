package com.pengcheng.hr.shift.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.hr.shift.entity.HrShift;
import org.apache.ibatis.annotations.Mapper;

/** 班次 Mapper（公共字典类，不挂 @DataScope） */
@Mapper
public interface HrShiftMapper extends BaseMapper<HrShift> {
}
