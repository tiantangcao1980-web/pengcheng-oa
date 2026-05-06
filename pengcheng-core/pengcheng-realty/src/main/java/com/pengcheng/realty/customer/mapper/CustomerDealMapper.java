package com.pengcheng.realty.customer.mapper;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.realty.customer.entity.CustomerDeal;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 客户成交记录 Mapper 接口
 * <p>
 * 数据权限规则（通过 @DataScope 注解 + DataPermissionInterceptor 自动注入 WHERE 条件）：
 * <ul>
 *   <li>驻场：仅负责项目的成交记录（通过 customer_deal.customer_id 关联 customer_project + project）</li>
 *   <li>渠道/联盟商负责人：仅本联盟商客户的成交记录（通过 customer.alliance_id 关联）</li>
 *   <li>驻场总监/渠道总监/行政总监/行政文员：全部</li>
 * </ul>
 * <p>
 * 写操作（recordDeal/updateStatus）由审批接口调用，不挂数据权限注解。
 */
@Mapper
public interface CustomerDealMapper extends BaseMapper<CustomerDeal> {

    /**
     * 分页查询客户成交记录（带数据权限过滤）
     */
    @Select("SELECT * FROM customer_deal ${ew.customSqlSegment}")
    @DataScope(projectAlias = "customer_id", allianceAlias = "(SELECT alliance_id FROM customer WHERE customer.id = customer_deal.customer_id)")
    IPage<CustomerDeal> selectPageWithScope(IPage<CustomerDeal> page,
                                            @Param(Constants.WRAPPER) Wrapper<CustomerDeal> queryWrapper);

    /**
     * 查询客户成交记录列表（带数据权限过滤）
     */
    @Select("SELECT * FROM customer_deal ${ew.customSqlSegment}")
    @DataScope(projectAlias = "customer_id", allianceAlias = "(SELECT alliance_id FROM customer WHERE customer.id = customer_deal.customer_id)")
    List<CustomerDeal> selectListWithScope(@Param(Constants.WRAPPER) Wrapper<CustomerDeal> queryWrapper);
}
