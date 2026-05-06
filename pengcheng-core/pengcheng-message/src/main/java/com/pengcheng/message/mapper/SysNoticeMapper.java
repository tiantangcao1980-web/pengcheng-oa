package com.pengcheng.message.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.message.entity.SysNotice;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 系统通知 Mapper
 *
 * <p>数据权限：通知的归属是 create_by（发布者）+ status=1 全员可见。挂 @DataScope 后
 * 列表 API 自动按"我发布的"过滤；管理后台审计场景（admin）不会被过滤。
 * 用户接收侧的通知关系另在 sys_user_notice 维护，不在此处过滤。
 */
@Mapper
public interface SysNoticeMapper extends BaseMapper<SysNotice> {

    @DataScope(userAlias = "create_by")
    @Select("SELECT * FROM sys_notice WHERE deleted = 0 ORDER BY create_time DESC LIMIT 200")
    List<SysNotice> listMine();
}
