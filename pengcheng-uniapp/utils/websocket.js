/**
 * WebSocket 客户端
 * 管理 WebSocket 连接，处理实时消息
 *
 * 鉴权策略：每次连接（含重连）先调用 /api/auth/ws-ticket 换取一次性 ticket，
 * 仅 ticket 出现在 ws URL，避免 sa-token 长期 token 被 nginx/代理 access_log 记录。
 * 重连禁止复用旧 ticket（已被后端单次消费）。
 */
import { getToken } from './auth.js'
import { getBaseUrl } from './request.js'
import { getWsTicket } from './api.js'

// 心跳间隔（ms）
const HEARTBEAT_INTERVAL_MS = 30000
// 重连退避：起始 3s，按 1.5x 指数退避，封顶 30s
const RECONNECT_BASE_MS = 3000
const RECONNECT_BACKOFF = 1.5
const RECONNECT_MAX_MS = 30000
// 最大重连次数
const MAX_RECONNECT = 10

// 服务端推送 type 与本地 emit 事件名的映射；
// type=pong 仅心跳响应，不需要分发；其余 type 走 'message' 兜底事件。
const KNOWN_PUSH_TYPES = ['chat', 'groupChat', 'recall', 'groupRecall', 'notice', 'dataChange', 'unreadCount']

class WebSocketClient {
  constructor() {
    this.socketTask = null
    this.isConnected = false
    this.reconnectTimer = null
    this.heartbeatTimer = null
    this.listeners = {}
    this.reconnectCount = 0
    this.maxReconnect = MAX_RECONNECT
    this.connecting = false
  }

  /**
   * 建立连接
   */
  connect() {
    if (this.isConnected || this.socketTask || this.connecting) return

    const token = getToken()
    if (!token) return

    this.connecting = true

    // 先拿一次性 ticket，再用 ticket 建立 ws 连接
    getWsTicket()
      .then((res) => {
        const ticket = res && res.data && res.data.ticket
        if (!ticket) {
          console.warn('[WS] 获取 ticket 失败，稍后重试')
          this.connecting = false
          this.reconnect()
          return
        }
        this._openSocket(ticket)
      })
      .catch((err) => {
        console.error('[WS] 获取 ticket 异常:', err)
        this.connecting = false
        // 拿不到 ticket 不强行连接，按重连退避稍后再试
        this.reconnect()
      })
  }

  /**
   * 使用 ticket 建立底层 WebSocket
   */
  _openSocket(ticket) {
    // 将http替换为ws
    const wsUrl = getBaseUrl().replace('http://', 'ws://').replace('https://', 'wss://')
    const url = `${wsUrl}/ws/message?ticket=${encodeURIComponent(ticket)}`

    this.socketTask = uni.connectSocket({
      url,
      success: () => {
        console.log('[WS] 正在连接...')
      },
      fail: (err) => {
        console.error('[WS] 连接失败:', err)
        this.connecting = false
        this.reconnect()
      }
    })

    this.socketTask.onOpen(() => {
      console.log('[WS] 连接成功')
      this.isConnected = true
      this.connecting = false
      this.reconnectCount = 0
      this.startHeartbeat()
      this.emit('open')
    })

    this.socketTask.onMessage((res) => {
      try {
        const data = JSON.parse(res.data)
        console.log('[WS] 收到消息:', data)
        this._dispatch(data)
      } catch (e) {
        console.log('[WS] 消息解析失败:', res.data)
      }
    })

    this.socketTask.onClose(() => {
      console.log('[WS] 连接关闭')
      this.isConnected = false
      this.connecting = false
      this.socketTask = null
      this.stopHeartbeat()
      this.emit('close')
      this.reconnect()
    })

    this.socketTask.onError((err) => {
      console.error('[WS] 错误:', err)
      this.isConnected = false
      this.connecting = false
      this.emit('error', err)
    })
  }

  /**
   * 推送消息分发：
   *   - 已知 type 直接 emit 同名事件
   *   - 'pong' 是心跳响应，丢弃
   *   - 其它未知 type 走 'message' 兜底事件
   */
  _dispatch(data) {
    const type = data && data.type
    if (!type || type === 'pong') return
    if (KNOWN_PUSH_TYPES.includes(type)) {
      this.emit(type, data)
    } else {
      this.emit('message', data)
    }
  }

  /**
   * 发送消息
   */
  send(data) {
    if (!this.isConnected || !this.socketTask) {
      console.warn('[WS] 未连接，无法发送')
      return false
    }
    const msg = typeof data === 'string' ? data : JSON.stringify(data)
    this.socketTask.send({ data: msg })
    return true
  }

  /**
   * 断线重连（每次重连都会重新获取 ticket，禁止复用旧 ticket）
   */
  reconnect() {
    if (this.reconnectCount >= this.maxReconnect) {
      console.log('[WS] 超过最大重连次数')
      return
    }

    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
    }

    const delay = Math.min(RECONNECT_BASE_MS * Math.pow(RECONNECT_BACKOFF, this.reconnectCount), RECONNECT_MAX_MS)
    this.reconnectCount++

    console.log(`[WS] ${delay / 1000}s 后第 ${this.reconnectCount} 次重连`)
    this.reconnectTimer = setTimeout(() => {
      this.connect()
    }, delay)
  }

  /**
   * 心跳检测
   */
  startHeartbeat() {
    this.stopHeartbeat()
    this.heartbeatTimer = setInterval(() => {
      if (this.isConnected) {
        this.send({ type: 'ping' })
      }
    }, HEARTBEAT_INTERVAL_MS)
  }

  stopHeartbeat() {
    if (this.heartbeatTimer) {
      clearInterval(this.heartbeatTimer)
      this.heartbeatTimer = null
    }
  }

  /**
   * 关闭连接
   */
  close() {
    this.stopHeartbeat()
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
      this.reconnectTimer = null
    }
    this.maxReconnect = 0 // 阻止重连
    this.connecting = false
    if (this.socketTask) {
      this.socketTask.close()
      this.socketTask = null
    }
    this.isConnected = false
  }

  /**
   * 注册事件监听
   */
  on(event, callback) {
    if (!this.listeners[event]) {
      this.listeners[event] = []
    }
    this.listeners[event].push(callback)
  }

  /**
   * 移除事件监听
   */
  off(event, callback) {
    if (!this.listeners[event]) return
    if (!callback) {
      this.listeners[event] = []
    } else {
      this.listeners[event] = this.listeners[event].filter(cb => cb !== callback)
    }
  }

  /**
   * 触发事件
   */
  emit(event, data) {
    if (this.listeners[event]) {
      this.listeners[event].forEach(cb => cb(data))
    }
  }

  /**
   * 离线消息回放：将后端 /api/sys/chat/offline 拉取到的消息逐条
   * 当作 ws 实时消息分发给已注册监听器，让会话列表与正在打开的聊天页
   * 都能像收到推送一样处理。
   *
   * 入参：SysChatMessage 列表（字段含 senderId/receiverId/content/msgType/sendTime/seq 等），
   * 转换成与 _openSocket().onMessage 相同的载荷形态。
   * @param {Array} messages
   */
  replayMessages(messages) {
    if (!Array.isArray(messages) || messages.length === 0) return
    for (const m of messages) {
      if (!m) continue
      // 仅处理私聊：群聊离线后端尚未提供，本期不分发 groupChat
      const payload = {
        type: 'chat',
        id: m.id,
        msgId: m.id,
        seq: m.seq,
        senderId: m.senderId,
        senderName: m.senderName,
        senderAvatar: m.senderAvatar,
        receiverId: m.receiverId,
        content: m.content,
        msgType: m.msgType,
        duration: m.duration,
        sendTime: m.sendTime,
        // 标记为离线回放，便于消费方按需做去重 / 静默处理
        offline: true,
        time: m.sendTime ? new Date(m.sendTime).getTime() : Date.now()
      }
      this.emit('chat', payload)
    }
  }
}

// 单例
const wsClient = new WebSocketClient()
export default wsClient
