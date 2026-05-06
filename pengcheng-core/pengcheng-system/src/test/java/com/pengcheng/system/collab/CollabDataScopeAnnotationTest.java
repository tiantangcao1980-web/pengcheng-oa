package com.pengcheng.system.collab;

import com.pengcheng.common.annotation.DataScope;
import com.pengcheng.system.calendar.mapper.CalendarEventMapper;
import com.pengcheng.system.doc.mapper.DocMapper;
import com.pengcheng.system.doc.mapper.DocSpaceMapper;
import com.pengcheng.system.doc.mapper.DocVersionMapper;
import com.pengcheng.system.meeting.mapper.MeetingNotificationMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableMapper;
import com.pengcheng.system.smarttable.mapper.SmartTableRecordMapper;
import com.pengcheng.system.todo.mapper.TodoMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证协作办公（system 端）相关 Mapper 都补上了 @DataScope。
 *
 * <p>对应 collab-checklist §13 P0/P1 项；批次 2 任务 F2 范围，与批次 2 任务 A2 不重复。
 * 实际 Mapper 统一使用 {@code selectScopedList}（MyBatis-Plus 风格）作为受 DataPermissionInterceptor
 * 注入 WHERE 子句的入口。
 */
class CollabDataScopeAnnotationTest {

    private void hasScope(Class<?> mapper, String method) throws Exception {
        Method m = null;
        for (Method candidate : mapper.getMethods()) {
            if (candidate.getName().equals(method)) {
                m = candidate;
                break;
            }
        }
        assertThat(m).as("%s.%s missing", mapper.getSimpleName(), method).isNotNull();
        DataScope ds = m.getAnnotation(DataScope.class);
        assertThat(ds).as("%s.%s @DataScope missing", mapper.getSimpleName(), method).isNotNull();
        boolean any = !ds.userAlias().isEmpty() || !ds.deptAlias().isEmpty()
                || !ds.allianceAlias().isEmpty() || !ds.projectAlias().isEmpty();
        assertThat(any).isTrue();
    }

    @Test
    void calendarEventMapper_selectScopedList() throws Exception {
        hasScope(CalendarEventMapper.class, "selectScopedList");
    }

    @Test
    void todoMapper_selectScopedList() throws Exception {
        hasScope(TodoMapper.class, "selectScopedList");
    }

    @Test
    void docMapper_selectScopedList() throws Exception {
        hasScope(DocMapper.class, "selectScopedList");
    }

    @Test
    void docSpaceMapper_selectScopedList() throws Exception {
        hasScope(DocSpaceMapper.class, "selectScopedList");
    }

    @Test
    void docVersionMapper_selectScopedList() throws Exception {
        hasScope(DocVersionMapper.class, "selectScopedList");
    }

    @Test
    void smartTableMapper_selectScopedList() throws Exception {
        hasScope(SmartTableMapper.class, "selectScopedList");
    }

    @Test
    void smartTableRecordMapper_selectScopedList() throws Exception {
        hasScope(SmartTableRecordMapper.class, "selectScopedList");
    }

    @Test
    void meetingNotificationMapper_selectScopedList() throws Exception {
        hasScope(MeetingNotificationMapper.class, "selectScopedList");
    }
}
