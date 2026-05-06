# MasterLife uniapp 设计 DNA

## Purpose
让"销售 + 财务 + 项目管理"三类业务在一个微信小程序 / H5 / APP 内自然过渡，对齐微信原生体验。

## Aesthetic Direction
- 主调：微信生态绿（`#07C160`） + 中性灰（`#1A1A1A` / `#666` / `#999`）
- 卡片化：纯白卡片（`#FFF`）+ 灰色页面背景（`#F0F0F0`）
- 状态色：信息蓝 `#1890FF` / 成功绿 `#52C41A` / 警告橙 `#FA8C16` / 危险红 `#F5222D` / 青色 `#13C2C2`
- 不用模糊渐变 / 不用紫色 / 不用 dark mode (V1 不上)

## Typography
- 主字号：标题 30rpx / 正文 26rpx / 辅助 22rpx / 价格金额 30rpx 加粗
- 字重：常规 400 / 强调 500 / 标题 600 / 价格 600
- 不指定具体字体，遵循微信小程序系统字体（PingFang SC / Roboto）

## Layout Strategy
- 所有列表页结构：`filter-bar` + `scroll-view list-scroll` + 空态 + （右下 FAB）
- 所有详情页结构：`scroll-view content` + 多张 `card` + 底部 fixed action bar（带安全区）
- 弹窗用 `u-popup` mode="bottom"（表单）/ "center"（确认）

## Color Tokens
| Token | 值 | 用途 |
|---|---|---|
| brand.primary | #07C160 | 主按钮 / 选中态 / 链接 |
| bg.page | #F0F0F0 | 页面底色 |
| bg.card | #FFFFFF | 卡片 |
| text.primary | #1A1A1A | 标题 |
| text.regular | #333333 | 正文 |
| text.secondary | #666666 | 辅助 |
| text.placeholder | #999999 / #C0C0C0 | 占位 |
| border | #E8E8E8 / #F0F0F0 / #F8F8F8 | 分割 |
| status.info | #1890FF / #E6F7FF | 报备 / 待审核 |
| status.success | #52C41A / #F6FFED | 已到访 / 已审核 |
| status.warn | #FA8C16 / #FFF7E6 | 已成交 / 部分到账 |
| status.danger | #F5222D / #FFF1F0 | 逾期 / 驳回 |
| status.cyan | #13C2C2 / #E6FFFB | 已结算 |

## Interaction
- 所有可点击元素 `&:active` 给 `#FAFAFA` 反馈
- 加载用三点闪烁；流式用 typewriter 动画（30ms / step）
- 错误统一 `uni.showToast({icon:'none'})` + 业务关键操作用 `uni.showModal`

## Page Templates Available
- 列表：`pages/customer/list.vue`（既有样板）
- 详情 + 表单弹窗：`pages/customer/detail.vue`（既有样板）
- 财务列表新模板：`pages/commission/list.vue` / `pages/receivable/list.vue`
- 表单确认页：`pages/dealConfirm/index.vue`
- AI 对话：`pages/ai/chat.vue`（含 topbar + 历史 + 客户分析 + 流式开关）
