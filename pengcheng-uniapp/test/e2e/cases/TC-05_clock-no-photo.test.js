/**
 * TC-05 不拍照打卡（上班 → 下班）
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-05
 * 期望：状态卡片显示两条时间（上班打卡时间 + 下班打卡时间）
 *
 * ⚠️ 自动化局限：
 *   - 定位权限弹窗（getLocation）需提前在 IDE「详情-本地设置-不校验合法域名」并预授权
 *   - 真实 GPS 定位测试需真机；automator 默认走 mock 经纬度
 *
 * 前置：
 *   - 已登录 employee 账号
 *   - 后端今日没有打卡记录（或测试 setup 清理）
 */

const { describe, it, before, after, afterEach } = require('mocha')
const { launch, loginAs, teardown, dumpFailure, navigateTo } = require('../helpers/app.js')
const { expectVisible, expectText, expectToast } = require('../helpers/assertions.js')

describe('TC-05 不拍照打卡（上班 → 下班）', function () {
  this.timeout(120000)

  let miniProgram
  let page

  before(async () => {
    const ctx = await launch()
    miniProgram = ctx.miniProgram
    page = ctx.page
    await loginAs(miniProgram, 'employee')
  })

  afterEach(async function () {
    if (this.currentTest && this.currentTest.state === 'failed') {
      await dumpFailure(miniProgram, page, 'TC-05')
    }
  })

  after(async () => { await teardown(miniProgram) })

  it('上班打卡（不拍照）成功', async () => {
    page = await navigateTo(miniProgram, '/pages/attendance/clock')
    await page.waitFor(1500)

    // 关闭拍照开关（如默认开启）
    const photoToggle = await page.$('.photo-switch, .toggle-photo')
    if (photoToggle) await photoToggle.tap()

    const clockInBtn = await expectVisible(page, '.clock-in-btn, .btn-clock-in')
    await clockInBtn.tap()

    await expectToast(miniProgram, '打卡成功', 5000)

    // 状态卡片显示上班打卡时间
    await expectText(page, '.status-card, .clock-status', ':')
  })

  it('下班打卡（不拍照）成功，状态卡片应有两条时间', async () => {
    // 模拟：在真实流程中需等过 1 分钟才能下班打卡；测试环境后端通常放开间隔限制
    const clockOutBtn = await page.$('.clock-out-btn, .btn-clock-out')
    if (clockOutBtn) await clockOutBtn.tap()
    await expectToast(miniProgram, '打卡成功', 5000)

    // 断言状态卡片渲染两条时间（粗略：含两个冒号格式）
    const card = await expectVisible(page, '.status-card, .clock-status')
    const text = await card.text()
    const timeMatches = (text || '').match(/\d{1,2}:\d{2}/g) || []
    require('assert').ok(
      timeMatches.length >= 2,
      `状态卡片缺少完整上下班时间，命中 ${timeMatches.length} 个：${text}`
    )
  })
})
