package com.pengcheng.system.search.mapper;

import com.pengcheng.common.annotation.DataScope;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

/**
 * 搜索历史与热门搜索
 *
 * <p>挂 @DataScope userAlias=user_id：搜索历史按用户隔离（个人轨迹）；
 * 热门搜索 sys_search_hot 是聚合统计表，不挂数据权限。</p>
 */
@Mapper
public interface SearchHistoryMapper {

    @Insert("INSERT INTO sys_search_history (user_id, keyword, scope, result_count) VALUES (#{userId}, #{keyword}, #{scope}, #{resultCount})")
    void saveHistory(@Param("userId") Long userId, @Param("keyword") String keyword, @Param("scope") String scope, @Param("resultCount") int resultCount);

    @Select("SELECT keyword FROM sys_search_history WHERE user_id = #{userId} GROUP BY keyword ORDER BY MAX(created_at) DESC LIMIT #{limit}")
    List<String> getRecentKeywords(@Param("userId") Long userId, @Param("limit") int limit);

    @Insert("INSERT INTO sys_search_hot (keyword, search_count, last_searched_at) VALUES (#{keyword}, 1, NOW()) ON DUPLICATE KEY UPDATE search_count = search_count + 1, last_searched_at = NOW()")
    void incrementHotSearch(@Param("keyword") String keyword);

    @Select("SELECT keyword, search_count AS searchCount FROM sys_search_hot ORDER BY search_count DESC LIMIT #{limit}")
    List<Map<String, Object>> getHotSearches(@Param("limit") int limit);

    /**
     * 数据权限受限的搜索历史列表（按 user_id 隔离）。
     * 用于审计 / 跨用户调试，普通用户只看自己的，admin 看全部。
     */
    @DataScope(userAlias = "user_id")
    @Select("SELECT user_id AS userId, keyword, scope, result_count AS resultCount, created_at AS createdAt " +
            "FROM sys_search_history ORDER BY created_at DESC LIMIT #{limit}")
    List<Map<String, Object>> selectScopedHistory(@Param("limit") int limit);
}
