/**
 * TC-02 手机号 + 短信验证码登录
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-02
 * 期望：倒计时 60s 正常，登录成功后跳工作台
 *
 * 前置：
 *   - 后端测试 channel 启用固定验证码（环境变量 SMS_CODE）
 *   - fixtures/users.js 中的占位手机号通过 TEST_PHONE_EMPLOYEE 覆盖
 */

const { describe, it, before, after, afterEach } = require('mocha')
const assert = require('assert')
const { launch, loginAs, teardown, dumpFailure } = require('../helpers/app.js')
const { expectRoute, expectTabBarTexts, expectVisible } = require('../helpers/assertions.js')

describe('TC-02 手机号 + 短信验证码登录', function () {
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
      await dumpFailure(miniProgram, page, 'TC-02')
    }
  })

  after(async () => { await teardown(miniProgram) })

  it('点击「获取验证码」按钮后开始倒计时', async () => {
    await miniProgram.reLaunch('/pages/login/index')
    page = await miniProgram.currentPage()
    await page.waitFor(500)

    const phoneInput = await expectVisible(page, '.phone-input, input[placeholder*="手机"]')
    await phoneInput.input(process.env.TEST_PHONE_EMPLOYEE || '13800138001')

    const sendBtn = await expectVisible(page, '.send-code-btn, .btn-send-code')
    await sendBtn.tap()

    await page.waitFor(800)
    // 倒计时按钮文本通常变为「59s 后重发」之类，断言含数字
    const sendBtnAfter = await page.$('.send-code-btn, .btn-send-code')
    const txt = sendBtnAfter ? await sendBtnAfter.text() : ''
    assert.ok(/\d/.test(txt), `「获取验证码」未进入倒计时，按钮文本: "${txt}"`)
  })

  it('输入正确验证码后能登录并跳工作台', async () => {
    // 直接走 helper，覆盖完整流程
    await loginAs(miniProgram, 'employee')
    await expectRoute(miniProgram, 'pages/workbench/index', '登录后未跳工作台')
    await expectTabBarTexts(miniProgram, ['工作台', '消息', '通讯录', '我的'])
  })
})
