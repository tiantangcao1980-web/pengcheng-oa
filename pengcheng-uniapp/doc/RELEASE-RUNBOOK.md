# pengcheng-uniapp V1.0 移动端发布运维手册（RUNBOOK）

> 版本：V1.0（首次正式版）
> 适用对象：发布人 / 运维 / DBA / 值班 SRE
> 配套文档：[`MOBILE-DEV-TEST-PLAN.md`](./MOBILE-DEV-TEST-PLAN.md)（开发与测试计划，含 TC-01 ~ TC-25 用例）
> 重要原则：**严格按本文档「二、发布顺序」执行，不可跳步、不可乱序**。
>
> 依赖关系：**SQL → 后端 → 前端**。任何反向顺序（例如先发前端、再升库）都会导致线上故障。

---

## 一、发布前置检查（T-1 天）

发布前一天完成所有前置检查，确认全部通过后再进入第二节的正式发布动作。

### 1.1 代码侧检查

在 main 分支最新提交上执行：

```bash
git checkout main
git pull --ff-only origin main

# 前端
cd pengcheng-uniapp
npm install
npm run verify                         # 必须 exit 0
VERIFY_RELEASE=1 npm run verify        # 发布模式：会额外校验 manifest.json appid 与生产 API
                                       # 必须 exit 0；非 0 不允许发版

# 后端
cd ..
mvn -pl pengcheng-starter -am package -DskipTests=false   # 必须 BUILD SUCCESS
```

`VERIFY_RELEASE=1` 模式失败时常见原因（见 [`scripts/verify-mobile-miniapp.js`](../scripts/verify-mobile-miniapp.js)）：

- `manifest.json appid 未填写` → 见 3.3 节填 appid
- `utils/config.js DEFAULT_API_BASE_URL 仍指向本机地址` → 见 3.3 节切生产 API

### 1.2 数据库侧检查

| 项 | 验证方式 | 通过标准 |
|---|---|---|
| 生产库连接信息已确认 | DBA 提供 host/port/user/db_name | 能用只读账号执行 `SELECT 1` |
| 备份策略已就绪 | 确认夜间全量备份正常 | 最近一次备份时间 < 24h |
| 待执行的迁移脚本清单 | `ls sql/V*.sql` 与生产库 flyway/手工记录差集 | `V10__add_photo_url_to_attendance_record.sql`、`V11__add_duration_to_chat_message.sql` 两个脚本待执行 |

### 1.3 微信侧检查

- 微信公众平台账号有效，发布人具备「体验版上传」「正式版提交审核」权限
- 小程序当前线上版本号已记录（用于 4.1 节回滚参照）
- 服务器域名（request / socket / uploadFile）白名单条目已与生产 HTTPS 域名核对

### 1.4 依赖与环境

| 项 | 通过标准 |
|---|---|
| HBuilderX 已登录 DCloud 账号 | 工具栏右上角显示用户名 |
| 微信开发者工具版本 | ≥ 稳定版（与小程序基础库兼容） |
| 生产后端 Java 运行时 | 与 jar 编译目标版本一致（pom 中 `java.version`） |
| 生产 MySQL 字符集 | `utf8mb4`（与 V10 脚本兼容） |

---

## 二、发布顺序（严格按序，不可跳步）

> 顺序口诀：**先升库 → 再发后端 → 再发前端**。
> 任意一步失败都立即停下进入第四节回滚剧本，不要继续往下走。

```
┌──────────────┐     ┌──────────────┐     ┌──────────────┐
│ 1. SQL 升级  │ --> │ 2. 后端发布  │ --> │ 3. 前端发布  │
│  (生产库)    │     │ (jar 重启)   │     │ (体验版上传) │
└──────────────┘     └──────────────┘     └──────────────┘
        │                    │                    │
   失败→回滚 5.1        失败→回滚 4.B        失败→回滚 4.A
```

### 2.1 数据库 schema 升级

**待执行脚本**（按版本号顺序执行）：

- [`sql/V10__add_photo_url_to_attendance_record.sql`](../../sql/V10__add_photo_url_to_attendance_record.sql) — 拍照打卡照片 URL 列
- [`sql/V11__add_duration_to_chat_message.sql`](../../sql/V11__add_duration_to_chat_message.sql) — 私聊/群聊语音消息时长列

**执行步骤**：

```bash
# (1) 备份关键表（强烈建议）
mysqldump -h<prod_host> -u<user> -p<db_name> \
  attendance_record sys_chat_message sys_chat_group_message \
  > release_backup_$(date +%Y%m%d_%H%M%S).sql

# (2) 按版本号顺序执行升级脚本
mysql -h<prod_host> -u<user> -p<db_name> < sql/V10__add_photo_url_to_attendance_record.sql
mysql -h<prod_host> -u<user> -p<db_name> < sql/V11__add_duration_to_chat_message.sql
```

**验证 ALTER 成功**：

```sql
-- V10：应返回包含 photo_url 列的结构
DESC `attendance_record`;

SELECT COLUMN_NAME, DATA_TYPE, CHARACTER_MAXIMUM_LENGTH, IS_NULLABLE, COLUMN_COMMENT
  FROM INFORMATION_SCHEMA.COLUMNS
 WHERE TABLE_SCHEMA = DATABASE()
   AND TABLE_NAME = 'attendance_record'
   AND COLUMN_NAME = 'photo_url';
-- 期望：1 行结果，DATA_TYPE=varchar，长度=512，可空

-- V11：两张消息表都应包含 duration 列
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, IS_NULLABLE
  FROM INFORMATION_SCHEMA.COLUMNS
 WHERE TABLE_SCHEMA = DATABASE()
   AND TABLE_NAME IN ('sys_chat_message','sys_chat_group_message')
   AND COLUMN_NAME = 'duration';
-- 期望：2 行结果，DATA_TYPE=int，可空
```

任意验证 SQL 返回不符合预期 → 立即停止，进入第四节场景 C。

### 2.2 后端发布

**前置条件**：2.1 已完成且验证通过。

**执行步骤**：

```bash
# (1) 编译
mvn -pl pengcheng-starter -am clean package -DskipTests=false

# (2) 上传新 jar 到生产服务器（路径以运维手册为准，不在本文档写死）
#     ⚠️ 上传前请保留上一个版本的 jar 作为回滚用，建议命名规则：
#        pengcheng-starter-v{当前线上版本}-{部署时间}.jar.bak

# (3) 重启服务
sudo systemctl restart pengcheng-starter

# (4) 观察日志
sudo journalctl -u pengcheng-starter -f -n 200
# 期望：看到 "Started PengchengStarterApplication" 类似启动成功日志，
#       无 "Unknown column" / "Communications link failure" 等异常
```

**健康检查 / 接口探活**：

```bash
# 探活（实际路径以后端 actuator 配置为准）
curl -fsS https://<prod-domain>/actuator/health
# 期望：{"status":"UP", ...}

# 关键接口：考勤月度记录（替换有效 token 与年月）
curl -fsS -H "Authorization: Bearer <token>" \
  "https://<prod-domain>/api/app/attendance/records?year=2026&month=04"
# 期望：HTTP 200，JSON 返回 code=200

# 关键接口：通知已读（验 T1 修复）
curl -fsS -X POST -H "Authorization: Bearer <token>" \
  "https://<prod-domain>/api/sys/notice/<test_notice_id>/read"
# 期望：HTTP 200，code=200；后端 sys_notice_user.read_status=1
```

任意探活失败 → 立即进入第四节场景 B。

### 2.3 前端发布

**前置条件**：2.2 已完成且健康检查全部通过。

#### 2.3.1 填 manifest.json appid

文件：[`manifest.json`](../manifest.json)

需要填写两处：

```jsonc
{
  "appid": "<wx_xxxxxxxxxxxx>",        // 第 3 行
  ...
  "mp-weixin": {
    "appid": "<wx_xxxxxxxxxxxx>"       // 第 53 行
  }
}
```

来源：微信公众平台 → 开发管理 → 开发设置 → AppID(小程序ID)。

#### 2.3.2 切换生产 API 域名

文件：[`utils/config.js`](../utils/config.js) 第 7 行

```js
const DEFAULT_API_BASE_URL = 'https://<prod-domain>'   // ← 改成生产 HTTPS 域名，不带末尾斜杠
```

修改后再次运行：

```bash
VERIFY_RELEASE=1 npm run verify
```

必须 exit 0。

#### 2.3.3 微信公众平台「服务器域名」配置

进入：微信公众平台 → 开发管理 → 开发设置 → 服务器域名，**三类合法域名都要加**：

| 类别 | 值 |
|---|---|
| `request合法域名` | `https://<prod-domain>` |
| `socket合法域名` | `wss://<prod-domain>`（如使用 HTTPS 反代 WS） |
| `uploadFile合法域名` | `https://<prod-domain>` |

⚠️ 域名必须备案、必须 HTTPS / WSS、不带端口、不带路径。

#### 2.3.4 HBuilderX 上传体验版

1. HBuilderX 打开 `pengcheng-uniapp` 目录
2. 顶部菜单 → 发行 → 小程序-微信（仅适用于 uni-app）
3. 填写小程序 AppID 与版本号 / 备注（建议：`V1.0.0 - 首次正式版`）
4. 上传成功后，进入微信公众平台 → 版本管理 → 开发版 → 选为体验版
5. 生成体验版二维码

#### 2.3.5 体验版二维码分发

将二维码以截图形式发给 QA / 内部体验员（≥ 3 人，覆盖 iOS + Android），并附本次发布的体验范围说明。

---

## 三、灰度策略

### 3.1 内部体验阶段（24 小时）

| 项 | 标准 |
|---|---|
| 体验员数量 | ≥ 3 名内部员工 |
| 设备覆盖 | iOS 17+ × 1，Android 13+ × 1，旧 Android 10/11 × 1 |
| 体验时长 | 至少 24 小时跨日 |
| 验证用例 | [`MOBILE-DEV-TEST-PLAN.md`](./MOBILE-DEV-TEST-PLAN.md) 第 5.2 节 TC-01 ~ TC-15 |

### 3.2 关键监控指标（24h 内持续观察）

| 指标 | 告警阈值（任一触发即视为 P0） |
|---|---|
| 登录成功率 | < 95% |
| 打卡接口（含上传）成功率 | < 95% |
| 聊天发消息成功率 | < 98% |
| WebSocket 重连失败率 | > 5% |
| 后端 5xx 错误率 | > 1% |
| 后端关键接口 P95 延迟 | > 2s |

### 3.3 提交审核与正式发布

24h 无 P0 反馈后：

1. 微信公众平台 → 版本管理 → 开发版 → 提交审核
2. 审核通过后**先以 10% 灰度发布**（版本管理 → 灰度发布）
3. 灰度 24h 无 P0，逐步扩到 50% → 100%

任意阶段出现 P0 → 进入第四节场景 A。

---

## 四、回滚剧本

> 原则：**回滚顺序与发布顺序相反**：前端 → 后端 → 数据库。
> 但具体场景下不一定全部回滚，按下表识别故障层级，只回滚必要的部分。

### 场景 A：前端体验版 / 灰度版有问题（后端、SQL 都正常）

**典型现象**：仅前端崩溃、白屏、布局错乱、组件不兼容；后端日志正常、接口正常。

**步骤**（5 分钟内可完成）：

1. 微信公众平台 → 版本管理 → 线上版本 → **「版本回退」**到上一个稳定版
2. 同时撤回体验版 / 终止灰度
3. 通知所有体验员重新扫码刷新（微信端会自动拉到回退后的版本，但建议杀进程重进）
4. 在 issue tracker 创建 P0 单，记录现象 / 截图 / 复现步骤
5. ⚠️ **不要动后端、不要回滚数据库**

### 场景 B：后端有问题（数据库已升级，前端尚未发布或已发布）

**典型现象**：后端日志报错（NPE / SQL 异常 / 启动失败），探活失败，关键接口 5xx。

**步骤**：

1. 立即停服或切流到上一个 jar：

   ```bash
   sudo systemctl stop pengcheng-starter
   # 替换为预先备份的上一个 jar
   sudo cp /path/to/pengcheng-starter-v{prev}.jar.bak /path/to/pengcheng-starter.jar
   sudo systemctl start pengcheng-starter
   sudo journalctl -u pengcheng-starter -f -n 200
   ```

2. 健康检查恢复（参考 2.2 节探活命令）

3. **判断是否需要回滚 SQL**：
   - 如果旧 jar 不依赖新加的 `photo_url` 列（V1.0 之前的 jar 都是这种情况），**无需回滚 V10**，schema 向前兼容
   - 旧 jar 中并不存在显式列出 `photo_url` 的 INSERT/UPDATE 语句，故新增列不会引发旧 jar 的 SQL 异常
   - 如确需回滚 schema（如 DBA 强制要求保持 schema 与 jar 一致），按场景 C 操作

4. 如果前端已发布，按场景 A 同步回滚前端

5. 创建 P0 单，归档异常日志与最近一次部署 diff

### 场景 C：数据库 schema 有问题（极少见）

**典型现象**：执行 V10 后 `DESC` 失败 / 表结构异常 / 应用层大面积报 `Unknown column`。

**步骤**：

1. **必须先回滚后端 jar**（如果 jar 仍是 V1.0，含 `photoUrl` 字段的 INSERT 会因列消失而失败）：

   ```bash
   sudo systemctl stop pengcheng-starter
   sudo cp /path/to/pengcheng-starter-v{prev}.jar.bak /path/to/pengcheng-starter.jar
   ```

2. 执行回滚 SQL：

   ```bash
   mysql -h<prod_host> -u<user> -p<db_name> \
     < sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql
   ```

3. 验证回滚成功：

   ```sql
   DESC `attendance_record`;
   -- 期望：返回结果中不再包含 photo_url 列
   ```

4. 启动旧版 jar：

   ```bash
   sudo systemctl start pengcheng-starter
   ```

5. 如果前端已发布，按场景 A 同步回滚前端

6. P0 单归档：执行的 SQL、错误日志、备份文件路径

⚠️ **数据丢失声明**：执行 V10 回滚会丢失 `attendance_record.photo_url` 列上已落库的所有 URL（数据库列被删除），但对象存储（COS / 文件服务器）中的图片文件本身**不受影响**。如需还原 URL，可从备份文件 `attendance_record_backup_*.sql` 中按 `id` 恢复。

---

## 五、SQL 回滚脚本

本仓库 [`sql/rollback/`](../../sql/rollback/) 目录维护与 `sql/V*.sql` 一一对应的回滚脚本。

### 已交付

| 升级脚本 | 回滚脚本 |
|---|---|
| [`sql/V10__add_photo_url_to_attendance_record.sql`](../../sql/V10__add_photo_url_to_attendance_record.sql) | [`sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql`](../../sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql) |
| [`sql/V11__add_duration_to_chat_message.sql`](../../sql/V11__add_duration_to_chat_message.sql) | [`sql/rollback/V11__rollback_remove_duration_from_chat_message.sql`](../../sql/rollback/V11__rollback_remove_duration_from_chat_message.sql) |

### V10 回滚说明

```sql
-- 回滚 V10：从 attendance_record 移除 photo_url 列
-- ⚠️ 数据丢失：会丢失已上传的打卡照片 URL（数据库列），但文件存储中的图片不受影响
-- ⚠️ 兼容性：当前 V1.0 jar 中 ClockDTO 的 photoUrl 字段会让 MyBatis 在
--          INSERT/UPDATE 时显式列出 photo_url 列
--          因此回滚顺序必须是：先停服或回滚后端 jar → 再执行此脚本
ALTER TABLE `attendance_record` DROP COLUMN `photo_url`;
```

### V11 回滚说明

```sql
-- 回滚 V11：从 sys_chat_message 与 sys_chat_group_message 移除 duration 列
-- ⚠️ 数据丢失：会丢失两张表 duration 列上已落库的所有时长值，content 列里的语音 URL
--             和对象存储中的音频文件均不受影响
-- ⚠️ 兼容性：V1.1 后端 SysChatMessage / ChatGroupMessage 实体含 duration 字段，
--          MyBatis-Plus insert 会显式列出 `duration` 列；先回滚 jar 再执行此脚本，否则
--          新发送消息会报 "Unknown column 'duration'"
-- ⚠️ 用户体验：历史 V1.1 期间的 msgType=5 语音消息时长会丢失（气泡按 1 秒默认显示），
--             音频本身仍可播放
ALTER TABLE `sys_chat_message` DROP COLUMN `duration`;
ALTER TABLE `sys_chat_group_message` DROP COLUMN `duration`;
```

### V12 及以后（占位）

⚠️ **如本仓库 `sql/V12__*.sql` 或更高版本脚本已存在（可能由并行分支提交），请：**

1. 在 [`sql/rollback/`](../../sql/rollback/) 下同步创建 `V12__rollback_*.sql`
2. 在本节「已交付」表格中追加一行
3. 在第二节「2.1 数据库 schema 升级」执行清单中追加该脚本

回滚脚本编写规范：

- 文件名：`V<num>__rollback_<对应描述>.sql`
- 每个语句操作幂等或显式说明（如 `DROP COLUMN IF EXISTS` / `DROP INDEX IF EXISTS`）
- 文件头注释必须包含：操作目的、数据丢失影响、与后端 jar 的兼容性约束、备份建议

---

## 六、发布后验证清单

### 6.1 引用开发与测试计划中的用例

发布后**必须重跑**的 P0 用例（详见 [`MOBILE-DEV-TEST-PLAN.md`](./MOBILE-DEV-TEST-PLAN.md) 第 5.2 节）：

- [ ] **TC-01** 微信授权登录
- [ ] **TC-02** 手机号 + 短信验证码登录
- [ ] **TC-03** Token 过期自动跳登录页
- [ ] **TC-04** 通知点击后 `read_status=1`（验 T1 修复）
- [ ] **TC-05** 不拍照打卡上下班
- [ ] **TC-06** **拍照打卡**（验 T2/T3，本次 V1.0 核心新增功能，必跑）
- [ ] **TC-09** 客户报备 → 到访 → 成交
- [ ] **TC-10** 5 个申请表单提交
- [ ] **TC-11** 待审批通过 / 驳回
- [ ] **TC-12** 私聊文字 + 图片消息
- [ ] **TC-13** 群聊全流程

边界与稳定性（详见第 5.3 节）：

- [ ] **TC-20** 弱网 / 断网打卡
- [ ] **TC-21** WebSocket 断线重连
- [ ] **TC-22** TabBar Badge 在 H5 端不抛异常（验 T4）
- [ ] **TC-24** 401 自动重登
- [ ] **TC-25** iPhone 14 Pro / Android 全面屏安全区适配

### 6.2 仅生产环境才能验证的项

- [ ] HTTPS 证书有效期 ≥ 30 天，无浏览器告警
- [ ] CDN 缓存策略：静态资源带 hash，HTML 不缓存
- [ ] 微信公众平台三类合法域名实际拦截测试：从手机 4G 环境访问，不被拦截
- [ ] 后端日志在生产环境正常落盘，时间戳为生产时区
- [ ] 监控告警通道（钉钉 / 飞书 / 邮件）能正常收到测试告警
- [ ] 体验版二维码在外网（非公司 WiFi）可正常扫码进入

### 6.3 数据校验

- [ ] 灰度期间产生的打卡记录中，`photo_url` 字段写入正常（抽查 5 条）：

  ```sql
  SELECT id, user_id, clock_in_time, photo_url
    FROM attendance_record
   WHERE photo_url IS NOT NULL
   ORDER BY id DESC
   LIMIT 5;
  ```

- [ ] 通知已读修复（T1）：抽查灰度期间消息已读记录
  ```sql
  SELECT notice_id, user_id, read_status, read_time
    FROM sys_notice_user
   WHERE read_time >= '<灰度开始时间>'
   ORDER BY read_time DESC
   LIMIT 10;
  ```
  期望：`read_status=1` 且 `read_time` 非空

---

## 七、紧急联系人 / 应急响应

> ⚠️ 以下表格为占位，**请发布人在每次发版前更新当值人员信息**。
> 不要在仓库中提交真实手机号 / 邮箱（避免泄露），可用钉钉 ID / 飞书 ID 替代。

### 7.1 当值人员表（每次发版前填写）

| 角色 | 姓名 | 联系方式（钉钉/飞书） | 备注 |
|---|---|---|---|
| 发布执行人 | 待填 | 待填 | 主导本次发布 |
| 后端 Owner | 待填 | 待填 | jar 回滚 / 后端排障 |
| 前端 Owner | 待填 | 待填 | 体验版重发 / 前端排障 |
| DBA | 待填 | 待填 | SQL 升级 / 回滚执行 |
| 移动平台审核账号持有人 | 待填 | 待填 | 微信公众平台版本管理权限 |
| 值班 SRE | 待填 | 待填 | 监控告警响应 |

### 7.2 应急响应 SLA

| 故障级别 | 定义 | 响应时间 | 处理时间 |
|---|---|---|---|
| P0 | 登录 / 打卡 / 聊天主流程不可用 | 5 min 内 | 30 min 内回滚或修复 |
| P1 | 部分功能异常但不阻塞主流程 | 30 min 内 | 4h 内修复或降级 |
| P2 | 体验问题、UI 错位 | 4h 内 | 下个迭代修复 |

### 7.3 故障复盘

任何 P0 / P1 故障在恢复后 24h 内必须完成复盘：

- 触发现象 / 时间线
- 根因分析（5 Why）
- 受影响用户量 / 时长
- 修复动作
- 改进项（流程 / 监控 / 自动化）

复盘文档归档到 `doc/postmortems/`（如目录不存在则创建）。

---

## 附录 A：发布检查单（打印版）

发布人按此清单逐项打勾，全部完成后再点「上传体验版」按钮。

```
前置（T-1）
  [ ] git pull main 已是最新
  [ ] npm run verify exit 0
  [ ] VERIFY_RELEASE=1 npm run verify exit 0
  [ ] mvn package BUILD SUCCESS
  [ ] 备份 attendance_record 表
  [ ] 上一版 jar 已备份命名 .bak
  [ ] 当值人员表已填写

正式发布
  [ ] 2.1 SQL 升级执行
  [ ] 2.1 SQL 验证 DESC 包含 photo_url
  [ ] 2.2 后端 jar 部署 + restart
  [ ] 2.2 健康检查 actuator/health UP
  [ ] 2.2 关键接口探活 200
  [ ] 2.3.1 manifest.json appid 已填
  [ ] 2.3.2 utils/config.js 已切生产
  [ ] 2.3.3 微信三类合法域名已加
  [ ] 2.3.4 HBuilderX 上传体验版成功
  [ ] 2.3.5 体验版二维码已分发

24h 灰度
  [ ] 体验员 ≥ 3 名已开始测试
  [ ] 监控指标全部在阈值内
  [ ] TC-01~TC-15 P0 用例已跑

正式上线
  [ ] 提交审核
  [ ] 审核通过
  [ ] 灰度 10% 已开启
  [ ] 灰度 24h 无 P0
  [ ] 全量发布
  [ ] 6.1 / 6.2 / 6.3 验证全部完成
```

---

## 附录 B：相关文档索引

- 开发与测试计划：[`MOBILE-DEV-TEST-PLAN.md`](./MOBILE-DEV-TEST-PLAN.md)
- 前端开发快速上手：[`../QUICK-START.md`](../QUICK-START.md)
- APP 打包指南：[`../APP-BUILD-GUIDE.md`](../APP-BUILD-GUIDE.md)
- APP 图标制作：[`../APP-ICON-GUIDE.md`](../APP-ICON-GUIDE.md)
- 菜单与后端映射：[`MENU-AND-BACKEND.md`](./MENU-AND-BACKEND.md)
- API 配置入口：[`../utils/config.js`](../utils/config.js)
- 小程序 manifest：[`../manifest.json`](../manifest.json)
- 验证脚本（小程序）：[`../scripts/verify-mobile-miniapp.js`](../scripts/verify-mobile-miniapp.js)
- 验证脚本（API 映射）：[`../scripts/verify-app-api-mapping.js`](../scripts/verify-app-api-mapping.js)
- V10 升级 SQL：[`../../sql/V10__add_photo_url_to_attendance_record.sql`](../../sql/V10__add_photo_url_to_attendance_record.sql)
- V10 回滚 SQL：[`../../sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql`](../../sql/rollback/V10__rollback_remove_photo_url_from_attendance_record.sql)
