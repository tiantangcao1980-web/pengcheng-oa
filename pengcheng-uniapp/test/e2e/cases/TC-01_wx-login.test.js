/**
 * TC-01 微信授权登录（首次）
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-01
 * 期望：微信授权登录 → 选头像/昵称 → 进入工作台，tab 4 项可见，工作台 stats 有数据
 *
 * ⚠️ 自动化局限：
 *   微信小程序「getUserProfile / chooseAvatar」是系统弹窗，automator 仅能「触发」无法「点确认」。
 *   实际真机授权弹窗确认需手工 / 或在 IDE 模拟环境提前授权。
 *   因此本用例骨架仅断言：
 *     1) 登录页可正常打开并出现「微信授权登录」按钮
 *     2) 点击后 mock 走通的情况下能跳到工作台
 *
 * 前置：
 *   - 微信开发者工具已开启自动化端口
 *   - 后端 /api/app/auth/login（微信 code 通道）可用
 *   - 测试环境放行 mockOpenId（fixtures/users.js 配置）
 */

const { describe, it, before, after, afterEach } = require('mocha')
const { launch, teardown, dumpFailure } = require('../helpers/app.js')
const { expectVisible, expectRoute, expectTabBarTexts } = require('../helpers/assertions.js')

describe('TC-01 微信授权登录', function () {
  this.timeout(60000)

  let miniProgram
  let page

  before(async () => {
    const ctx = await launch()
    miniProgram = ctx.miniProgram
    page = ctx.page
  })

  afterEach(async function () {
    if (this.currentTest && this.currentTest.state === 'failed') {
      await dumpFailure(miniProgram, page, 'TC-01')
    }
  })

  after(async () => {
    await teardown(miniProgram)
  })

  it('登录页有「微信授权登录」入口', async () => {
    await miniProgram.reLaunch('/pages/login/index')
    page = await miniProgram.currentPage()
    await page.waitFor(500)
    await expectVisible(page, '.btn-wx-login, .wx-login-btn, button[open-type="getUserInfo"]',
      '登录页未找到微信授权登录按钮')
  })

  it('点击微信授权登录后能进入工作台并显示 4 个 tab', async () => {
    // 真机授权弹窗在 IDE 模拟器中通常自动通过；CI 需提前在 IDE「详情-本地设置」开启自动通过
    const btn = await page.$('.btn-wx-login, .wx-login-btn, button[open-type="getUserInfo"]')
    if (btn) await btn.tap()

    // 等待授权回调 + reLaunch
    await miniProgram.waitFor(3000)

    await expectRoute(miniProgram, 'pages/workbench/index', '授权登录后未跳转到工作台')
    await expectTabBarTexts(miniProgram, ['工作台', '消息', '通讯录', '我的'])
  })
})
