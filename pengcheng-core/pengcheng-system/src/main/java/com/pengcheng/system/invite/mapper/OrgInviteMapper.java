package com.pengcheng.system.invite.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.invite.entity.OrgInvite;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 组织邀请 Mapper
 *
 * <p>挂 @DataScope deptAlias=dept_id, userAlias=create_by：
 * 邀请按部门 + 创建人双维度隔离，防止跨部门枚举邀请邮箱 / 手机号；
 * 受邀人本人查询自己的邀请由 service 层用 acceptedUserId / inviteCode 入口处理（不走 scoped 接口）。</p>
 */
@Mapper
public interface OrgInviteMapper extends BaseMapper<OrgInvite> {

    @DataScope(deptAlias = "dept_id", userAlias = "create_by")
    @Select("SELECT * FROM sys_org_invite ${ew.customSqlSegment}")
    IPage<OrgInvite> selectScopedPage(IPage<OrgInvite> page,
                                      @Param(Constants.WRAPPER) Wrapper<OrgInvite> queryWrapper);

    @DataScope(deptAlias = "dept_id", userAlias = "create_by")
    @Select("SELECT * FROM sys_org_invite ${ew.customSqlSegment}")
    List<OrgInvite> selectScopedList(@Param(Constants.WRAPPER) Wrapper<OrgInvite> queryWrapper);
}
