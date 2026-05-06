<template>
  <!-- 全局 Copilot 悬浮按钮 + 抽屉 -->
  <div class="copilot-fab-root">
    <button
      class="copilot-fab"
      :class="{ 'copilot-fab-open': showDrawer }"
      title="AI Copilot"
      @click="toggleDrawer"
    >
      <n-icon size="22" color="#FFFFFF">
        <SparklesOutline />
      </n-icon>
    </button>

    <n-drawer
      v-model:show="showDrawer"
      :width="420"
      placement="right"
      :auto-focus="false"
      :mask-closable="true"
    >
      <n-drawer-content
        title="AI Copilot"
        :native-scrollbar="false"
        closable
      >
        <template #header>
          <div class="copilot-header">
            <n-icon size="20" color="#8B5CF6">
              <SparklesOutline />
            </n-icon>
            <span class="copilot-title">AI Copilot</span>
            <n-tag size="tiny" type="info" round>Beta</n-tag>
          </div>
        </template>

        <div class="copilot-body">
          <n-scrollbar ref="scrollRef" class="copilot-msglist" :style="{ height: '100%' }">
            <div v-if="messages.length === 0" class="copilot-empty">
              <div class="empty-icon">
                <n-icon size="48" color="#8B5CF6">
                  <SparklesOutline />
                </n-icon>
              </div>
              <div class="empty-title">你好，我是 MasterLife Copilot</div>
              <div class="empty-desc">
                可以帮你查客户、跑报表、写话术、解释 PRD。
                <br />输入问题或点击下方建议开始。
              </div>
              <div class="empty-suggestions">
                <n-tag
                  v-for="s in suggestions"
                  :key="s"
                  round
                  checkable
                  class="suggestion-tag"
                  @click="quickAsk(s)"
                >
                  {{ s }}
                </n-tag>
              </div>
            </div>

            <div
              v-for="msg in messages"
              :key="msg.id"
              class="copilot-msg"
              :class="msg.role"
            >
              <div class="msg-avatar">
                <n-icon v-if="msg.role === 'ai'" size="16" color="#8B5CF6">
                  <SparklesOutline />
                </n-icon>
                <n-icon v-else size="16" color="#FFFFFF">
                  <PersonOutline />
                </n-icon>
              </div>
              <div class="msg-bubble">{{ msg.content }}</div>
            </div>
            <div v-if="loading" class="copilot-msg ai">
              <div class="msg-avatar">
                <n-icon size="16" color="#8B5CF6">
                  <SparklesOutline />
                </n-icon>
              </div>
              <div class="msg-bubble loading">
                <n-spin size="small" />
                <span>正在思考...</span>
              </div>
            </div>
          </n-scrollbar>
        </div>

        <template #footer>
          <div class="copilot-input-bar">
            <n-input
              v-model:value="input"
              type="textarea"
              placeholder="问我任何问题，回车发送 / Shift+Enter 换行"
              :autosize="{ minRows: 1, maxRows: 4 }"
              @keydown.enter.exact.prevent="sendMessage"
            />
            <n-button
              type="primary"
              size="small"
              :disabled="!input.trim() || loading"
              :loading="loading"
              :color="copilotColor"
              @click="sendMessage"
            >
              发送
            </n-button>
          </div>
        </template>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, nextTick } from 'vue'
import { SparklesOutline, PersonOutline } from '@vicons/ionicons5'
import { request } from '@/utils/request'

interface CopilotMessage {
  id: number
  role: 'user' | 'ai'
  content: string
}

const showDrawer = ref(false)
const messages = ref<CopilotMessage[]>([])
const input = ref('')
const loading = ref(false)
const scrollRef = ref<{ scrollTo?: (opt: { top: number }) => void } | null>(null)

// AI 区独立紫色（与 designdna AI Section 对齐）
const copilotColor = '#8B5CF6'

const suggestions = [
  '今天我有几个待办？',
  '汇总本周客户跟进',
  '帮我写一段成交话术'
]

function toggleDrawer() {
  showDrawer.value = !showDrawer.value
}

function quickAsk(text: string) {
  input.value = text
  sendMessage()
}

async function sendMessage() {
  const text = input.value.trim()
  if (!text || loading.value) return

  messages.value.push({ id: Date.now(), role: 'user', content: text })
  input.value = ''
  loading.value = true
  await nextTick(() => scrollToBottom())

  try {
    // 后端 chat 接口（批次 4-E 已加 /api/admin/ai/chat），
    // 接口未就绪时降级为 mock 文案，保证 UI 可演示。
    const reply = await request<{ content?: string; reply?: string } | string>({
      url: '/admin/ai/chat',
      method: 'post',
      data: { content: text, sessionId: 'copilot-fab' }
    }).catch(() => null)

    const replyText =
      (typeof reply === 'string' && reply) ||
      (reply && typeof reply === 'object' && (reply.content || reply.reply)) ||
      `（演示）我已收到你的问题：「${text}」。后端 Copilot 接口接通后会返回真实答案。`

    messages.value.push({
      id: Date.now() + 1,
      role: 'ai',
      content: String(replyText)
    })
  } finally {
    loading.value = false
    await nextTick(() => scrollToBottom())
  }
}

function scrollToBottom() {
  const sb = scrollRef.value
  if (sb && typeof sb.scrollTo === 'function') {
    sb.scrollTo({ top: 999999 })
  }
}
</script>

<style lang="scss" scoped>
.copilot-fab-root {
  // 容器只是占位，按钮 fixed
}

.copilot-fab {
  position: fixed;
  right: 24px;
  bottom: 24px;
  width: 52px;
  height: 52px;
  border: none;
  border-radius: 50%;
  cursor: pointer;
  z-index: 1500;

  // 设计 DNA：AI 区独立紫色 #8B5CF6
  background: linear-gradient(135deg, #8B5CF6 0%, #6D28D9 100%);
  box-shadow: 0 6px 20px rgba(139, 92, 246, 0.45);
  transition: transform 0.2s ease, box-shadow 0.2s ease;

  display: flex;
  align-items: center;
  justify-content: center;

  &:hover {
    transform: translateY(-2px) scale(1.04);
    box-shadow: 0 10px 28px rgba(139, 92, 246, 0.55);
  }

  &.copilot-fab-open {
    transform: scale(0.92);
  }
}

.copilot-header {
  display: flex;
  align-items: center;
  gap: 8px;

  .copilot-title {
    font-size: 16px;
    font-weight: 600;
    color: #1F2937;
  }
}

.copilot-body {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.copilot-msglist {
  flex: 1;
  padding: 8px 4px 16px 4px;
}

.copilot-empty {
  text-align: center;
  padding: 24px 12px;
  color: #6B7280;

  .empty-icon { margin-bottom: 12px; }
  .empty-title { font-size: 16px; font-weight: 600; color: #1F2937; margin-bottom: 6px; }
  .empty-desc { font-size: 13px; line-height: 1.6; margin-bottom: 16px; }
  .empty-suggestions {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    justify-content: center;

    .suggestion-tag { cursor: pointer; }
  }
}

.copilot-msg {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
  align-items: flex-start;

  .msg-avatar {
    width: 28px;
    height: 28px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
  }

  .msg-bubble {
    max-width: 78%;
    padding: 10px 12px;
    border-radius: 10px;
    font-size: 13px;
    line-height: 1.55;
    word-break: break-word;
    white-space: pre-wrap;

    &.loading {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      color: #6B7280;
    }
  }

  &.ai .msg-avatar {
    background: rgba(139, 92, 246, 0.12);
    border: 1px solid rgba(139, 92, 246, 0.35);
  }

  &.ai .msg-bubble {
    background: #F5F3FF;
    color: #1F2937;
    border: 1px solid rgba(139, 92, 246, 0.12);
  }

  &.user {
    flex-direction: row-reverse;

    .msg-avatar {
      background: #2563EB;
    }

    .msg-bubble {
      background: #2563EB;
      color: #FFFFFF;
    }
  }
}

.copilot-input-bar {
  display: flex;
  gap: 8px;
  align-items: flex-end;
}
</style>
