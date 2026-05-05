/**
 * TC-06 拍照打卡（验 T2 + T3 修复）
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-06，T2/T3 修复回归
 * 期望：选拍照 → 拍摄 → 上传成功 → 打卡成功 toast
 *
 * ⚠️ 自动化局限（必须人工/CI 提前 mock）：
 *   - 微信小程序 chooseMedia / chooseImage 调起的是系统相机/相册，automator 无法点确认
 *   - 必须在测试模式下 mockWxMethod chooseImage 返回固定 tempFilePaths
 *   - 真实摄像头交互不可纯自动化
 *
 * 前置：
 *   - 已登录
 *   - test/e2e/output/ 下放一个固定 mock 图片（或使用 IDE 默认 mock）
 */

const { describe, it, before, after, afterEach } = require('mocha')
const path = require('path')
const { launch, loginAs, teardown, dumpFailure, navigateTo } = require('../helpers/app.js')
const { expectVisible, expectToast } = require('../helpers/assertions.js')

describe('TC-06 拍照打卡（T2/T3 回归）', function () {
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
      await dumpFailure(miniProgram, page, 'TC-06')
    }
  })

  after(async () => {
    // 清理 mock
    try { await miniProgram.restoreWxMethod?.('chooseMedia') } catch (e) {}
    try { await miniProgram.restoreWxMethod?.('chooseImage') } catch (e) {}
    await teardown(miniProgram)
  })

  it('mock chooseMedia 返回固定图片 → 上传成功 → 打卡成功', async () => {
    page = await navigateTo(miniProgram, '/pages/attendance/clock')
    await page.waitFor(1000)

    // 把 chooseMedia / chooseImage 替换为固定返回；图片用 IDE 默认临时文件即可
    const mockResult = {
      tempFiles: [{ tempFilePath: 'wxfile://test-attendance-photo.jpg', size: 12345 }],
      tempFilePaths: ['wxfile://test-attendance-photo.jpg']
    }
    if (typeof miniProgram.mockWxMethod === 'function') {
      await miniProgram.mockWxMethod('chooseMedia', mockResult)
      await miniProgram.mockWxMethod('chooseImage', mockResult)
    }

    // 打开拍照开关
    const photoToggle = await page.$('.photo-switch, .toggle-photo')
    if (photoToggle) await photoToggle.tap()

    // 触发拍照（按钮可能是 .photo-btn / .take-photo）
    const photoBtn = await expectVisible(page, '.photo-btn, .take-photo, .btn-photo')
    await photoBtn.tap()
    await page.waitFor(1000)

    // 应有缩略图
    await expectVisible(page, '.photo-preview, .preview-img, image[src*="wxfile"]',
      '拍照后未渲染缩略图，疑似 T2 上传链路异常')

    // 提交打卡（T2 重写后是「先 upload 拿 fileUrl → 再调 clockAttendance」）
    const clockBtn = await expectVisible(page, '.clock-in-btn, .btn-clock-in')
    await clockBtn.tap()

    await expectToast(miniProgram, '打卡成功', 8000)

    // T3 回归：页面不应有任何 PC 库残留组件 <n-button>/<n-modal>
    const wxml = await page.wxml?.()
    if (wxml) {
      const ok = !/<n-(button|modal)\b/i.test(wxml)
      require('assert').ok(ok, '考勤页 wxml 中仍包含 PC 组件，T3 回归失败')
    }
  })
})
