<template>
  <section class="section">
    <div class="container">
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">智能分诊</span>
        </nav>
        <h1 class="h1">AI 智能分诊</h1>
        <p class="lead">描述您的症状，AI 将推荐适合的科室与医生。</p>
      </div>

      <div class="triage-layout">
        <!-- 聊天面板 -->
        <div class="chat-panel">
          <div class="chat-header">
            <div class="status-dot" :class="aiStatus"></div>
            <span class="chat-agent-name">分诊助手</span>
            <span class="chat-status-text">{{ statusText }}</span>
          </div>
          <div class="chat-messages" ref="chatRef">
            <div v-if="messages.length === 0" class="chat-welcome">
              <p>请描述您的症状，例如：<br/>"胸闷气短2天，伴心悸"</p>
            </div>
            <div v-for="msg in messages" :key="msg.id" class="msg" :class="`msg-${msg.type}`">
              <div class="msg-avatar" :class="msg.type">{{ msg.type === 'ai' ? 'AI' : '我' }}</div>
              <div class="msg-bubble">
                <div v-html="formatText(msg.content)"></div>
                <div v-if="msg.extras?.recommendedDepartment" class="ai-extras">
                  <div class="extra-tag">{{ msg.extras.recommendedDepartment }}</div>
                  <div class="extra-tag extra-tag--risk" :class="riskClass(msg.extras.riskLevel)">{{ msg.extras.riskLevel }}</div>
                  <div v-if="msg.extras.modelUsed === false" class="extra-tag extra-tag--mock">Mock 结果</div>
                </div>
              </div>
            </div>
          </div>
          <div class="chat-input-area">
            <input
              type="text"
              v-model="inputText"
              placeholder="描述您的症状…"
              :disabled="isWaiting || isCompleted"
              @keydown.enter="sendMessage"
              autofocus
            />
            <button class="btn btn-primary" :disabled="isWaiting || isCompleted" @click="sendMessage">
              {{ isWaiting ? '分析中…' : '发送' }}
            </button>
          </div>
        </div>

        <!-- 侧边栏 -->
        <aside class="triage-sidebar">
          <div class="sidebar-card">
            <h3 class="sidebar-card-title">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>
              </svg>
              分诊说明
            </h3>
            <ul class="guide-list">
              <li>描述您的主要症状和持续时间</li>
              <li>AI 分析后推荐就诊科室</li>
              <li>可查看分诊依据和风险等级</li>
              <li>确认后可一键挂号</li>
            </ul>
          </div>

          <div v-if="draftTriageId" class="sidebar-card sidebar-card--action">
            <button class="btn btn-primary btn-lg" style="width:100%;" :disabled="isWaiting" @click="handleConfirmTriage">
              确认分诊结果
            </button>
          </div>

          <div class="sidebar-card sidebar-card--tip">
            <p class="tip-text">AI 分诊结果仅供参考，不能替代医生诊断。</p>
          </div>

          <div class="sidebar-emergency">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M12 8v4M12 16h.01"/><circle cx="12" cy="12" r="10"/></svg>
            <span>紧急情况请拨打 120</span>
          </div>
        </aside>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useTriage } from '@/composables/useTriage'

const { messages, consultChat, confirmTriage, draftTriageId, isWaiting, isCompleted, aiStatus, reset } = useTriage()

const router = useRouter()
const chatRef = ref<HTMLElement | null>(null)
const inputText = ref('')

const statusText = computed(() => {
  const map: Record<string, string> = { online: '在线', generating: 'AI 分析中…', error: '响应异常' }
  return map[aiStatus.value] || '在线'
})

function formatText(text: string) {
  if (!text) return ''
  return text.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\n/g, '<br/>')
}

function riskClass(level?: string) {
  if (!level) return ''
  if (level.includes('高')) return 'extra-tag--high'
  if (level.includes('中')) return 'extra-tag--medium'
  return ''
}

async function sendMessage() {
  const text = inputText.value.trim()
  if (!text || isWaiting.value || isCompleted.value) return
  inputText.value = ''
  try {
    const response = await consultChat(text)
    if (response.draftTriageId) {
      draftTriageId.value = response.draftTriageId
    }
  } catch {
    // Error handled in composable
  }
}

async function handleConfirmTriage() {
  if (!draftTriageId.value) return
  try {
    const result = await confirmTriage(draftTriageId.value)
    sessionStorage.setItem('latestTriageId', String(result.triageId))
    sessionStorage.setItem('latestTriageResult', JSON.stringify(result))
    setTimeout(() => {
      router.push(`/triage/result?triageId=${result.triageId}`)
    }, 500)
  } catch {
    // Error handled in composable
  }
}

watch(messages, async () => {
  await nextTick()
  if (chatRef.value) {
    chatRef.value.scrollTop = chatRef.value.scrollHeight
  }
}, { deep: true })

onMounted(() => {
  reset()
})
</script>

<style scoped>
.triage-layout {
  display: grid;
  grid-template-columns: 1fr 280px;
  gap: var(--gap-xl);
  align-items: start;
}

.chat-panel {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  display: flex;
  flex-direction: column;
  height: calc(100dvh - 200px);
  min-height: 480px;
  overflow: hidden;
}

.chat-header {
  padding: 14px 20px;
  border-bottom: 1px solid var(--border);
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
}

.chat-agent-name {
  font-size: 15px;
  font-weight: 700;
}

.chat-status-text {
  font-size: 12px;
  color: var(--muted);
  margin-left: auto;
}

.status-dot {
  width: 8px; height: 8px;
  border-radius: 50%;
  background: var(--success);
  transition: background 0.3s;
}
.status-dot.generating { background: var(--warn); animation: dotPulse 1s infinite; }
.status-dot.error { background: var(--danger); }
@keyframes dotPulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.4; }
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: var(--gap-md);
  scroll-behavior: smooth;
}

.chat-welcome {
  flex: 1;
  display: grid;
  place-items: center;
  text-align: center;
  color: var(--muted);
  font-size: 14px;
  line-height: 1.8;
}

.msg {
  display: flex;
  gap: var(--gap-sm);
  max-width: 85%;
  animation: msgEnter 0.35s cubic-bezier(0.25, 0.75, 0.5, 1) both;
}
.msg-ai { align-self: flex-start; }
.msg-user { align-self: flex-end; flex-direction: row-reverse; }

@keyframes msgEnter {
  0% { opacity: 0; transform: translateY(8px); }
  100% { opacity: 1; transform: translateY(0); }
}

.msg-avatar {
  width: 32px; height: 32px;
  border-radius: 50%;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  font-size: 13px;
  font-weight: 600;
}
.msg-avatar.ai { background: var(--fg-soft); color: var(--muted); border: 1px solid var(--border); }
.msg-avatar.user { background: var(--accent); color: white; }

.msg-bubble {
  padding: 12px 16px;
  border-radius: var(--radius-lg);
  font-size: 14px;
  line-height: 1.6;
}
.msg-ai .msg-bubble { background: var(--fg-soft); border-bottom-left-radius: 4px; }
.msg-user .msg-bubble { background: var(--accent); color: white; border-bottom-right-radius: 4px; }

.ai-extras {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: var(--gap-sm);
  padding-top: var(--gap-sm);
  border-top: 1px solid var(--border);
}
.extra-tag {
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 500;
}
.extra-tag--risk { background: var(--warn-soft); color: var(--warn); }
.extra-tag--high { background: var(--danger-soft); color: var(--danger); }
.extra-tag--medium { background: var(--warn-soft); color: var(--warn); }
.extra-tag--mock { background: var(--fg-soft); color: var(--muted); }

.chat-input-area {
  padding: 12px 16px;
  border-top: 1px solid var(--border);
  display: flex;
  gap: var(--gap-sm);
  background: var(--bg);
}
.chat-input-area input {
  flex: 1;
  padding: 10px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  font-size: 14px;
  outline: none;
  transition: border-color 0.15s;
}
.chat-input-area input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px color-mix(in oklch, var(--accent) 10%, transparent);
}
.chat-input-area input:disabled { background: var(--bg); color: var(--muted); }

.sidebar-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 20px;
  margin-bottom: var(--gap-md);
}
.sidebar-card-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: var(--gap-md);
  display: flex;
  align-items: center;
  gap: 6px;
}

.guide-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
  color: var(--muted);
  line-height: 1.6;
}
.guide-list li { padding-left: 14px; position: relative; }
.guide-list li::before { content: ''; position: absolute; left: 0; top: 8px; width: 5px; height: 5px; border-radius: 50%; background: var(--accent); }

.sidebar-card--tip { background: color-mix(in oklch, var(--accent) 3%, var(--surface)); border-color: color-mix(in oklch, var(--accent) 8%, var(--border)); }
.tip-text { font-size: 12px; color: var(--muted); line-height: 1.6; margin: 0; }

.sidebar-emergency {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 14px;
  border-radius: var(--radius);
  background: color-mix(in oklch, var(--danger) 6%, transparent);
  color: var(--danger);
  font-size: 12px;
  font-weight: 500;
}

@media (max-width: 960px) {
  .triage-layout { grid-template-columns: 1fr; }
  .chat-panel { height: calc(100dvh - 280px); min-height: 400px; }
}
@media (max-width: 640px) {
  .triage-layout { gap: var(--gap-md); }
  .chat-panel { height: calc(100dvh - 200px); min-height: 300px; border-radius: var(--radius-lg); }
  .msg { max-width: 92%; }
  .chat-messages { padding: 14px; }
  .chat-input-area { padding: 10px 12px; }
  .chat-input-area input { font-size: 16px; } /* prevent iOS zoom */
  .chat-header { padding: 12px 14px; }
  .triage-sidebar {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--gap-sm);
  }
  .sidebar-card { margin-bottom: 0; padding: 14px; }
  .sidebar-card--action { grid-column: 1 / -1; }
  .sidebar-card--tip { display: none; }
  .sidebar-emergency { display: none; }
}
</style>
