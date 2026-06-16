<template>
  <section class="section">
    <div class="container">
      <div style="margin-bottom: var(--gap-lg);">
        <p class="eyebrow">AI 智能分诊</p>
        <h1 class="h2">描述您的症状</h1>
        <p class="lead">AI 将通过多轮对话了解您的情况，为您推荐合适的科室和医生。</p>
      </div>

      <div class="triage-layout">
        <!-- 聊天面板 -->
        <div class="chat-panel">
          <div class="chat-header">
            <div class="status-dot" :class="aiStatus"></div>
            <span style="font-size: 14px; font-weight: 500;">AI 分诊助手</span>
            <span style="font-size: 12px; color: var(--muted); margin-left: auto;">{{ statusText }}</span>
          </div>
          <div class="chat-messages" ref="chatRef">
            <div v-for="msg in messages" :key="msg.id" class="msg" :class="`msg-${msg.type}`">
              <div class="msg-avatar" :class="msg.type">{{ msg.type === 'ai' ? 'AI' : '我' }}</div>
              <div class="msg-bubble">
                <div v-html="formatText(msg.content)"></div>
                <div v-if="msg.extras?.suggestions" class="suggestion-chips">
                  <button v-for="s in msg.extras.suggestions" :key="s" @click="answerFromSuggestion(s)">
                    {{ s }}
                  </button>
                </div>
                <div v-if="msg.extras?.painSelector" class="pain-selector">
                  <div v-for="(label, i) in painLabels" :key="i" class="pain-level" @click="answerFromSuggestion(i)">
                    <span class="num">{{ i }}</span>
                    <span class="label">{{ label }}</span>
                  </div>
                </div>
                <div v-if="msg.extras?.statusBadge" class="status-badge" :class="msg.extras.statusBadge.type">
                  <span v-if="msg.extras.statusBadge.type === 'generating'" class="spinner spinner-sm"></span>
                  {{ msg.extras.statusBadge.text }}
                </div>
              </div>
            </div>
          </div>
          <div class="chat-input-area">
            <input
              type="text"
              v-model="inputText"
              :placeholder="inputPlaceholder"
              :disabled="isWaiting || isCompleted"
              @keydown.enter="sendMessage"
              autofocus
            />
            <button class="btn btn-primary" :disabled="isWaiting || isCompleted" @click="sendMessage">发送</button>
          </div>
        </div>

        <!-- 侧边栏 -->
        <div class="triage-sidebar">
          <div class="info-card">
            <h3>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>
              </svg>
              分诊进度
            </h3>
            <div>
              <div v-for="(step, i) in triageSteps" :key="step.id" class="progress-step">
                <div class="dot" :class="stepClass(i)">
                  <template v-if="i < currentStep">✓</template>
                  <template v-else>{{ i + 1 }}</template>
                </div>
                <div class="step-text">
                  <span class="step-label">{{ step.label }}</span>
                  <br v-if="userAnswers[step.id]" />
                  <span v-if="userAnswers[step.id]" class="step-value">{{ userAnswers[step.id] }}</span>
                  <span v-if="i === currentStep && !userAnswers[step.id]" style="font-size:12px;color:var(--muted);"><br/>进行中</span>
                </div>
              </div>
            </div>
          </div>
          <div class="info-card">
            <h3>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>
              </svg>
              会话信息
            </h3>
            <p style="font-size: 13px; color: var(--muted); line-height: 1.6;">
              会话 ID：<span class="num" style="color:var(--fg);font-weight:500;">{{ sessionId }}</span>
            </p>
            <div style="margin-top:8px;padding-top:8px;border-top:1px solid var(--border);font-size:11px;color:var(--muted);line-height:1.5;">
              <div><code>POST /api/triage/consult</code></div>
              <div><code>POST /api/ai/consult/chat</code></div>
            </div>
          </div>
          <div class="info-card">
            <h3>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>
              </svg>
              温馨提示
            </h3>
            <p style="font-size: 13px; color: var(--muted); line-height: 1.6;">
              AI 分诊结果仅供参考，不能替代医生诊断。紧急情况请拨打 120。
            </p>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { triageSteps } from '@/composables/useTriage.js'

const router = useRouter()
const chatRef = ref(null)

const currentStep = ref(0)
const userAnswers = ref({})
const isWaiting = ref(false)
const isCompleted = ref(false)
const aiStatus = ref('online')
const messages = ref([])
const inputText = ref('')

const painLabels = ['无不适', '极轻微', '轻度', '轻度', '中度', '中等', '较强', '剧烈', '非常剧烈', '极其剧烈', '无法忍受']

const sessionId = 'tri_' + Date.now().toString(36) + '_' + Math.random().toString(36).substr(2, 6)

const statusText = computed(() => {
  const map = { online: '在线', generating: 'AI 分析中…', error: '响应异常', offline: '模拟模式' }
  return map[aiStatus.value] || '在线'
})

const inputPlaceholder = computed(() => {
  if (isCompleted.value) return '分诊已完成'
  const step = triageSteps[currentStep.value]
  if (!step) return ''
  return step.freeform ? '输入您的回答，或点击上方选项…' : '点击上方选项快速回答…'
})

function formatText(text) {
  if (!text) return ''
  return text.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\n/g, '<br/>')
}

function stepClass(i) {
  if (i < currentStep.value) return 'dot done'
  if (i === currentStep.value) return 'dot active'
  return 'dot pending'
}

function addMessage(type, content, extras) {
  messages.value.push({ type, content, extras, id: messages.value.length })
}

function askQuestion(stepIndex) {
  if (stepIndex >= triageSteps.length) {
    finishTriage()
    return
  }
  const step = triageSteps[stepIndex]
  const extras = {}
  if (step.suggestions && !step.painSelector) extras.suggestions = step.suggestions
  if (step.painSelector) extras.painSelector = true
  addMessage('ai', step.question, extras)
}

async function answerFromSuggestion(answer) {
  if (isWaiting.value || isCompleted.value) return
  await recordAnswer(answer)
}

async function recordAnswer(answer) {
  const step = triageSteps[currentStep.value]
  userAnswers.value[step.id] = String(answer)
  addMessage('user', String(answer))

  isWaiting.value = true
  aiStatus.value = 'generating'

  await new Promise(resolve => setTimeout(resolve, 800 + Math.random() * 800))

  currentStep.value++
  aiStatus.value = 'online'

  if (currentStep.value >= triageSteps.length) {
    isCompleted.value = true
    addMessage('ai', '✅ 分诊信息收集完成！正在生成分诊报告…', {
      statusBadge: { type: 'success', text: '分诊完成' }
    })
    setTimeout(() => {
      sessionStorage.setItem('triageAnswers', JSON.stringify(userAnswers.value))
      router.push('/triage/result')
    }, 1500)
  } else {
    askQuestion(currentStep.value)
  }

  isWaiting.value = false
}

function sendMessage() {
  if (isWaiting.value || isCompleted.value) return
  const text = inputText.value.trim()
  if (!text) return
  inputText.value = ''
  recordAnswer(text)
}

watch(messages, async () => {
  await nextTick()
  if (chatRef.value) {
    chatRef.value.scrollTop = chatRef.value.scrollHeight
  }
}, { deep: true })

onMounted(() => {
  setTimeout(() => askQuestion(0), 300)
})
</script>

<style scoped>
.triage-layout { display: grid; grid-template-columns: 1fr 340px; gap: var(--gap-xl); align-items: start; }
@media (max-width: 900px) { .triage-layout { grid-template-columns: 1fr; } }

.chat-panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-xl); display: flex; flex-direction: column; height: calc(100vh - 180px); min-height: 500px; overflow: hidden; box-shadow: var(--shadow-sm); }
.chat-header { padding: 16px 20px; border-bottom: 1px solid var(--border); display: flex; align-items: center; gap: var(--gap-sm); }
.chat-header .status-dot { width: 8px; height: 8px; border-radius: 50%; background: var(--success); }
.chat-header .status-dot.generating { background: var(--warn); animation: pulse 1s infinite; }
.chat-header .status-dot.error { background: var(--danger); }
.chat-header .status-dot.offline { background: var(--muted); }
@keyframes pulse { 0%,100% { opacity: 1; } 50% { opacity: 0.4; } }

.chat-messages { flex: 1; overflow-y: auto; padding: 20px; display: flex; flex-direction: column; gap: var(--gap-md); scroll-behavior: smooth; }
.chat-messages::-webkit-scrollbar { width: 4px; }
.chat-messages::-webkit-scrollbar-thumb { background: var(--border); border-radius: 4px; }

.msg { display: flex; gap: var(--gap-sm); max-width: 85%; }
.msg-ai { align-self: flex-start; }
.msg-user { align-self: flex-end; flex-direction: row-reverse; }

.msg-avatar { width: 32px; height: 32px; border-radius: 50%; flex-shrink: 0; display: grid; place-items: center; font-size: 13px; font-weight: 600; }
.msg-avatar.ai { background: var(--chat-ai-bg); color: var(--muted); border: 1px solid var(--border); }
.msg-avatar.user { background: var(--chat-user-bg); color: var(--chat-user-fg); }

.msg-bubble { padding: 12px 16px; border-radius: var(--radius-lg); font-size: 14px; line-height: 1.6; }
.msg-ai .msg-bubble { background: var(--chat-ai-bg); border-bottom-left-radius: 4px; }
.msg-user .msg-bubble { background: var(--chat-user-bg); color: var(--chat-user-fg); border-bottom-right-radius: 4px; }

.suggestion-chips { display: flex; flex-wrap: wrap; gap: var(--gap-xs); margin-top: var(--gap-sm); }
.suggestion-chips button { padding: 6px 14px; border: 1px solid var(--accent); border-radius: 999px; background: transparent; color: var(--accent); font-size: 13px; cursor: pointer; transition: all 0.15s; }
.suggestion-chips button:hover { background: var(--accent-soft); }

.pain-selector { display: grid; grid-template-columns: repeat(5, 1fr); gap: 6px; margin-top: var(--gap-sm); }
.pain-level { text-align: center; padding: 8px 4px; border: 1px solid var(--border); border-radius: var(--radius); cursor: pointer; transition: all 0.15s; font-size: 13px; }
.pain-level:hover { border-color: var(--accent); background: var(--accent-soft); }
.pain-level .num { display: block; font-size: 18px; font-weight: 700; }
.pain-level .label { display: block; font-size: 11px; color: var(--muted); margin-top: 2px; }

.status-badge { display: inline-flex; align-items: center; gap: 6px; padding: 4px 10px; border-radius: 999px; font-size: 12px; margin-top: var(--gap-xs); }
.status-badge.generating { background: var(--warn-soft); color: var(--warn); }
.status-badge.success { background: var(--success-soft); color: var(--success); }
.status-badge.error { background: var(--danger-soft); color: var(--danger); }
.status-badge.mock { background: var(--fg-soft); color: var(--muted); }

.chat-input-area { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: var(--gap-sm); background: var(--bg); }
.chat-input-area input { flex: 1; padding: 10px 14px; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); font-size: 14px; outline: none; transition: border-color 0.15s; }
.chat-input-area input:focus { border-color: var(--accent); }
.chat-input-area input:disabled { background: var(--bg); color: var(--muted); }
.chat-input-area .btn { flex-shrink: 0; }

.triage-sidebar { display: flex; flex-direction: column; gap: var(--gap-md); }
.info-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 20px; }
.info-card h3 { font-size: 14px; font-weight: 600; margin-bottom: var(--gap-sm); display: flex; align-items: center; gap: 6px; }
.info-card h3 svg { width: 16px; height: 16px; color: var(--muted); }
.progress-step { display: flex; align-items: flex-start; gap: var(--gap-sm); padding: 6px 0; }
.progress-step .dot { width: 20px; height: 20px; border-radius: 50%; flex-shrink: 0; display: grid; place-items: center; font-size: 10px; font-weight: 600; margin-top: 2px; }
.progress-step .dot.done { background: var(--success); color: white; }
.progress-step .dot.active { background: var(--fg); color: white; box-shadow: 0 0 0 3px var(--fg-soft); }
.progress-step .dot.pending { background: var(--border); color: var(--muted); }
.progress-step .step-text { font-size: 13px; }
.progress-step .step-text .step-label { color: var(--muted); }
.progress-step .step-text .step-value { color: var(--fg); font-weight: 500; }
</style>
