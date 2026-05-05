/**
 * TC-12 私聊：文字消息 + 图片消息
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-12
 * 期望：WebSocket 实时收到对方消息，badge 更新
 *
 * ⚠️ 自动化局限：
 *   - 发送图片同 TC-06：chooseMedia 必须 mock，不能真实选图
 *   - "对方实时收到" 严格意义需要双客户端 / 后端测试 hook 模拟，本骨架仅断言「自己发送后 UI 渲染本地气泡」
 *   - 跨端 badge 同步（badge 在原生 tabBar 层）automator 通常无法直接读，仅 best-effort
 *
 * 前置：
 *   - 已登录
 *   - 测试通讯录中至少有一个对端用户（fixture: peer）
 */

const { describe, it, before, after, afterEach } = require('mocha')
const { launch, loginAs, teardown, dumpFailure, navigateTo } = require('../helpers/app.js')
const { expectVisible, expectText } = require('../helpers/assertions.js')

describe('TC-12 私聊文字 + 图片', function () {
  this.timeout(120000)

  let miniProgram
  let page
  const peerId = process.env.TEST_PEER_USER_ID || '2'  // 测试环境对端用户 ID
  const textMsg = `e2e-msg-${Date.now()}`

  before(async () => {
    const ctx = await launch()
    miniProgram = ctx.miniProgram
    page = ctx.page
    await loginAs(miniProgram, 'employee')
  })

  afterEach(async function () {
    if (this.currentTest && this.currentTest.state === 'failed') {
      await dumpFailure(miniProgram, page, 'TC-12')
    }
  })

  after(async () => {
    try { await miniProgram.restoreWxMethod?.('chooseMedia') } catch (e) {}
    await teardown(miniProgram)
  })

  it('打开与对端的私聊会话', async () => {
    page = await navigateTo(miniProgram, `/pages/chat/index?targetId=${peerId}`)
    await page.waitFor(1500)
    await expectVisible(page, '.chat-input, input[placeholder*="说点"]', '聊天输入框未渲染')
  })

  it('发送文字消息，本地气泡应渲染', async () => {
    const input = await expectVisible(page, '.chat-input, input[placeholder*="说点"]')
    await input.input(textMsg)

    const sendBtn = await expectVisible(page, '.send-btn, .btn-send')
    await sendBtn.tap()

    await page.waitFor(800)
    await expectText(page, '.message-list, .msg-list', textMsg)
  })

  it('mock chooseMedia 后发送图片消息，应渲染图片气泡', async () => {
    if (typeof miniProgram.mockWxMethod === 'function') {
      await miniProgram.mockWxMethod('chooseMedia', {
        tempFiles: [{ tempFilePath: 'wxfile://test-chat-image.jpg', size: 4096 }],
        tempFilePaths: ['wxfile://test-chat-image.jpg']
      })
    }

    const imageBtn = await expectVisible(page, '.btn-image, .send-image-btn, .icon-image')
    await imageBtn.tap()
    await page.waitFor(1500)

    await expectVisible(page,
      '.message-list image, .msg-list image, .chat-image',
      '图片消息气泡未渲染')
  })
})
