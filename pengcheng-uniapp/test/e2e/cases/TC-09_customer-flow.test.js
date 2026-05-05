/**
 * TC-09 客户全流程：报备 → 列表 → 详情 → 录入到访 → 录入成交
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-09
 * 期望：状态从「已报备」→「已到访」→「已成交」
 *
 * 前置：
 *   - 已登录 employee
 *   - 后端有可用的项目数据（楼盘 / 客户类型字典）
 */

const { describe, it, before, after, afterEach } = require('mocha')
const { launch, loginAs, teardown, dumpFailure, navigateTo } = require('../helpers/app.js')
const { expectVisible, expectText, expectToast } = require('../helpers/assertions.js')

describe('TC-09 客户全流程', function () {
  this.timeout(180000)

  let miniProgram
  let page
  // 用动态后缀防止重复创建冲突
  const customerName = `E2E客户_${Date.now().toString(36)}`
  const customerPhone = '13800139' + String(Math.floor(Math.random() * 1000)).padStart(3, '0')

  before(async () => {
    const ctx = await launch()
    miniProgram = ctx.miniProgram
    page = ctx.page
    await loginAs(miniProgram, 'employee')
  })

  afterEach(async function () {
    if (this.currentTest && this.currentTest.state === 'failed') {
      await dumpFailure(miniProgram, page, 'TC-09')
    }
  })

  after(async () => { await teardown(miniProgram) })

  it('客户报备表单提交后跳列表', async () => {
    page = await navigateTo(miniProgram, '/pages/customer/report')
    await page.waitFor(800)

    const nameInput = await expectVisible(page, '.name-input, input[placeholder*="姓名"]')
    await nameInput.input(customerName)

    const phoneInput = await expectVisible(page, '.phone-input, input[placeholder*="手机"]')
    await phoneInput.input(customerPhone)

    // 楼盘/项目 picker —— 仅触发，选第一项
    const projectPicker = await page.$('.project-picker, picker[name="project"]')
    if (projectPicker) await projectPicker.tap()
    await page.waitFor(500)

    const submitBtn = await expectVisible(page, '.submit-btn, .btn-submit')
    await submitBtn.tap()
    await expectToast(miniProgram, '报备成功', 5000)
  })

  it('列表能找到刚报备的客户，状态为「已报备」', async () => {
    page = await navigateTo(miniProgram, '/pages/customer/list')
    await page.waitFor(1000)

    // 列表筛选 —— 直接搜索手机号
    const searchInput = await page.$('.search-input, input[placeholder*="搜索"]')
    if (searchInput) await searchInput.input(customerPhone)
    await page.waitFor(800)

    await expectText(page, '.customer-item, .customer-card', customerName)
    await expectText(page, '.customer-item .status, .status-tag', '已报备')
  })

  it('点击进详情 → 录入到访 → 状态「已到访」', async () => {
    const item = await expectVisible(page, '.customer-item, .customer-card')
    await item.tap()
    await page.waitFor(1000)

    page = await miniProgram.currentPage()
    const visitBtn = await expectVisible(page, '.btn-visit, .record-visit-btn')
    await visitBtn.tap()
    await page.waitFor(500)

    // 弹窗或新页面填到访信息（表单 placeholder 可能是「到访时间」）
    const confirmBtn = await page.$('.btn-confirm, .submit-btn')
    if (confirmBtn) await confirmBtn.tap()
    await expectToast(miniProgram, '成功', 5000)

    await expectText(page, '.status-tag, .customer-status', '已到访')
  })

  it('录入成交 → 状态「已成交」', async () => {
    const dealBtn = await expectVisible(page, '.btn-deal, .record-deal-btn')
    await dealBtn.tap()
    await page.waitFor(500)

    const confirmBtn = await page.$('.btn-confirm, .submit-btn')
    if (confirmBtn) await confirmBtn.tap()
    await expectToast(miniProgram, '成功', 5000)

    await expectText(page, '.status-tag, .customer-status', '已成交')
  })
})
