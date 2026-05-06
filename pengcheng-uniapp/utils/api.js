/**
 * API 接口定义
 * 所有后端接口统一管理
 */
import { get, post, put, del, upload } from './request.js'

// ==================== 认证相关 ====================

/** 微信小程序登录 */
export const wxLogin = (data) => post('/api/app/auth/login', data)

/** 发送短信验证码 */
export const sendSmsCode = (data) => post('/api/app/auth/sms-code', data)

/** 获取当前用户信息 */
export const getUserInfo = () => get('/api/auth/info')

/** 获取个人资料 */
export const getProfile = () => get('/api/auth/profile')

/** 更新个人资料 */
export const updateProfile = (data) => put('/api/auth/profile', data)

/** App端获取个人资料 */
export const getAppProfile = () => get('/api/app/auth/profile')

/** App端更新个人资料（头像、昵称、邮箱、手机、性别） */
export const updateAppProfile = (data) => put('/api/app/auth/profile', data)

/** App端上传头像（无需文件管理权限） */
export const uploadAvatar = (filePath) => upload('/api/app/auth/upload-avatar', filePath)

/** 修改密码 */
export const changePassword = (data) => post('/api/auth/password', data)

/** App端修改密码 */
export const changeAppPassword = (data) => post('/api/app/auth/password', data)

/** 退出登录 */
export const logout = () => post('/api/auth/logout')

// ==================== 私聊相关 ====================

/** 发送私聊消息 */
export const sendMessage = (data) => post('/api/sys/chat/send', data)

/** 获取聊天记录 */
export const getChatHistory = (targetId, page = 1, pageSize = 20) =>
  get(`/api/sys/chat/history/${targetId}`, { page, pageSize })

/** 获取最近联系人 */
export const getRecentContacts = () => get('/api/sys/chat/contacts')

/** 获取用户列表（通讯录） */
export const getChatUsers = () => get('/api/sys/chat/users')

/** 标记消息已读 */
export const markAsRead = (senderId) => post(`/api/sys/chat/read/${senderId}`)

/** 获取未读消息数 */
export const getUnreadCount = () => get('/api/sys/chat/unread-count')

/** 获取消息统计 */
export const getMessageStats = () => get('/api/sys/chat/stats')

/** 检查用户是否在线 */
export const checkOnline = (userId) => get(`/api/sys/chat/online/${userId}`)

/** 清空聊天记录 */
export const clearChatHistory = (targetId) => del(`/api/sys/chat/clear/${targetId}`)

/** 拉黑用户 */
export const blockUser = (targetId) => post(`/api/sys/chat/block/${targetId}`)

/** 取消拉黑 */
export const unblockUser = (targetId) => del(`/api/sys/chat/block/${targetId}`)

/** 获取黑名单 */
export const getBlacklist = () => get('/api/sys/chat/blacklist')

/** 检查是否拉黑 */
export const checkBlocked = (targetId) => get(`/api/sys/chat/blocked/${targetId}`)

// ==================== 群聊相关 ====================

/** 创建群聊 */
export const createGroup = (data) => post('/api/chat/group/create', data)

/** 获取我的群列表 */
export const getGroupList = () => get('/api/chat/group/list')

/** 获取群详情 */
export const getGroupDetail = (groupId) => get(`/api/chat/group/${groupId}`)

/** 更新群信息 */
export const updateGroup = (data) => put('/api/chat/group/update', data)

/** 解散群聊 */
export const dissolveGroup = (groupId) => del(`/api/chat/group/${groupId}`)

/** 退出群聊 */
export const quitGroup = (groupId) => post(`/api/chat/group/${groupId}/quit`)

/** 获取群成员列表 */
export const getGroupMembers = (groupId) => get(`/api/chat/group/${groupId}/members`)

/** 添加群成员 */
export const addGroupMembers = (groupId, userIds) =>
  post(`/api/chat/group/${groupId}/members`, { userIds })

/** 移除群成员 */
export const removeGroupMember = (groupId, memberId) =>
  del(`/api/chat/group/${groupId}/members/${memberId}`)

/** 设置/取消群管理员 */
export const setGroupAdmin = (groupId, memberId, isAdmin) =>
  post(`/api/chat/group/${groupId}/admin/${memberId}?isAdmin=${Boolean(isAdmin)}`)

/** 发送群消息 */
export const sendGroupMessage = (groupId, data) =>
  post(`/api/chat/group/${groupId}/message`, data)

/** 获取群消息历史 */
export const getGroupMessages = (groupId, page = 1, pageSize = 50) =>
  get(`/api/chat/group/${groupId}/messages`, { page, pageSize })

/** 转让群主 */
export const transferGroupOwner = (groupId, newOwnerId) =>
  post(`/api/chat/group/${groupId}/transfer/${newOwnerId}`)

// ==================== 文件相关 ====================

/** 上传文件 */
export const uploadFile = (filePath) => upload('/api/sys/file/upload', filePath)

// ==================== 系统通知 ====================

/** 获取通知列表 */
export const getNoticeList = (page = 1, pageSize = 10) =>
  get('/api/sys/notice/my', { page, pageSize })

/** 标记通知已读 */
export const readNotice = (id) => post(`/api/sys/notice/read/${id}`)

// ==================== 工作台 ====================

/** 获取工作台数据 */
export const getWorkbench = () => get('/api/app/workbench')

// ==================== 客户管理 ====================

/** 客户报备 */
export const reportCustomer = (data) => post('/api/app/customer/report', data)

/** 搜索项目（报备选择） */
export const searchCustomerProjects = (keyword) => get('/api/app/customer/projects', { keyword })

/** 搜索联盟商（报备选择） */
export const searchCustomerAlliances = (keyword) => get('/api/app/customer/alliances', { keyword })

/** 成交记录选项 */
export const getCustomerDeals = () => get('/api/app/customer/deals')

/** 客户列表 */
export const getCustomerList = (params) => get('/api/app/customer/list', params)

/** 客户详情 */
export const getCustomerDetail = (id) => get(`/api/app/customer/${id}`)

/** 录入到访 */
export const addCustomerVisit = (data) => post('/api/app/customer/visit', data)

/** 录入成交 */
export const addCustomerDeal = (data) => post('/api/app/customer/deal', data)

// ==================== 考勤管理 ====================

/** GPS 打卡 */
export const clockAttendance = (data) => post('/api/app/attendance/clock', data)

/** 扫码签到 */
export const signAttendance = (data) => post('/api/app/attendance/sign', data)

/** 考勤记录查询 */
export const getAttendanceRecords = (params) => get('/api/app/attendance/records', params)

/** 月度考勤汇总 */
export const getAttendanceMonthly = (params) => get('/api/app/attendance/monthly', params)

// ==================== 请假/调休 ====================

/** 请假申请 */
export const applyLeave = (data) => post('/api/app/leave/apply', data)

/** 调休申请 */
export const applyCompensate = (data) => post('/api/app/leave/compensate', data)

/** 请假/调休记录列表 */
export const getLeaveList = (params) => get('/api/app/leave/list', params)

// ==================== 付款申请 ====================

/** 报销申请 */
export const applyExpense = (data) => post('/api/app/payment/expense', data)

/** 垫佣申请 */
export const applyAdvance = (data) => post('/api/app/payment/advance', data)

/** 预付佣申请 */
export const applyPrepay = (data) => post('/api/app/payment/prepay', data)

/** 付款申请记录列表 */
export const getPaymentList = (params) => get('/api/app/payment/list', params)

/** 小程序真实支付下单 */
export const createPaymentOrder = (data) => post('/api/app/pay/create', data)

// ==================== 审批中心 ====================

/** 待审批列表 */
export const getApprovalPending = () => get('/api/app/approval/pending')

/** 审批详情 */
export const getApprovalDetail = (id, type) => get(`/api/app/approval/${id}`, { type })

/** 审批操作（通过/驳回） */
export const submitApproval = (id, data) => post(`/api/app/approval/${id}/approve`, data)

// ==================== AI 助手 ====================

/** AI 对话 */
export const aiChat = (data) => post('/api/app/ai/chat', data)

/** AI 营销文案生成 */
export const aiCopywriting = (data) => post('/api/app/ai/copywriting', data)

// ==================== 财务 - 佣金（admin 端复用） ====================
// 注：admin 端接口需 realty:commission:* 权限，App 端用户登录态会带 token 调用，由后端鉴权裁决；测试 / fallback 场景下若 401/403，前端 toast 提示即可。

/** 佣金分页查询（status / period / projectId 等） */
export const getCommissionPage = (params) => get('/api/admin/commission/page', params)

/** 佣金创建 */
export const createCommission = (data) => post('/api/admin/commission/create', data)

/** 佣金审核（财务）*/
export const auditCommission = (data) => post('/api/admin/commission/audit', data)

/** 佣金变更日志 */
export const getCommissionChangelog = (commissionId) =>
  get('/api/admin/commission/changelog', { commissionId })

/** 检查结佣触发条件 */
export const checkCommissionSettlement = (dealId) =>
  get('/api/admin/commission/settlement/check', { dealId })

// ==================== 财务 - 应收回款 ====================

/** 创建回款计划 */
export const createReceivablePlan = (data) => post('/api/admin/receivable/plan', data)

/** 分页查询回款计划 */
export const pageReceivablePlans = (data) => post('/api/admin/receivable/plan/page', data)

/** 登记到账 */
export const registerReceivableRecord = (data) => post('/api/admin/receivable/record', data)

/** 查询某分期的所有到账流水 */
export const listReceivableRecords = (planId) =>
  get(`/api/admin/receivable/record/list/${planId}`)

/** 未处理的应收告警列表（含逾期标识） */
export const listOpenReceivableAlerts = () => get('/api/admin/receivable/alert/open')

/** 回款总览统计 */
export const getReceivableStats = () => get('/api/admin/receivable/stats')

/** 手动触发逾期扫描（运维） */
export const runReceivableOverdueCheck = () =>
  post('/api/admin/receivable/check/overdue')

// ==================== 项目 ====================

/** 项目分页查询 */
export const getProjectPage = (params) => get('/api/admin/project/page', params)

/** 项目详情 */
export const getProjectDetail = (id) => get(`/api/admin/project/${id}`)

/** 创建项目 */
export const createProject = (data) => post('/api/admin/project/create', data)

/** 编辑项目 */
export const updateProject = (data) => put('/api/admin/project/update', data)

/** 录入 / 更新佣金规则 */
export const saveProjectCommissionRule = (data) =>
  post('/api/admin/project/commission-rule', data)

/** 审批佣金规则 */
export const approveProjectCommissionRule = (ruleId, approved) =>
  post(`/api/admin/project/commission-rule/approve?ruleId=${ruleId}&approved=${approved}`)

/** 项目当前生效的佣金规则 */
export const getActiveProjectCommissionRule = (projectId) =>
  get(`/api/admin/project/commission-rule/active/${projectId}`)

/** 项目佣金规则全部版本 */
export const getProjectCommissionRuleVersions = (projectId) =>
  get(`/api/admin/project/commission-rule/versions/${projectId}`)

// ==================== 成交确认 ====================
// 注：当前后端无独立 /api/admin/customer/deal/{id}/confirm 端点，
// 沿用 App 端 /api/app/customer/deal（创建）+ /api/admin/customer/deal/update（修改）。

/** 成交记录更新（admin） */
export const updateCustomerDeal = (data) => post('/api/admin/customer/deal/update', data)

/** 成交确认（兼容包装）：优先调 admin update，回退 app deal 录入 */
export const confirmCustomerDeal = async (id, data) => {
  try {
    return await updateCustomerDeal({ ...data, customerId: Number(id) })
  } catch (e) {
    // 没有 update 权限或后端未开放，则视为新增
    return await post('/api/app/customer/deal', { ...data, customerId: Number(id) })
  }
}
