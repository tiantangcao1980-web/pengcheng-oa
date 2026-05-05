/**
 * miniprogram-automator helper
 * ──────────────────────────────────────────────────────
 * 提供：launch / connect、loginAs、navigateTo、takeSnapshot、dumpFailure 等通用入口。
 * 这是骨架文件 —— 没装 miniprogram-automator 时 require() 会抛错，但脚本本身合法可读。
 */

const fs = require('fs')
const path = require('path')

let automator = null
try {
  // 延迟 require，未安装依赖时不阻塞文件加载（CI 错误信息更可读）
  automator = require('miniprogram-automator')
} catch (err) {
  // 在测试入口被实际调用时才 throw
}

const configPath = path.resolve(__dirname, '..', 'automator.config.json')
const config = JSON.parse(fs.readFileSync(configPath, 'utf8'))

const cliPath = process.env.WX_DEVTOOLS_CLI || config.cliPath
const projectPath = process.env.WX_PROJECT_PATH
  || path.resolve(__dirname, '..', config.projectPath)
const port = Number(process.env.WX_AUTOMATOR_PORT || config.port || 9420)
const outputDir = path.resolve(__dirname, '..', config.outputDir || './output')

const ensureOutputDir = () => {
  if (!fs.existsSync(outputDir)) {
    fs.mkdirSync(outputDir, { recursive: true })
  }
}

const requireAutomator = () => {
  if (!automator) {
    throw new Error(
      '未安装 miniprogram-automator。请先运行 `npm install` 再执行 E2E 测试。'
    )
  }
  return automator
}

/**
 * 启动微信开发者工具并连接已编译的小程序
 * @returns {Promise<{ miniProgram, page }>}
 */
async function launch () {
  const am = requireAutomator()
  ensureOutputDir()

  const miniProgram = await am.launch({
    cliPath,
    projectPath,
    port,
    timeout: config.timeout?.launch || 60000
  })

  // 默认进入登录页（首次没有 token）；若已有 token 走 reLaunch 到工作台
  const page = await miniProgram.currentPage()
  return { miniProgram, page }
}

/**
 * 连接已经打开的微信开发者工具实例（IDE 已开启自动化端口）
 */
async function connect () {
  const am = requireAutomator()
  ensureOutputDir()
  const miniProgram = await am.connect({
    wsEndpoint: `ws://127.0.0.1:${port}`
  })
  const page = await miniProgram.currentPage()
  return { miniProgram, page }
}

/**
 * 跳转到指定页面（reLaunch 强制重置栈，避免脏状态）
 */
async function navigateTo (miniProgram, route) {
  const fullRoute = route.startsWith('/') ? route : `/${route}`
  await miniProgram.reLaunch(fullRoute)
  return miniProgram.currentPage()
}

/**
 * 用 fixture 账号走「手机号 + 短信验证码」登录
 * 前置：后端测试 channel 已开启固定验证码（SMS_CODE）
 * 实现要点：
 *   1. reLaunch 到 /pages/login/index
 *   2. 输入手机号 → 点击「获取验证码」
 *   3. 输入验证码 → 点击「登录」
 *   4. 等待跳转到工作台 tab
 */
async function loginAs (miniProgram, role = 'employee') {
  const users = require('../fixtures/users.js')
  const user = users.byRole(role)

  // 短路径：环境变量直接给了 token，则注入 storage 跳过登录
  if (user.bypassToken) {
    await miniProgram.callWxMethod('setStorageSync', 'token', user.bypassToken)
    await miniProgram.reLaunch('/pages/workbench/index')
    return miniProgram.currentPage()
  }

  await miniProgram.reLaunch('/pages/login/index')
  const loginPage = await miniProgram.currentPage()

  // 这里的 selector 需要后续根据 pages/login/index.vue 的实际结构调整
  // 留 TODO 给真实联调阶段：
  //   - 手机号输入框：通常是 <input class="phone-input" /> 或 uview-plus 的 u-input
  //   - 发送验证码按钮：<button class="send-code-btn">
  //   - 验证码输入框：<input class="code-input" />
  //   - 登录按钮：<button class="login-btn">
  await loginPage.waitFor(500)

  const phoneInput = await loginPage.$('.phone-input, input[placeholder*="手机"]')
  if (phoneInput) await phoneInput.input(user.phone)

  const sendCodeBtn = await loginPage.$('.send-code-btn, .btn-send-code')
  if (sendCodeBtn) await sendCodeBtn.tap()
  await loginPage.waitFor(800)

  const codeInput = await loginPage.$('.code-input, input[placeholder*="验证码"]')
  if (codeInput) await codeInput.input(user.smsCode)

  const loginBtn = await loginPage.$('.login-btn, .btn-login')
  if (loginBtn) await loginBtn.tap()

  // 等待 reLaunch 到工作台
  await miniProgram.waitFor(2000)
  return miniProgram.currentPage()
}

/**
 * 截屏到 output/<name>-<timestamp>.png
 */
async function takeSnapshot (page, name) {
  ensureOutputDir()
  const ts = new Date().toISOString().replace(/[:.]/g, '-')
  const file = path.join(outputDir, `${name}-${ts}.png`)
  await page.screenshot?.({ path: file, fullPage: true })
  return file
}

/**
 * 失败时 dump：当前 wxml + 截屏，便于 CI artifact 上传
 */
async function dumpFailure (miniProgram, page, caseId) {
  ensureOutputDir()
  const ts = new Date().toISOString().replace(/[:.]/g, '-')
  const base = path.join(outputDir, `${caseId}-FAIL-${ts}`)

  try {
    if (page) {
      const wxml = await page.wxml?.()
      if (wxml) fs.writeFileSync(`${base}.wxml`, wxml)
      await page.screenshot?.({ path: `${base}.png`, fullPage: true })
    }
  } catch (e) {
    fs.writeFileSync(`${base}.dump-error.txt`, String(e && e.stack || e))
  }
  return base
}

/**
 * 安全 disconnect / close —— afterEach 调用
 */
async function teardown (miniProgram) {
  if (!miniProgram) return
  try {
    await miniProgram.disconnect()
  } catch (e) {
    // 已关闭则忽略
  }
}

/**
 * 等待页面 url 包含子串（reLaunch / navigateBack 后用）
 */
async function waitForRoute (miniProgram, sub, timeout = 10000) {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    const p = await miniProgram.currentPage()
    if (p && p.path && p.path.indexOf(sub) >= 0) return p
    await miniProgram.waitFor?.(200)
  }
  throw new Error(`waitForRoute 超时：未跳转到包含 "${sub}" 的页面`)
}

module.exports = {
  config,
  launch,
  connect,
  navigateTo,
  loginAs,
  takeSnapshot,
  dumpFailure,
  teardown,
  waitForRoute
}
