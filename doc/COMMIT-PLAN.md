# pengcheng V1.0 + V1.1 改动 Commit 拆分提案

> 本文档不执行任何 `git add` / `git commit`，仅提供拆分方案与命令模板，便于人工 review 后逐条落盘。
>
> 工作目录：`/Users/pengchengkeji/Documents/GitHub/pengcheng-admin/.claude/worktrees/vigorous-borg-467c22`
> 起始 commit：`60542ae`（main 已合并的最新点）

## 概览

- **总文件数**：33 个修改 + 12 个新增 = **45 个变更**（其中 `pengcheng-uniapp/test/e2e/` 与 `sql/rollback/` 为新增目录，含若干文件）
- **总 commit 数**：**11 个**
- **覆盖 Tracks**：T1 / T2 / T3 / T4 / T5 / T6 / T7 / T8 + Track E / F / G / H / I / J / K / L / M / N
- **分布**：
  - 前端 uniapp：13 个文件（pages/utils/scripts/test/package.json/QUICK-START）
  - 后端 Java：14 个文件（attendance/message/auth/file/websocket）
  - SQL：3 个 V?? + 3 个 rollback
  - CI/PR 模板：2 个
  - 文档：3 个新文件

## 全局约定

1. 所有 commit 必须可独立通过：`cd pengcheng-uniapp && npm run verify` + `mvn -DskipTests test-compile`
2. 含 SQL 的 commit 在描述中显式提示「需先跑 V?? migration」
3. commit 消息按项目约定：**类型英文 + 描述中文**，参考 `60542ae` `4b18b4d`
4. 不使用 `--no-verify` / `--amend`
5. 文件路径相对仓库根书写

---

## 提交顺序

### 1. chore(verify): 扩展前端 verify 脚本覆盖率 + 新增 schema 一致性校验

**关联 Track**：T6 + T7 + L

**为什么放一起**：三个脚本都属于「静态校验工具」，先入主线后续所有改动都受其保护。schema 校验脚本与扩展后的 verify-mobile/api 共同构成 `npm run verify` 的三件套，必须同批进入。

**包含文件**：
- `pengcheng-uniapp/scripts/verify-app-api-mapping.js` （扩展三模块 controller + HTTP 方法对齐）
- `pengcheng-uniapp/scripts/verify-mobile-miniapp.js` （新增 PC 库组件扫描 + VERIFY_RELEASE 检查）
- `pengcheng-uniapp/scripts/verify-schema-consistency.js` （新增，校验 entity vs SQL）
- `pengcheng-uniapp/package.json` （加 `verify:schema` 脚本 + `test:e2e` 占位 + devDeps）

**改动摘要**：
- `verify-app-api-mapping`：从单 app-api 扩展到 app/admin/web 三个 controller 模块；扫前端 `utils/api.js` + `pages/**.vue` 的 `/api/*` 字面量；HTTP method 对齐（GetMapping vs get、PostMapping vs post）
- `verify-mobile-miniapp`：增加 `<n-* / el-* / a-*>` PC 库组件扫描；增加 `VERIFY_RELEASE=1` 时的 manifest.json 发布配置 readiness 检查
- `verify-schema-consistency`：扫所有 `@TableName` 实体与 `sql/*.sql` + `pengcheng-starter/**/db/migration/V*.sql` 增量列，发现实体有 / SQL 无 即 ERROR
- `package.json`：`verify` 改为三脚本串联，新增 mocha + miniprogram-automator devDeps（仅声明，下一步 commit 才用）

**验证**：`cd pengcheng-uniapp && npm install && npm run verify` 退出 0

**git 命令**：
```bash
git add pengcheng-uniapp/scripts/verify-app-api-mapping.js \
        pengcheng-uniapp/scripts/verify-mobile-miniapp.js \
        pengcheng-uniapp/scripts/verify-schema-consistency.js \
        pengcheng-uniapp/package.json
git commit -m "$(cat <<'EOF'
chore(verify): 扩展 verify 脚本覆盖率 + 新增 schema 一致性校验

- verify-app-api-mapping: 扫描 app/admin/web 三个 controller 模块，HTTP 方法对齐
- verify-mobile-miniapp: 增加 PC 库组件扫描 (n-* / el-* / a-*) + VERIFY_RELEASE=1 readiness
- 新增 verify-schema-consistency: 校验 @TableName 实体 vs sql/V*.sql 列定义，
  防止"实体加字段但 migration 没加"事故
- package.json: verify 改为三脚本串联，新增 mocha + miniprogram-automator devDeps

关联 Track: T6 + T7 + L
反向回归：可拦下 readNotice 路径错配、DTO photoUrl 漂移等回归
EOF
)"
```

---

### 2. fix(api): 修复 readNotice 路径错配 + App.vue TabBar Badge fail 回调 + 移除 PC 库组件

**关联 Track**：T1 + T3 + T4

**为什么放一起**：三个都是孤立的「小 bug 修复」，文件互不耦合；放一起避免 commit 链过长。每个改动都很短，单独成 commit 价值不大，合并后仍可被 `git revert` 单文件恢复。如果 reviewer 要求拆，可以再分三个，但代价 / 收益不划算。

**包含文件**：
- `pengcheng-uniapp/utils/api.js` （仅 `readNotice` 路径一行）
- `pengcheng-uniapp/App.vue` （`uni.setTabBarBadge` 的 `.catch()` 改为 `fail` 回调）
- `pengcheng-uniapp/pages/attendance/clock.vue` （删除 `<n-button>` `<n-modal>` PC 库组件，改为原生 button + `uni.showModal`）

**改动摘要**：
- T1：后端 `SysNoticeController` 路径是 `/api/sys/notice/{id}/read`，前端原写成 `/read/{id}`
- T4：uniapp 中 `uni.setTabBarBadge` / `removeTabBarBadge` 不返回 Promise，必须用 `fail` 回调；原 `.catch()` 在真机抛 `is not a function`
- T3：clock.vue 用了 Naive UI 的 `<n-button>` `<n-modal>`，小程序 / uniapp 不支持。改用原生 `<button>` 与 `uni.showModal`

> ⚠️ 注意：`clock.vue` 还含有 Track T2 / H 的 photoUrl 改动；本 commit **只挑出删 PC 库组件那部分**。建议 `git add -p pages/attendance/clock.vue` 交互式选择，或事先 stash。如果交互式拆分太麻烦，可以把 T3 合并到下面 #6（前端 photoUrl 闭环）。

**验证**：`npm run verify`（含 verify-mobile 的 PC 库扫描）通过 + 真机点 Tab 不报错

**git 命令**：
```bash
# api.js / App.vue 整文件加；clock.vue 用 -p 仅挑 PC 库相关 hunk
git add pengcheng-uniapp/utils/api.js pengcheng-uniapp/App.vue
git add -p pengcheng-uniapp/pages/attendance/clock.vue   # 仅勾 n-button/n-modal 删除部分
git commit -m "$(cat <<'EOF'
fix(mobile): readNotice 路径 + TabBar Badge fail 回调 + 移除 PC 库组件

- T1 fix(api): readNotice 改为 /api/sys/notice/{id}/read，与后端对齐
- T4 fix(App.vue): uni.setTabBarBadge 不支持 Promise，改用 fail 回调
- T3 fix(clock): 移除 <n-button>/<n-modal> 等 Naive UI 组件，
  uniapp/小程序不支持；改用原生 button + uni.showModal

关联 Track: T1 + T3 + T4
EOF
)"
```

---

### 3. docs(quick-start): 对齐登录方式说明（移除用户名密码登录）

**关联 Track**：T5

**包含文件**：
- `pengcheng-uniapp/QUICK-START.md`

**改动摘要**：
原文档列了 `admin / admin123` 用户名密码测试账号，但实际 App 端只支持「微信授权」+「手机号 + 验证码」两种登录方式。改为列出真实支持的两种登录路径，并提示后端短信通道在 `application-*.yml` 配置。

**验证**：`grep -n 'admin123' pengcheng-uniapp/QUICK-START.md` 应无输出

**git 命令**：
```bash
git add pengcheng-uniapp/QUICK-START.md
git commit -m "$(cat <<'EOF'
docs(quick-start): 对齐登录方式说明

- 移除已废弃的 admin/admin123 用户名密码登录
- 改为列出实际支持的微信授权登录 + 手机号验证码登录
- 标注后端短信通道配置位置

关联 Track: T5
EOF
)"
```

---

### 4. feat(attendance): 拍照打卡 + 扫码签到 photoUrl 端到端（后端 + SQL）

**关联 Track**：T2 后端 + Track G 后端

**为什么放一起**：两个 Track 共享同一个 `AppAttendanceController` + `AttendanceServiceImpl` + 两个 DTO 写法对称，且都新增 `photo_url` 列。V10 / V12 是相同模式的两次 ALTER。先把 schema + entity + service + DTO + controller + rollback 一并落盘，前端在下一个 commit 再调用，对 reviewer 来说一目了然。

**包含文件**：
- `sql/V10__add_photo_url_to_attendance_record.sql`
- `sql/V12__add_photo_url_to_sign_in_record.sql`
- `sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql`
- `sql/rollback/V12__rollback_remove_photo_url_from_sign_in_record.sql`
- `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/entity/AttendanceRecord.java`
- `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/entity/SignInRecord.java`
- `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/dto/ClockInDTO.java`
- `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/dto/SignInDTO.java`
- `pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/service/impl/AttendanceServiceImpl.java`
- `pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/dto/AppClockDTO.java`
- `pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/dto/AppSignDTO.java`
- `pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/controller/AppAttendanceController.java`

**改动摘要**：
- V10：`attendance_record` 增 `photo_url VARCHAR(512)`
- V12：`sign_in_record` 增 `photo_url VARCHAR(512)`
- 实体 + 内部 DTO + App-API DTO + 控制器层透传 photoUrl 字段
- Service 层用 null-safe 写入（`if (dto.getPhotoUrl() != null)`），保证未升级客户端不被覆盖

**⚠️ 部署提示**：合并到 main 前必须先在目标库执行 V10 + V12 migration。

**验证**：
- `mvn -DskipTests -pl pengcheng-core/pengcheng-hr,pengcheng-api/pengcheng-app-api -am test-compile`
- `npm run verify:schema` 无错误

**git 命令**：
```bash
git add sql/V10__add_photo_url_to_attendance_record.sql \
        sql/V12__add_photo_url_to_sign_in_record.sql \
        sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql \
        sql/rollback/V12__rollback_remove_photo_url_from_sign_in_record.sql \
        pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/entity/AttendanceRecord.java \
        pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/entity/SignInRecord.java \
        pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/dto/ClockInDTO.java \
        pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/dto/SignInDTO.java \
        pengcheng-core/pengcheng-hr/src/main/java/com/pengcheng/hr/attendance/service/impl/AttendanceServiceImpl.java \
        pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/dto/AppClockDTO.java \
        pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/dto/AppSignDTO.java \
        pengcheng-api/pengcheng-app-api/src/main/java/com/pengcheng/app/controller/AppAttendanceController.java
git commit -m "$(cat <<'EOF'
feat(attendance): 拍照打卡 + 扫码签到 photoUrl 端到端（后端）

- V10: attendance_record 增 photo_url VARCHAR(512)
- V12: sign_in_record 增 photo_url VARCHAR(512)
- AttendanceRecord / SignInRecord 实体增 photoUrl 字段
- ClockInDTO / SignInDTO / AppClockDTO / AppSignDTO 透传 photoUrl
- AppAttendanceController.clockIn / signIn 写入 photoUrl
- AttendanceServiceImpl null-safe 写入，向下兼容未升级客户端
- 配套 V10 / V12 rollback 脚本

⚠️ 上线前必须先跑 V10 + V12 migration。

关联 Track: T2（拍照打卡后端）+ G（扫码签到后端）
EOF
)"
```

---

### 5. feat(file): 新增按 URL 清理孤儿文件接口 (DELETE /api/sys/file/by-url)

**关联 Track**：Track H 后端

**为什么独立成 commit**：与 attendance 模块完全解耦，仅依赖 `SysFile` + 上传创建者校验；任何场景（不仅打卡/签到）都可复用，应作为独立基础能力提交。

**包含文件**：
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/file/SysFileController.java`

**改动摘要**：
新增 `DELETE /api/sys/file/by-url?url=...`，仅删除调用者本人上传、未被业务引用的临时文件。与 `/{id}` 删除相比：
- 不要求 `sys:file:delete` 权限（普通员工没有此权限）
- 通过 `createBy` 校验避免越权
- 路径采用 `query string` 方式，避免 URL 嵌套编码问题

**验证**：`mvn -DskipTests -pl pengcheng-api/pengcheng-admin-api -am test-compile`

**git 命令**：
```bash
git add pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/file/SysFileController.java
git commit -m "$(cat <<'EOF'
feat(file): 新增按 URL 清理孤儿文件接口

- DELETE /api/sys/file/by-url?url=... （@SaCheckLogin，不要求 sys:file:delete）
- 仅删除调用者本人上传的文件（createBy 校验避免越权）
- 用于拍照打卡 / 签到等场景：用户重拍 / 取消 / 退出页面时清理孤儿图片

关联 Track: H（孤儿清理后端）
EOF
)"
```

---

### 6. feat(attendance): 拍照打卡 + 扫码签到 photoUrl 前端闭环（含孤儿清理）

**关联 Track**：T2 前端 + Track G 前端 + Track H 前端

**为什么放一起**：clock.vue / sign.vue / calendar.vue 是同一个 photoUrl 用户故事的前端实现；孤儿清理（onUnload + 重拍）调用的是 #5 新增的后端接口，逻辑上紧密耦合。calendar.vue 展示 photoUrl 缩略图也属同一用户故事。

**依赖**：必须 #4 #5 已合入（后端字段 + 接口存在）。

**包含文件**：
- `pengcheng-uniapp/pages/attendance/clock.vue` （剩余 photoUrl 相关 hunk）
- `pengcheng-uniapp/pages/attendance/sign.vue`
- `pengcheng-uniapp/pages/attendance/calendar.vue`

**改动摘要**：
- `clock.vue`：拍照 → 上传 → 提交时携带 photoUrl；记录 `uploadedPhotoUrl` 作孤儿候选；重拍 / `onUnload` 调 `deleteUploadedFile` 清理；UI 增今日缩略图 + 长按预览
- `sign.vue`：扫码后弹 `uni.showModal` 询问是否拍照；拍照→上传→signAttendance；同样的孤儿清理逻辑
- `calendar.vue`：从 `getAttendanceMonthly` 取 `photoUrl`，日历单元格右上显相机角标，点击 `previewImage`

**验证**：
- `npm run verify` 通过（PC 库扫描确保未回归）
- 真机：拍照打卡成功 → 日历当天显角标；点重拍后老图被删；退出页未提交时图也被删

**git 命令**：
```bash
git add pengcheng-uniapp/pages/attendance/clock.vue \
        pengcheng-uniapp/pages/attendance/sign.vue \
        pengcheng-uniapp/pages/attendance/calendar.vue
git commit -m "$(cat <<'EOF'
feat(attendance): 拍照打卡 + 扫码签到 photoUrl 前端闭环

- clock.vue: 拍照→上传→clockAttendance 携带 photoUrl；
  重拍/onUnload 调 deleteUploadedFile 清理孤儿
- sign.vue: 扫码后弹 uni.showModal 询问是否拍照；同样的孤儿清理流程
- calendar.vue: 月历单元格显相机角标 + previewImage 预览

依赖：后端 V10 / V12 migration + DELETE /api/sys/file/by-url 已部署
关联 Track: T2（前端拍照打卡）+ G（前端扫码签到）+ H（前端孤儿清理）
EOF
)"
```

---

### 7. feat(chat): 语音消息端到端（后端 duration + V11 + 前端录音 / 播放）

**关联 Track**：T8 + Track E

**为什么放一起**：语音消息是一个完整的产品特性，跨 entity / service / controller / SQL / 前端 utils / 前端两个聊天页；拆开提交会导致中间 commit 自相矛盾（如「entity 加了 duration 但 SQL 没加」）。本 commit 是「破坏性最大的语音消息引入」，宜整体提交。

**包含文件**：
- `sql/V11__add_duration_to_chat_message.sql`
- `sql/rollback/V11__rollback_remove_duration_from_chat_message.sql`
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/entity/SysChatMessage.java`
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/entity/ChatGroupMessage.java`
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/ChatGroupService.java` （仅 sendMessage 重载部分）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/ChatGroupServiceImpl.java` （仅 sendMessage 重载部分）
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/message/ChatGroupController.java` （仅 SendMessageRequest.duration + sendMessage 调用）
- `pengcheng-uniapp/utils/recorder.js` （新增）
- `pengcheng-uniapp/pages/chat/index.vue` （仅语音相关 hunk）
- `pengcheng-uniapp/pages/group-chat/index.vue` （仅语音相关 hunk）

**改动摘要**：
- V11：`sys_chat_message` + `sys_chat_group_message` 都加 `duration INT`，仅 `msgType=5` 使用
- entity / service / controller 在群聊侧支持 `Integer duration`，新增重载方法保留旧签名向下兼容
- `recorder.js`：基于 `uni.getRecorderManager()` 封装 startRecord/stopRecord/cancelRecord/playAudio，60s 上限
- `chat/index.vue` + `group-chat/index.vue`：长按发送语音 + 气泡展示 + tap 播放/暂停 + `voiceBubbleWidth(msg)` 按时长动态宽度

**⚠️ 部署提示**：上线前先跑 V11 migration。

**验证**：
- `mvn -DskipTests -pl pengcheng-core/pengcheng-message,pengcheng-api/pengcheng-admin-api -am test-compile`
- `npm run verify:schema` 无错误（duration 字段对齐）
- 真机：发语音 60s 内停止 → 接收端能播放 → 时长显示一致

> ⚠️ chat/group-chat 还含 Track J 撤回相关改动；本 commit **只挑语音 hunk**。建议交互式 `git add -p`。

**git 命令**：
```bash
git add sql/V11__add_duration_to_chat_message.sql \
        sql/rollback/V11__rollback_remove_duration_from_chat_message.sql \
        pengcheng-uniapp/utils/recorder.js
git add -p pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/entity/SysChatMessage.java \
          pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/entity/ChatGroupMessage.java \
          pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/ChatGroupService.java \
          pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/ChatGroupServiceImpl.java \
          pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/message/ChatGroupController.java \
          pengcheng-uniapp/pages/chat/index.vue \
          pengcheng-uniapp/pages/group-chat/index.vue
git commit -m "$(cat <<'EOF'
feat(chat): 语音消息端到端（duration + recorder + 气泡）

- V11: sys_chat_message + sys_chat_group_message 加 duration INT，仅 msgType=5 使用
- entity SysChatMessage / ChatGroupMessage 增 duration 字段
- ChatGroupService.sendMessage 新增 duration 重载，旧签名委托新签名向下兼容
- ChatGroupController.SendMessageRequest 增 duration
- 新增 utils/recorder.js: 基于 uni.getRecorderManager 封装，60s 上限
- chat/index.vue + group-chat/index.vue: 长按录音 + 气泡播放 + 动态宽度

⚠️ 上线前必须先跑 V11 migration。
关联 Track: T8（前端） + E（后端）
EOF
)"
```

---

### 8. feat(chat): 消息撤回多端同步 + 撤回占位 + 列表预览统一

**关联 Track**：Track J

**为什么独立成 commit**：撤回逻辑横跨 SysChat / ChatGroup 两个域，但只动了已有方法（recallMessage 推送 payload + 前端展示），不引入新字段；与语音消息（schema 变更）相互独立。

**依赖**：#7 已合入（共享 chat/group-chat 文件）。

**包含文件**：
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/message/SysChatController.java`
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/message/ChatGroupController.java` （recallMessage 部分）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/SysChatMessageService.java` （getById）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/SysChatMessageServiceImpl.java` （getById）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/ChatGroupService.java` （recallMessage 部分）
- `pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/ChatGroupServiceImpl.java` （recallMessage 部分）
- `pengcheng-uniapp/utils/api.js` （`recallMessage` + `recallGroupMessage` 导出 + 离线消息 / 搜索 API 占位）
- `pengcheng-uniapp/utils/websocket.js` （监听 `type=recall` / `groupRecall` payload，**仅这部分**，ticket 改动归 #10）
- `pengcheng-uniapp/pages/chat/index.vue` （撤回占位 + 搜索 hunk）
- `pengcheng-uniapp/pages/group-chat/index.vue` （撤回占位 hunk）
- `pengcheng-uniapp/pages/index/index.vue` （`formatPreview` 统一预览，`msgType=99` -> `[消息已撤回]`）

**改动摘要**：
- 后端私聊：`recallMessage` 在撤回前取 `origin` 拿到接收方，然后给「自己」+「对方」都推 `{type:recall, msgId, senderId, receiverId}` payload；`getById` 新增以服务此场景
- 后端群聊：`ChatGroupService.recallMessage(groupId, msgId, operatorId)`：本人 2 分钟内可撤回；管理员 / 群主 不受时间限制；系统消息（msgType=4）不可撤回；推 `groupRecall` 给所有成员
- 前端 `websocket.js`：增加 `recall` / `groupRecall` 事件分发
- 前端 `chat/group-chat`：新增 `msgType === 99` 的撤回占位渲染
- `index/index.vue` 新增 `formatPreview(msgType, content)` 统一处理 `[图片]` `[文件]` `[语音]` `[消息已撤回]`
- `utils/api.js` 同步导出 `recallMessage` `recallGroupMessage` `searchChatMessages` `fetchOfflineMessages`

**验证**：
- `mvn -DskipTests -pl pengcheng-core/pengcheng-message,pengcheng-api/pengcheng-admin-api -am test-compile`
- 真机：A 撤回 → A/B 端立即显示「消息已撤回」；首页会话列表 lastMessage 同步更新

**git 命令**：
```bash
git add pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/message/SysChatController.java \
        pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/SysChatMessageService.java \
        pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/SysChatMessageServiceImpl.java \
        pengcheng-uniapp/pages/index/index.vue
# 其余文件继续用 -p 把语音 / ws-ticket 之外的 hunk 单独勾上
git add -p pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/message/ChatGroupController.java \
          pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/ChatGroupService.java \
          pengcheng-core/pengcheng-message/src/main/java/com/pengcheng/message/service/impl/ChatGroupServiceImpl.java \
          pengcheng-uniapp/utils/api.js \
          pengcheng-uniapp/utils/websocket.js \
          pengcheng-uniapp/pages/chat/index.vue \
          pengcheng-uniapp/pages/group-chat/index.vue
git commit -m "$(cat <<'EOF'
feat(chat): 消息撤回多端同步 + 撤回占位 + 列表预览统一

- SysChatController.recallMessage: 撤回前先 getById 拿接收方，
  给本人 + 对方都推 {type:recall, msgId, senderId, receiverId}
- ChatGroupService.recallMessage(groupId, msgId, operatorId):
  本人 2 分钟内可撤；群主/管理员不受时间限制；系统消息不可撤；
  广播 groupRecall 给全部成员
- SysChatMessageService 增 getById（撤回时查接收方）
- 前端 websocket.js 分发 recall / groupRecall 事件
- chat/group-chat: msgType=99 撤回占位渲染
- index/index.vue: formatPreview 统一会话列表预览（图片/文件/语音/已撤回）
- utils/api.js: 导出 recallMessage / recallGroupMessage /
  searchChatMessages / fetchOfflineMessages

关联 Track: J
EOF
)"
```

---

### 9. feat(websocket): ticket 一次性鉴权（替代 sa-token 长期 token）

**关联 Track**：Track K

**为什么独立成 commit**：跨基础设施（pengcheng-websocket 接口）+ 应用层实现（pengcheng-admin-api Redis 实现）+ 前端 client，是一个完整的安全加固，需作为独立可 review / 可回滚的安全 patch。本 commit 不含业务字段变更。

**包含文件**：
- `pengcheng-infra/pengcheng-websocket/src/main/java/com/pengcheng/websocket/WsTicketStore.java` （新增接口）
- `pengcheng-infra/pengcheng-websocket/src/main/java/com/pengcheng/websocket/WebSocketHandshakeInterceptor.java` （ticket 优先 + token 兼容）
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/websocket/RedisWsTicketStore.java` （新增 Redis 实现）
- `pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/auth/AdminAuthController.java` （`GET /api/auth/ws-ticket`）
- `pengcheng-uniapp/utils/websocket.js` （ticket 改动 hunk + connecting 锁；不含 #8 的 recall 监听）
- `pengcheng-uniapp/utils/api.js` （`getWsTicket` 导出 hunk）

**改动摘要**：
- 新增 `WsTicketStore` 接口（issue / consume），32 字符随机串，TTL 5 分钟
- 新增 `RedisWsTicketStore` 实现，复用现有 `StringRedisTemplate`，key `ws:ticket:<ticket>`
- `WebSocketHandshakeInterceptor`：优先 `?ticket=` 一次性消费；fallback `?token=` 兼容旧客户端，打 WARN 标 TODO V1.2 删除
- `AdminAuthController.wsTicket`：`@SaCheckLogin` 保护，返回 `{ticket, expiresIn:300}`
- 前端 `websocket.js`：每次连接（含重连）先调 `getWsTicket()`；新增 `connecting` 锁避免并发；ticket 失效时按重连退避重试
- 前端 `api.js`：导出 `getWsTicket`

**安全影响**：sa-token 长期 token 不再出现在 ws URL → 不会被 nginx access_log 记录 → 显著降低 token 被旁路记录后劫持的风险。

**验证**：
- `mvn -DskipTests -pl pengcheng-infra/pengcheng-websocket,pengcheng-api/pengcheng-admin-api -am test-compile`
- 真机：抓包 / 看 nginx log 确认 ws URL 仅含 `?ticket=...`，token 不再出现
- 旧客户端兼容：本地构建一份带 `?token=` 的 ws URL，仍能握手且有 WARN 日志

**git 命令**：
```bash
git add pengcheng-infra/pengcheng-websocket/src/main/java/com/pengcheng/websocket/WsTicketStore.java \
        pengcheng-infra/pengcheng-websocket/src/main/java/com/pengcheng/websocket/WebSocketHandshakeInterceptor.java \
        pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/websocket/RedisWsTicketStore.java \
        pengcheng-api/pengcheng-admin-api/src/main/java/com/pengcheng/admin/controller/auth/AdminAuthController.java
git add -p pengcheng-uniapp/utils/websocket.js pengcheng-uniapp/utils/api.js
git commit -m "$(cat <<'EOF'
feat(websocket): ticket 一次性鉴权替代长期 token

- 新增 WsTicketStore 接口（issue/consume，32 字符随机串，TTL 5 分钟）
- 新增 RedisWsTicketStore：复用 StringRedisTemplate，key ws:ticket:<ticket>
- WebSocketHandshakeInterceptor 优先消费 ticket，fallback token 兼容旧客户端
  （打 WARN 日志，标 TODO V1.2 删除）
- AdminAuthController 新增 GET /api/auth/ws-ticket（@SaCheckLogin）
- 前端 websocket.js: 每次连接先 getWsTicket()，加 connecting 并发锁
- 前端 api.js 导出 getWsTicket

安全影响：sa-token 长期 token 不再出现在 ws URL，
避免落入 nginx/代理 access_log。
关联 Track: K
EOF
)"
```

---

### 10. ci: 前端 verify + 后端 mvn test-compile 流水线 + PR 模板

**关联 Track**：Track M

**为什么独立成 commit**：CI / PR 模板纯流程性配置，与业务代码完全解耦；放后面是因为它依赖 #1 的 `npm run verify` 三脚本能跑通（CI 调用的就是这个 npm script）。

**包含文件**：
- `.github/workflows/ci.yml`
- `.github/pull_request_template.md`

**改动摘要**：
- `ci.yml`：拆为 `frontend-verify` + `backend-compile` 两 job；加 `concurrency: cancel-in-progress`；改为 `pull_request` + `push:main` 触发；目标 5 分钟反馈
- `pull_request_template.md`：测试方式 / 风险评估 / 验收标准三块勾选清单，含 `npm run verify`、`mvn test-compile`、SQL rollback、API 路径、移动端真机自测

**验证**：开 PR 看 Actions 跑通

**git 命令**：
```bash
git add .github/workflows/ci.yml .github/pull_request_template.md
git commit -m "$(cat <<'EOF'
ci: 前端 verify + 后端 test-compile 双 job 流水线 + PR 模板

- ci.yml: 拆 frontend-verify / backend-compile 两 job，
  加 concurrency cancel-in-progress，5 分钟反馈
- 新增 pull_request_template.md: 测试 / 风险 / 验收三块清单，
  覆盖 npm run verify、mvn test-compile、SQL rollback、移动端真机自测

依赖 commit #1 的 npm run verify 三脚本
关联 Track: M
EOF
)"
```

---

### 11. test(e2e) + docs: e2e 骨架 + 发布手册 + 移动端开发测试计划

**关联 Track**：Track I + Track F + Track N

**为什么放一起**：三者都是「不影响生产代码、辅助交付」的资料类改动，互不依赖且体积小；统一作为收尾 commit 落盘，便于发布前一次性 check 进文档目录。

**包含文件**：
- `pengcheng-uniapp/test/e2e/` （automator.config.json + 7 个 TC-*.test.js + helpers + fixtures + output/.gitkeep）
- `pengcheng-uniapp/doc/RELEASE-RUNBOOK.md` （新增，554 行）
- `pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md` （新增，296 行）

**改动摘要**：
- e2e：基于 `miniprogram-automator` 的 Mocha 用例骨架，覆盖 7 个核心用例（微信登录 / 手机登录 / token 过期 / 通知已读 / 拍照打卡 / 客户流 / 聊天）。**先入骨架，逐步补完**——本 commit 不要求所有用例真跑通
- `RELEASE-RUNBOOK.md`：标准发布流程 + 三段 SQL（V10/V11/V12）执行顺序 + rollback 决策树
- `MOBILE-DEV-TEST-PLAN.md`：V1.0 + V1.1 已完成项打勾；第九节为 msgType 占位预留 V1.2 内容

**⚠️ devDeps**：`mocha` + `miniprogram-automator` 已在 #1 的 `package.json` 中声明，本 commit 不再重复。

**验证**：
- `cd pengcheng-uniapp && npm run test:e2e` 至少能进入 mocha 加载阶段（具体用例失败暂忽略）
- README 类文件 grep 关键路径无死链

**git 命令**：
```bash
git add pengcheng-uniapp/test/ \
        pengcheng-uniapp/doc/RELEASE-RUNBOOK.md \
        pengcheng-uniapp/doc/MOBILE-DEV-TEST-PLAN.md
git commit -m "$(cat <<'EOF'
test(e2e) + docs: e2e 骨架 + 发布手册 + 移动端测试计划

- test/e2e: 基于 miniprogram-automator 的 Mocha 用例骨架
  覆盖 TC-01 微信登录 / TC-02 手机登录 / TC-03 token 过期 /
  TC-04 通知已读 / TC-05/06 拍照打卡 / TC-09 客户流 / TC-12 聊天
- 新增 doc/RELEASE-RUNBOOK.md: 标准发布流程 +
  V10/V11/V12 SQL 执行顺序 + rollback 决策树
- 新增 doc/MOBILE-DEV-TEST-PLAN.md: V1.0/V1.1 已完成项打勾，
  第九节 msgType 占位预留 V1.2

devDeps（mocha / miniprogram-automator）已在 commit #1 声明
关联 Track: I（e2e）+ F（runbook）+ N（dev-test-plan）
EOF
)"
```

---

## 依赖关系与 cherry-pick / revert 友好度

### 强依赖（必须按顺序）

```
#1 verify 脚本
  └─ #4 attendance 后端（schema 校验依赖 verify:schema）
  └─ #7 语音消息（同上）
  └─ #10 CI（CI 调用 npm run verify）

#4 attendance 后端  ──┐
#5 file by-url 后端  ──┴─→  #6 attendance 前端 photoUrl 闭环

#7 语音消息（含 chat 文件改动） ──→  #8 撤回（共享 chat/group-chat 文件）

#9 ws ticket（修改 websocket.js 与 #8 重叠 hunk） ──→ 与 #8 互斥需 -p
```

### 弱依赖（顺序可调）

- #2 #3 是孤立 fix / docs，可任意时机插入
- #11 e2e + 文档，原则上放最后；若想提前进入也可以

### Cherry-pick / Revert 友好度

| commit | 独立性 | 备注 |
|--------|--------|------|
| #1 verify | ★★★★★ | 完全独立，可单独 cherry-pick |
| #2 fix | ★★★★☆ | 三 fix 合一，单独 revert 整体 ok；想拆 readNotice 单独 revert 需 -p |
| #3 quick-start | ★★★★★ | 完全独立 |
| #4 attendance 后端 | ★★★★☆ | 含 SQL，revert 时也需回滚 V10/V12 |
| #5 file by-url | ★★★★★ | 与 #4 解耦，可单独 cherry-pick |
| #6 attendance 前端 | ★★★☆☆ | 强依赖 #4 + #5（接口存在性） |
| #7 语音消息 | ★★★☆☆ | 含 V11，revert 需回滚 schema；但已实现新签名向下兼容 |
| #8 撤回 | ★★★☆☆ | 共享 chat/group-chat 文件与 #7，revert 需小心 |
| #9 ws ticket | ★★★★☆ | 安全加固独立；含 fallback 兼容，可平滑回滚 |
| #10 CI | ★★★★★ | 完全独立 |
| #11 e2e + 文档 | ★★★★★ | 完全独立 |

## 已知遗留与归属争议

1. **`utils/api.js`** 既包含 readNotice 修复（T1）、deleteUploadedFile（H）、recallMessage（J）、getWsTicket（K）、searchChatMessages / fetchOfflineMessages（J 副产物）。**建议**：
   - readNotice → #2
   - deleteUploadedFile → #6（前端 photoUrl 闭环时使用）或 #5（与后端接口同时落盘，更优）
   - recall* / search / fetchOffline → #8
   - getWsTicket → #9
   - 因此 `utils/api.js` 的 hunk 会跨 4 个 commit，必须用 `git add -p` 交互式拆分。

2. **`utils/websocket.js`** ticket 改动（#9）与 recall 监听（#8）共存于同一文件。建议先 `git stash` 一份，按顺序 #8 → #9 提交，每次只 add 对应 hunk。

3. **`pages/attendance/clock.vue`** 含三 Track 改动（T3 删 PC 库 / T2 photoUrl / H 孤儿清理）。如果 `git add -p` 拆分太繁琐，可把 #2 中的 T3 hunk 合到 #6，并在 #6 commit message 多加一行 "顺带：T3 删除 PC 库 n-button/n-modal"。

4. **`ChatGroupController.java`** / `ChatGroupService.java` / `ChatGroupServiceImpl.java` 同时含语音 duration（#7）+ 撤回 recallMessage（#8）。务必 `git add -p`。

5. **`pages/chat/index.vue` / `group-chat/index.vue`** 同时含语音气泡（#7）+ 撤回占位（#8）+ 搜索 UI（J 副产物，可归 #8）。三者在文件内分布清晰，`-p` 可顺利拆分。

## 推荐执行流程

1. 在执行任何 `git add` 前，先建一个备份分支：`git branch backup/pre-commit-split`
2. 按 #1 → #11 顺序逐个执行；每条 commit 后跑 `cd pengcheng-uniapp && npm run verify` + `mvn -DskipTests test-compile`
3. 全部完成后跑 `git log --oneline | head -15` 校对顺序与 Track 标签
4. 推 PR 前 `git rebase -x 'cd pengcheng-uniapp && npm run verify' main` 让 CI 模拟逐 commit 校验（可选）

> 如发现拆分粒度不符合 reviewer 偏好，可在 backup 分支基础上重新走一次。
