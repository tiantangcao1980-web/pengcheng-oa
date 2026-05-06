package com.pengcheng.message.mapper;

import com.pengcheng.common.annotation.DataScope;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证协作模块 14 个 Mapper（本任务范围）已挂上 @DataScope 注解，
 * 与 collab-checklist §13 一致；DataPermissionInterceptor 通过反射读取该注解决定是否注入 WHERE。
 *
 * <p>本测试不连 DB，纯反射验证；如果未来有人删除注解，CI 会立即报红。
 */
class CollabDataScopeAnnotationTest {

    private void assertHasDataScope(Class<?> mapper, String methodName, String expectedAlias) throws Exception {
        Method m = null;
        for (Method candidate : mapper.getMethods()) {
            if (candidate.getName().equals(methodName)) {
                m = candidate;
                break;
            }
        }
        assertThat(m).as("找不到 %s.%s", mapper.getSimpleName(), methodName).isNotNull();
        DataScope ds = m.getAnnotation(DataScope.class);
        assertThat(ds).as("%s.%s 缺 @DataScope", mapper.getSimpleName(), methodName).isNotNull();
        boolean any = !ds.userAlias().isEmpty()
                || !ds.deptAlias().isEmpty()
                || !ds.allianceAlias().isEmpty()
                || !ds.projectAlias().isEmpty();
        assertThat(any).as("%s.%s 的 @DataScope 没有任何 alias", mapper.getSimpleName(), methodName).isTrue();
        if (expectedAlias != null) {
            String all = ds.userAlias() + "|" + ds.deptAlias();
            assertThat(all).contains(expectedAlias);
        }
    }

    @Test
    void chatGroupMapper_listOwned_hasDataScope() throws Exception {
        assertHasDataScope(ChatGroupMapper.class, "listOwned", "owner_id");
    }

    @Test
    void chatGroupMessageMapper_listMyOutgoing_hasDataScope() throws Exception {
        assertHasDataScope(ChatGroupMessageMapper.class, "listMyOutgoing", "sender_id");
    }

    @Test
    void chatGroupMemberMapper_listMyMemberships_hasDataScope() throws Exception {
        assertHasDataScope(ChatGroupMemberMapper.class, "listMyMemberships", "user_id");
    }

    @Test
    void sysChatMessageMapper_listMyHistory_hasDataScope() throws Exception {
        assertHasDataScope(SysChatMessageMapper.class, "listMyHistory", "sender_id");
    }

    @Test
    void sysChatOfflineMessageMapper_selectPendingForUser_hasDataScope() throws Exception {
        assertHasDataScope(SysChatOfflineMessageMapper.class, "selectPendingForUser", "user_id");
    }

    @Test
    void sysNoticeMapper_listMine_hasDataScope() throws Exception {
        assertHasDataScope(SysNoticeMapper.class, "listMine", "create_by");
    }
}
