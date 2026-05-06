package com.pengcheng.system.meeting.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.meeting.entity.MeetingFile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 会议文件 Mapper
 *
 * <p>挂 @DataScope userAlias=uploader_id：会议附件按上传人隔离。
 * 注意：实际可见性还应受会议参与者权限约束（service 层处理）。</p>
 */
@Mapper
public interface MeetingFileMapper extends BaseMapper<MeetingFile> {

    @DataScope(userAlias = "uploader_id")
    @Select("SELECT * FROM meeting_file ${ew.customSqlSegment}")
    IPage<MeetingFile> selectScopedPage(IPage<MeetingFile> page,
                                        @Param(Constants.WRAPPER) Wrapper<MeetingFile> queryWrapper);

    @DataScope(userAlias = "uploader_id")
    @Select("SELECT * FROM meeting_file ${ew.customSqlSegment}")
    List<MeetingFile> selectScopedList(@Param(Constants.WRAPPER) Wrapper<MeetingFile> queryWrapper);
}
