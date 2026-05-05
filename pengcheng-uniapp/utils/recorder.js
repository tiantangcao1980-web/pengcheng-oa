/**
 * 简单录音管理器
 * 仅依赖 uni.* API，不引入第三方库
 *
 * 用法：
 *   import recorder from '@/utils/recorder.js'
 *   await recorder.startRecord()
 *   const { tempFilePath, duration } = await recorder.stopRecord()
 *   recorder.cancelRecord()
 *   const audio = recorder.playAudio(url)
 */

const MAX_DURATION_MS = 60 * 1000 // 最长录音 60s

let manager = null
const getManager = () => {
  if (!manager) {
    manager = uni.getRecorderManager()
  }
  return manager
}

// 录音状态
const state = {
  recording: false,
  startTime: 0,
  // 当前 stopRecord 调用的 resolve / reject
  pendingResolve: null,
  pendingReject: null,
  // 是否被外部 cancel
  cancelled: false,
  // 最近一次成功的临时文件路径
  lastTempFilePath: ''
}

let listenersBound = false
const bindListeners = () => {
  if (listenersBound) return
  const m = getManager()
  m.onStop((res) => {
    const tempFilePath = (res && res.tempFilePath) || state.lastTempFilePath || ''
    const elapsedMs = Date.now() - state.startTime
    // 优先使用回调里的 duration（毫秒），否则回退到我们自己计时
    const rawMs = (res && typeof res.duration === 'number' && res.duration > 0) ? res.duration : elapsedMs
    const duration = Math.max(1, Math.ceil(rawMs / 1000))
    state.recording = false
    if (state.cancelled) {
      // 取消时不向 stopRecord 调用方返回结果（cancelRecord 不返回 Promise）
      state.cancelled = false
      state.pendingResolve = null
      state.pendingReject = null
      return
    }
    if (state.pendingResolve) {
      const resolve = state.pendingResolve
      state.pendingResolve = null
      state.pendingReject = null
      resolve({ tempFilePath, duration })
    }
  })
  m.onError((err) => {
    state.recording = false
    if (state.pendingReject) {
      const reject = state.pendingReject
      state.pendingResolve = null
      state.pendingReject = null
      reject(err || new Error('录音失败'))
    }
  })
  listenersBound = true
}

const authorizeRecord = () => new Promise((resolve, reject) => {
  uni.authorize({
    scope: 'scope.record',
    success: () => resolve(),
    fail: () => reject(new Error('录音权限被拒绝'))
  })
})

const startRecord = async () => {
  if (state.recording) return
  bindListeners()
  // authorizeRecord 抛出的"权限被拒绝"错误透传给调用方，由它决定是否引导去设置
  await authorizeRecord()
  state.cancelled = false
  state.startTime = Date.now()
  state.lastTempFilePath = ''
  state.recording = true
  getManager().start({
    duration: MAX_DURATION_MS,
    format: 'mp3',
    sampleRate: 16000,
    numberOfChannels: 1,
    encodeBitRate: 48000
  })
}

const stopRecord = () => new Promise((resolve, reject) => {
  if (!state.recording) {
    reject(new Error('当前未在录音'))
    return
  }
  state.pendingResolve = resolve
  state.pendingReject = reject
  state.cancelled = false
  try {
    getManager().stop()
  } catch (e) {
    state.recording = false
    state.pendingResolve = null
    state.pendingReject = null
    reject(e)
  }
})

const cancelRecord = () => {
  if (!state.recording) {
    return
  }
  state.cancelled = true
  // 即便有 pending Promise 也不 reject，让调用方决定流程
  state.pendingResolve = null
  state.pendingReject = null
  try {
    getManager().stop()
  } catch (e) {
    state.recording = false
  }
}

const isRecording = () => state.recording

/**
 * 创建播放器并播放，返回实例供调用方在合适时机销毁。
 * 注意：调用方需要自行管理 destroy / pause 时机。
 */
const playAudio = (url) => {
  const ctx = uni.createInnerAudioContext()
  ctx.src = url
  ctx.autoplay = true
  try {
    ctx.play()
  } catch (e) {
    // 某些平台 autoplay 已经触发了播放，play 再次调用会抛
  }
  return ctx
}

export default {
  startRecord,
  stopRecord,
  cancelRecord,
  isRecording,
  playAudio
}

export { startRecord, stopRecord, cancelRecord, isRecording, playAudio }
