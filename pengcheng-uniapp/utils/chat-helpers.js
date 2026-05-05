/**
 * 聊天页面共用工具集（私聊 / 群聊共享）
 * 抽取自 pages/chat/index.vue 与 pages/group-chat/index.vue 的重复实现。
 *
 * 注意：
 *   - 不依赖 Vue 实例 / this，纯函数即可。
 *   - 与 utils/recorder.js 配合，把"录音 + 提取 url + 时长"等逻辑收敛在此。
 */

// 头像背景色色板（与原内联实现保持一致，避免视觉变化）
const AVATAR_COLORS = [
  '#25B7D3', '#F56C6C', '#E6A23C', '#67C23A', '#409EFF',
  '#9B59B6', '#1ABC9C', '#E74C3C', '#3498DB', '#2ECC71'
]

// 滑动取消录音的距离阈值（px）
export const VOICE_CANCEL_THRESHOLD = 60

// 时间分割线触发阈值（ms）：相邻消息间隔超过 5 分钟显示
const TIME_DIVIDER_GAP_MS = 5 * 60 * 1000

// 语音气泡宽度的 rpx 范围（与原值一致）
const VOICE_BUBBLE_MIN_RPX = 80
const VOICE_BUBBLE_MAX_RPX = 400
const VOICE_DURATION_MAX_S = 60

// 表情面板使用的 emoji 字符（与原内联实现一致，顺序禁止改动）
export const CHAT_EMOJIS = Object.freeze([
  '😀', '😁', '😂', '🤣', '😃', '😄', '😅', '😆', '😉', '😊',
  '😋', '😎', '😍', '🥰', '😘', '😗', '😙', '😚', '🙂', '🤗',
  '🤔', '😐', '😑', '😶', '🙄', '😏', '😣', '😥', '😮', '🤐',
  '😯', '😪', '😫', '😴', '😌', '😛', '😜', '😝', '🤤', '😒',
  '😓', '😔', '😕', '🙃', '🤑', '😲', '😤', '😢', '😭', '😦',
  '😧', '😨', '😩', '🤯', '😬', '😰', '😱', '🥵', '🥶', '😳',
  '🤪', '😵', '😡', '😠', '🤬', '😷', '🤒', '🤕', '🤢', '🤮',
  '🤧', '😇', '🥳', '🥺', '🤡', '👍', '👎', '👌', '✌️', '🤞',
  '👋', '🙏', '💪', '❤️', '💔', '💯', '🔥', '⭐', '🎉', '🎊',
  '💐'
])

// 聊天消息类型常量（msgType 数值与后端 JSON 反序列化绑定，禁止改动取值）
export const MSG_TYPE = Object.freeze({
  TEXT: 1,
  IMAGE: 2,
  FILE: 3,
  SYSTEM: 4,
  VOICE: 5,
  RECALLED: 99
})

/** 取首字符大写，空名兜底为 '?' */
export function getFirstChar(name) {
  if (!name) return '?'
  return String(name).charAt(0).toUpperCase()
}

/** 按名字哈希到固定色板，名字相同时颜色稳定 */
export function getAvatarColor(name) {
  if (!name) return AVATAR_COLORS[0]
  let hash = 0
  for (let i = 0; i < name.length; i++) {
    hash = name.charCodeAt(i) + ((hash << 5) - hash)
  }
  return AVATAR_COLORS[Math.abs(hash) % AVATAR_COLORS.length]
}

/**
 * 解析语音消息：返回 { url, duration }
 * 后端已支持 duration 字段透传，content 直接是音频 URL；
 * 历史数据如果还残留 #dur= 后缀，做最小兼容剥离。
 */
export function parseVoiceContent(msg) {
  if (!msg) return { url: '', duration: 1 }
  const raw = String(msg.content || '')
  const duration = Number(msg.duration) > 0 ? Number(msg.duration) : 1
  const idx = raw.indexOf('#dur=')
  const url = idx === -1 ? raw : raw.slice(0, idx)
  return { url, duration }
}

/** 语音气泡宽度：按 0~60s 线性映射到 80~400rpx */
export function voiceBubbleWidth(msg) {
  const { duration } = parseVoiceContent(msg)
  const ratio = Math.min(1, Math.max(0, duration / VOICE_DURATION_MAX_S))
  return Math.round(VOICE_BUBBLE_MIN_RPX + ratio * (VOICE_BUBBLE_MAX_RPX - VOICE_BUBBLE_MIN_RPX))
}

/** 语音 mm:ss 文案 */
export function formatVoiceDuration(msg) {
  const { duration } = parseVoiceContent(msg)
  const total = Math.max(1, Math.ceil(duration))
  const mm = Math.floor(total / 60)
  const ss = total % 60
  return `${String(mm).padStart(2, '0')}:${String(ss).padStart(2, '0')}`
}

/** 聊天消息时间显示：今天 HH:mm / 昨天 HH:mm / M月D日 HH:mm */
export function formatChatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  const n = new Date()
  const h = String(d.getHours()).padStart(2, '0')
  const m = String(d.getMinutes()).padStart(2, '0')
  if (d.toDateString() === n.toDateString()) return `${h}:${m}`
  const y = new Date(n)
  y.setDate(y.getDate() - 1)
  if (d.toDateString() === y.toDateString()) return `昨天 ${h}:${m}`
  return `${d.getMonth() + 1}月${d.getDate()}日 ${h}:${m}`
}

/** 是否需要在 messages[i] 之上显示时间分割线（i=0 强制显示） */
export function needTimeDivider(messages, i) {
  if (i === 0) return true
  const prev = messages[i - 1]
  const cur = messages[i]
  if (!prev || !cur) return false
  return new Date(cur.sendTime).getTime() - new Date(prev.sendTime).getTime() > TIME_DIVIDER_GAP_MS
}

/** 安全获取文件名（处理 query string + URI 编码） */
export function getFileName(fileUrl) {
  if (!fileUrl) return '文件'
  try {
    const pure = String(fileUrl).split('?')[0]
    const name = pure.substring(pure.lastIndexOf('/') + 1)
    return decodeURIComponent(name || '文件')
  } catch (e) {
    return '文件'
  }
}

/** HTML 转义（用于搜索结果高亮的 rich-text 输出） */
export function escapeHtml(s) {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/** 把 keyword 高亮成绿色加粗的 HTML 片段（已做转义） */
export function highlightKeyword(content, keyword) {
  const text = escapeHtml(content)
  const kw = String(keyword || '').trim()
  if (!kw) return text
  const escaped = kw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  const re = new RegExp(escaped, 'gi')
  return text.replace(re, (m) => `<span style="color:#07C160;font-weight:600;">${escapeHtml(m)}</span>`)
}

/**
 * 录音权限被拒时弹窗提示去设置；其它错误统一 toast。
 * 录音 startRecord 失败的兜底分支收敛在此，避免两处重复。
 */
export function showVoiceStartError(err) {
  const msg = (err && err.message) || ''
  if (msg.indexOf('权限') > -1) {
    uni.showModal({
      title: '需要录音权限',
      content: '请在设置中开启录音权限后重试',
      confirmText: '去设置',
      success: (r) => { if (r.confirm) uni.openSetting() }
    })
  } else {
    uni.showToast({ title: '无法开始录音', icon: 'none' })
  }
}

/**
 * 聊天页面共用的语音/表情/扩展面板初始状态。
 * 私聊与群聊页 data() 中这 8 个字段完全一致，抽出为工厂以避免重复定义。
 * 调用方用 `...createChatBaseState()` 在 data() 中展开。
 */
export function createChatBaseState() {
  return {
    isVoiceMode: false,
    isRecording: false,
    voiceStartY: 0,
    willCancel: false,
    playingMsgId: 0,
    playingAudioCtx: null,
    showEmojiPanel: false,
    showExtraPanel: false
  }
}
