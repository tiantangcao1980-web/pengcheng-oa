## 改动概述

<!-- 一句话说明本 PR 解决了什么问题；改动范围（前端 / 后端 / SQL / 配置）。 -->

## 关联 issue

<!-- 例：Closes #123，或 V3.x 计划中的 Track 编号 -->

## 测试方式

- [ ] 已跑 `npm run verify` 通过（pengcheng-uniapp）
- [ ] 已跑 `mvn -DskipTests test-compile` 通过
- [ ] 涉及 schema 变更：已加 V?? + V?? rollback 脚本
- [ ] 涉及 API 路径：在 `pengcheng-uniapp/utils/api.js` 的相应分组下加导出
- [ ] 涉及移动端：已在真机/小程序模拟器自测主流程

## 风险评估

<!-- 影响面 / 回滚方案 / 是否需要数据迁移 / 是否破坏向后兼容 -->

## 验收标准

<!-- 可被 reviewer 一条条勾验的可观测指标，例如：
- 登录后 token 写入 localStorage
- 接口 /api/foo 返回 code=0
- 表 t_xxx 新增字段 yyy 默认值正确
-->
