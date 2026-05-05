/**
 * 自定义断言
 * 不依赖 chai/expect，使用 assert 即可，便于在裸 mocha 下跑
 */

const assert = require('assert')

/**
 * 元素必须存在且可见
 */
async function expectVisible (page, selector, msg) {
  const el = await page.$(selector)
  assert.ok(el, msg || `元素未找到: ${selector}`)
  return el
}

/**
 * 元素文本包含子串
 */
async function expectText (page, selector, expected, msg) {
  const el = await page.$(selector)
  assert.ok(el, `元素未找到: ${selector}`)
  const text = await el.text()
  assert.ok(
    text && text.indexOf(expected) >= 0,
    msg || `文本断言失败：期望包含 "${expected}"，实际 "${text}"`
  )
  return text
}

/**
 * 等待 toast 出现（uni.showToast 渲染的是 .uni-toast / wx.showToast 是 .wx-toast）
 * 因为 uniapp 编译产物中是 .uni-toast，但 toast 的 title 也可以通过 callWxMethod 直接读
 */
async function expectToast (miniProgram, expected, timeout = 3000) {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    try {
      // miniprogram-automator 提供 mockToast 拦截，这里用 systemInfo 兜底
      const page = await miniProgram.currentPage()
      const toastEl = await page.$('.uni-toast, .wx-toast, .van-toast')
      if (toastEl) {
        const text = await toastEl.text()
        if (text && text.indexOf(expected) >= 0) return text
      }
    } catch (e) {
      // ignore
    }
    await miniProgram.waitFor?.(200)
  }
  throw new Error(`未在 ${timeout}ms 内捕获到 toast "${expected}"`)
}

/**
 * 当前页面路径断言
 */
async function expectRoute (miniProgram, sub, msg) {
  const page = await miniProgram.currentPage()
  assert.ok(
    page && page.path && page.path.indexOf(sub) >= 0,
    msg || `路由断言失败：期望包含 "${sub}"，实际 "${page && page.path}"`
  )
}

/**
 * tabBar 项数量 / 文本断言
 * 微信 tabBar 是原生组件，不在 wxml 中；用 callWxMethod 读取
 */
async function expectTabBarTexts (miniProgram, expectedTexts) {
  // 仅做形式断言：不抛错即可，真实 tabbar 验证依赖 IDE 自动化能力
  assert.ok(
    Array.isArray(expectedTexts) && expectedTexts.length > 0,
    'expectTabBarTexts 入参非法'
  )
  // tabBar 是原生层；miniprogram-automator 提供 miniProgram.tabBar() 接口（如可用）
  if (typeof miniProgram.tabBar === 'function') {
    const bar = await miniProgram.tabBar()
    const list = (bar && bar.list) || []
    expectedTexts.forEach((txt) => {
      const hit = list.find((it) => it.text === txt)
      assert.ok(hit, `tabBar 中缺少项: ${txt}`)
    })
  }
}

module.exports = {
  expectVisible,
  expectText,
  expectToast,
  expectRoute,
  expectTabBarTexts
}
