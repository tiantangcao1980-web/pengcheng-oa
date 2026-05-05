/**
 * TC-03 Token 过期访问任意页 → 自动跳回登录页
 * ────────────────────────────────────────────────────
 * 关联：doc/MOBILE-DEV-TEST-PLAN.md 第五节 5.2 / TC-03（同 TC-24）
 * 期望：手动写入失效 token → 调任意鉴权接口（如 /api/sys/notice/my）→ 跳 /pages/login/index
 *
 * 前置：
 *   - 后端能返回 401 给非法 token
 *   - utils/request.js 的 401 拦截已实现 reLaunch 到登录页
 */

const { describe, it, before, after, afterEach } = require('mocha')
const { launch, teardown, dumpFailure, waitForRoute } = require('../helpers/app.js')

describe('TC-03 Token 过期自动跳回登录', function () {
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
      await dumpFailure(miniProgram, page, 'TC-03')
    }
  })

  after(async () => { await teardown(miniProgram) })

  it('使用伪造 token 访问消息页应触发 401 → 跳登录页', async () => {
    // 写入一个明显非法的 token，绕过登录直接进入消息页
    await miniProgram.callWxMethod('setStorageSync', 'token', 'INVALID_TOKEN_FOR_TC03')

    await miniProgram.reLaunch('/pages/index/index')
    page = await miniProgram.currentPage()

    // 消息页 onLoad 会拉取 /api/sys/notice/my，触发 401 拦截
    const loginPage = await waitForRoute(miniProgram, 'pages/login/index', 8000)
    page = loginPage
  })
})
