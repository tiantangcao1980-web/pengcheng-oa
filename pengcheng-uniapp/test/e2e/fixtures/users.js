/**
 * 测试账号 fixture
 * ──────────────────────────────────────────────────────
 * 真实手机号、密码、token 严禁硬编码到本文件。
 * 所有敏感字段必须通过环境变量注入：
 *   TEST_PHONE_EMPLOYEE / TEST_PHONE_MANAGER  —— 真实可收码的测试手机号
 *   SMS_CODE                                  —— 测试环境固定短信验证码（后端在测试 channel 下放行）
 *   TEST_WX_OPENID_EMPLOYEE / TEST_WX_OPENID_MANAGER —— 微信授权登录回放用 openId（如有 mock）
 *
 * 占位号段说明：
 *   13800138xxx / 13800138yyy 这类是工信部保留测试号段，不会真打到外部用户。
 *   若 CI 环境只有 mock 短信通道，使用 SMS_CODE=000000 是合规的。
 */

const env = (key, fallback = '') => {
  const v = process.env[key]
  return v === undefined || v === null ? fallback : String(v)
}

const employee = {
  role: 'employee',
  // 占位手机号；真实值通过环境变量覆盖
  phone: env('TEST_PHONE_EMPLOYEE', '13800138001'),
  smsCode: env('SMS_CODE', '000000'),
  // 微信小程序授权登录使用：测试环境可由后端返回固定 openId
  mockOpenId: env('TEST_WX_OPENID_EMPLOYEE', ''),
  // 可选：用于直接预置 token（跳过登录的烟雾测试）
  bypassToken: env('TEST_TOKEN_EMPLOYEE', ''),
  expectedTabs: ['工作台', '消息', '通讯录', '我的']
}

const manager = {
  role: 'manager',
  phone: env('TEST_PHONE_MANAGER', '13800138002'),
  smsCode: env('SMS_CODE', '000000'),
  mockOpenId: env('TEST_WX_OPENID_MANAGER', ''),
  bypassToken: env('TEST_TOKEN_MANAGER', ''),
  expectedTabs: ['工作台', '消息', '通讯录', '我的']
}

module.exports = {
  employee,
  manager,
  byRole(role) {
    if (role === 'manager') return manager
    return employee
  }
}
