<template>
  <section class="section">
    <div class="container">
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">智能分诊</span>
        </nav>
        <h1 class="h1">描述您的症状</h1>
        <p class="lead">多轮对话了解病情，智能推荐科室与医生。</p>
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
            <div v-if="messages.length === 0 && !isCompleted" class="chat-welcome">
              <div class="thinking-dots">
                <span></span><span></span><span></span>
              </div>
            </div>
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
                  <button v-for="(label, i) in painLabels" :key="i" class="pain-btn"
                    @click="answerFromSuggestion(i)">
                    <span class="pain-num">{{ i }}</span>
                    <span class="pain-label">{{ label }}</span>
                  </button>
                </div>
                <div v-if="msg.extras?.statusBadge" class="status-badge" :class="msg.extras.statusBadge.type">
                  <span v-if="msg.extras.statusBadge.type === 'generating'" class="spinner spinner-sm"></span>
                  {{ msg.extras.statusBadge.text }}
                </div>
              </div>
            </div>
          </div>
          <div class="chat-input-area">
            <button v-if="currentStep > 0 && !isCompleted" class="btn-back" @click="goBack" title="返回上一步">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M19 12H5M12 19l-7-7 7-7"/></svg>
            </button>
            <input
              type="text"
              v-model="inputText"
              :placeholder="inputPlaceholder"
              :disabled="isWaiting || isCompleted"
              @keydown.enter="sendMessage"
              autofocus
            />
            <button class="btn btn-primary" :disabled="isWaiting || isCompleted" @click="sendMessage">发送</button>
            <span class="input-hint">Enter ↵</span>
          </div>
        </div>

        <!-- 侧边栏 — 简化版 -->
        <aside class="triage-sidebar">
          <!-- 分诊阶段 (3 阶段，非 9 步骤) -->
          <div class="sidebar-card">
            <h3 class="sidebar-card-title">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>
              </svg>
              分诊阶段
            </h3>
            <div class="phase-list">
              <div v-for="(phase, i) in phases" :key="phase.key" :class="['phase-row', phaseStateClass(i)]">
                <div class="phase-dot">
                  <template v-if="phaseDone(i)">✓</template>
                  <template v-else-if="phaseActive(i)">
                    <span class="phase-pulse"></span>
                  </template>
                  <template v-else>{{ i + 1 }}</template>
                </div>
                <div class="phase-text">
                  <span class="phase-label">{{ phase.label }}</span>
                  <span class="phase-desc">{{ phase.desc }}</span>
                </div>
              </div>
            </div>
          </div>

          <!-- 温馨提示 -->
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

<script setup lang="ts">// @ts-nocheck
import { ref, computed, onMounted, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useTriage } from '@/composables/useTriage'

const { submitTriage, consultChat, confirmTriage, triageSteps, init } = useTriage()
const triageSteps = ref([])

const router = useRouter()
const chatRef = ref(null)

const currentStep = ref(0)
const userAnswers = ref({})
const isWaiting = ref(false)
const isCompleted = ref(false)
const aiStatus = ref('online')
const messages = ref([])
const inputText = ref('')
const backendSessionId = ref(null)
const draftTriageId = ref(null)
const activeQuestionKey = ref('symptomDescription')

const painLabels = ['0 无不适', '1 极轻微', '2 轻度', '3 轻度', '4 中度', '5 中等', '6 较强', '7 剧烈', '8 非常剧烈', '9 极其剧烈', '10 无法忍受']

/* ── 3 阶段映射（替代 9 步骤） ── */
const phases = [
  { key: 'symptom',   label: '症状描述', desc: '主要症状与持续时间' },
  { key: 'history',   label: '病史采集', desc: '个人史与用药情况' },
  { key: 'assessment',label: '程度评估', desc: '发热与疼痛等级' },
]

const phaseSteps = [
  [0, 1],       // symptom: symptom, duration
  [2, 3, 4, 5, 6], // history: age, gender, medicalHistory, allergies, medications
  [7, 8],       // assessment: fever, painLevel
]

function phaseIndex(stepIndex) {
  for (let i = 0; i < phaseSteps.length; i++) {
    if (phaseSteps[i].includes(stepIndex)) return i
  }
  return -1
}

function phaseActive(i) {
  const cur = phaseIndex(currentStep.value)
  return cur === i
}

function phaseDone(i) {
  const cur = phaseIndex(currentStep.value)
  return cur > i || (cur === i && currentStep.value > Math.max(...phaseSteps[i]))
}

function phaseStateClass(i) {
  if (phaseDone(i)) return 'phase-done'
  if (phaseActive(i)) return 'phase-active'
  return 'phase-pending'
}

/* ── 状态与文案 ── */
const statusText = computed(() => {
  const map = { online: '在线', generating: 'AI 分析中…', error: '响应异常', offline: 'Mock 降级可用' }
  return map[aiStatus.value] || '在线'
})

const inputPlaceholder = computed(() => {
  if (isCompleted.value) return '分诊已完成'
  if (activeQuestionKey.value === 'painLevel') return '请选择 0-10，0 为无不适，10 为无法忍受'
  return '输入您的回答，或点击上方选项…'
})

function formatText(text) {
  if (!text) return ''
  return text.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\n/g, '<br/>')
}

/* ── 对话流程 ── */
function addMessage(type, content, extras) {
  messages.value.push({ type, content, extras, id: messages.value.length })
}

function askQuestion(stepIndex) {
  const steps = triageSteps.value
  if (stepIndex >= steps.length) {
    finishTriage()
    return
  }
  const step = steps[stepIndex]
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
  const displayText = String(answer)
  const submitText = normalizeAnswerForBackend(activeQuestionKey.value, displayText)
  userAnswers.value[activeQuestionKey.value || `step${currentStep.value}`] = displayText
  addMessage('user', displayText)

  isWaiting.value = true
  aiStatus.value = 'generating'

  try {
    const response = await consultChat(backendSessionId.value, submitText)
    backendSessionId.value = response.sessionId
    activeQuestionKey.value = response.questionKey
    draftTriageId.value = response.draftTriageId
    syncStep(response.questionKey, response.completed)

    if (response.reply) {
      addMessage('ai', response.reply, response.completed
        ? { statusBadge: { type: 'generating', text: '正在确认正式分诊结果' } }
        : extrasForQuestion(response.questionKey))
    }

    if (response.completed && response.draftTriageId) {
      isCompleted.value = true
      await confirmTriage(response.draftTriageId)
    } else {
      aiStatus.value = 'online'
    }
  } catch (error) {
    aiStatus.value = 'error'
    addMessage('ai', error.message || 'AI 分诊接口调用失败，请稍后重试。', {
      statusBadge: { type: 'error', text: '生成失败' }
    })
  } finally {
    isWaiting.value = false
  }
}

function normalizeAnswerForBackend(questionKey, answer) {
  if (questionKey === 'age') {
    const ageMap = {
      '0-12 岁': '8',
      '13-17 岁': '15',
      '18-35 岁': '22',
      '36-55 岁': '45',
      '56-70 岁': '63',
      '70 岁以上': '75'
    }
    return ageMap[answer] || answer
  }
  if (questionKey === 'fever') {
    if (answer.includes('正常') || answer.includes('未测量')) return '否'
    if (answer.includes('低热') || answer.includes('中等发热') || answer.includes('高热')) return '是'
  }
  return answer
}

/* ── 返回上一步 ── */
function goBack() {
  addMessage('ai', '当前已接入后端多轮问诊，会话内容已保存，暂不支持撤回上一步。您可以继续回答，或重新进入智能分诊。')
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

onMounted(async () => {
  try {
    await init()
  } catch {}
  if (triageSteps.value.length > 0) {
    addMessage('ai', triageSteps.value[0].question, extrasForQuestion('symptomDescription'))
  }
})

function syncStep(questionKey, completed) {
  if (completed) {
    currentStep.value = triageSteps.value.length
    return
  }
  const keyMap = {
    symptomDescription: 0,
    duration: 1,
    age: 2,
    gender: 3,
    pastHistory: 4,
    allergyHistory: 5,
    currentMedication: 6,
    fever: 7,
    painLevel: 8
  }
  currentStep.value = keyMap[questionKey] ?? currentStep.value
}

function extrasForQuestion(questionKey) {
  const stepIndex = {
    symptomDescription: 0,
    duration: 1,
    age: 2,
    gender: 3,
    pastHistory: 4,
    allergyHistory: 5,
    currentMedication: 6,
    fever: 7,
    painLevel: 8
  }[questionKey]
  const step = steps[stepIndex]
  if (!step) return undefined
  const extras = {}
  if (questionKey === 'painLevel') {
    extras.painSelector = true
  } else if (step.suggestions) {
    extras.suggestions = step.suggestions
  }
  return extras
}

async function confirmTriage(id) {
  try {
    const result = await confirmTriage(id)
    aiStatus.value = result.mockUsed ? 'offline' : 'online'
    sessionStorage.setItem('latestTriageId', String(result.triageId))
    sessionStorage.setItem('latestTriageResult', JSON.stringify(result))
    addMessage('ai', `正式分诊结果已生成：推荐 ${result.recommendedDepartment?.name || '全科医学科'}，风险等级 ${result.riskLevel}。`, {
      statusBadge: {
        type: result.mockUsed ? 'warning' : 'success',
        text: result.mockUsed ? 'Mock 降级结果' : '真实 AI 结果'
      }
    })
    setTimeout(() => {
      router.push(`/triage/result?triageId=${result.triageId}`)
    }, 1000)
  } catch (error) {
    isCompleted.value = false
    aiStatus.value = 'error'
    addMessage('ai', error.message || '分诊结果确认失败，请稍后重试。', {
      statusBadge: { type: 'error', text: '确认失败' }
    })
  }
}
</script>

<style scoped>
/* ── 布局 ── */
.triage-layout {
  display: grid;
  grid-template-columns: 1fr 280px;
  gap: var(--gap-xl);
  align-items: start;
}

/* ── 聊天面板 ── */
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

/* 状态指示点 */
.status-dot {
  width: 8px; height: 8px;
  border-radius: 50%;
  background: var(--success);
  transition: background 0.3s;
}

.status-dot.generating {
  background: var(--warn);
  animation: dotPulse 1s infinite;
}

.status-dot.error { background: var(--danger); }

.status-dot.offline { background: var(--muted); }

@keyframes dotPulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.4; }
}

/* ── 消息区 ── */
.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: var(--gap-md);
  scroll-behavior: smooth;
}

/* 消息入场动画 */
.msg {
  animation: msgEnter 0.35s cubic-bezier(0.25, 0.75, 0.5, 1) both;
}

.msg-ai {
  animation-name: msgEnterLeft;
}

.msg-user {
  animation-name: msgEnterRight;
}

@keyframes msgEnterLeft {
  0% { opacity: 0; transform: translateX(-12px); }
  100% { opacity: 1; transform: translateX(0); }
}

@keyframes msgEnterRight {
  0% { opacity: 0; transform: translateX(12px); }
  100% { opacity: 1; transform: translateX(0); }
}

/* 欢迎/加载状态 */
.chat-welcome {
  flex: 1;
  display: grid;
  place-items: center;
}

.thinking-dots {
  display: flex;
  gap: 6px;
}

.thinking-dots span {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--border);
  animation: thinkingBounce 1.2s ease-in-out infinite;
}

.thinking-dots span:nth-child(2) { animation-delay: 0.15s; }
.thinking-dots span:nth-child(3) { animation-delay: 0.3s; }

@keyframes thinkingBounce {
  0%, 80%, 100% { transform: scale(0.6); opacity: 0.4; }
  40% { transform: scale(1); opacity: 1; }
}

.chat-messages::-webkit-scrollbar {
  width: 4px;
}

.chat-messages::-webkit-scrollbar-thumb {
  background: var(--border);
  border-radius: 4px;
}

.msg {
  display: flex;
  gap: var(--gap-sm);
  max-width: 85%;
}

.msg-ai {
  align-self: flex-start;
}

.msg-user {
  align-self: flex-end;
  flex-direction: row-reverse;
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

.msg-avatar.ai {
  background: var(--chat-ai-bg);
  color: var(--muted);
  border: 1px solid var(--border);
}

.msg-avatar.user {
  background: var(--chat-user-bg);
  color: var(--chat-user-fg);
}

.msg-bubble {
  padding: 12px 16px;
  border-radius: var(--radius-lg);
  font-size: 14px;
  line-height: 1.6;
}

.msg-ai .msg-bubble {
  background: var(--chat-ai-bg);
  border-bottom-left-radius: 4px;
  color: var(--fg);
  font-weight: 450;
}

.msg-user .msg-bubble {
  background: var(--chat-user-bg);
  color: var(--chat-user-fg);
  border-bottom-right-radius: 4px;
}

/* ── 建议按钮 ── */
.suggestion-chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--gap-xs);
  margin-top: var(--gap-sm);
}

.suggestion-chips button {
  padding: 6px 14px;
  border: 1px solid var(--accent);
  border-radius: 999px;
  background: transparent;
  color: var(--accent);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}

.suggestion-chips button {
  transition: all 0.15s;
}

.suggestion-chips button:active {
  transform: scale(0.95);
}

.suggestion-chips button:hover {
  background: var(--accent);
  color: white;
  border-color: var(--accent);
}

.suggestion-chips button:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

/* ── 疼痛选择器 (flex 居中) ── */
.pain-selector {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 6px;
  margin-top: var(--gap-sm);
  max-width: 400px;
}

.pain-btn {
  flex: 0 0 calc(20% - 6px);
  text-align: center;
  padding: 8px 4px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  cursor: pointer;
  background: var(--surface);
  transition: all 0.15s;
  font-size: 13px;
}

.pain-btn:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.pain-btn:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

.pain-num {
  display: block;
  font-family: var(--font-mono);
  font-size: 18px;
  font-weight: 700;
  color: var(--fg);
}

.pain-label {
  display: block;
  font-size: 10px;
  color: var(--muted);
  margin-top: 2px;
  white-space: nowrap;
}

/* ── 状态徽章 ── */
.status-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 12px;
  margin-top: var(--gap-xs);
}

.status-badge.generating { background: var(--warn-soft); color: var(--warn); }
.status-badge.success { background: var(--success-soft); color: var(--success); }
.status-badge.error { background: var(--danger-soft); color: var(--danger); }
.status-badge.warning { background: var(--warn-soft); color: var(--warn); }
.status-badge.mock { background: var(--fg-soft); color: var(--muted); }

/* ── 输入区 ── */
.chat-input-area {
  padding: 12px 16px;
  border-top: 1px solid var(--border);
  display: flex;
  gap: var(--gap-sm);
  background: var(--bg);
}

.btn-back {
  flex-shrink: 0;
  width: 38px; height: 38px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  cursor: pointer;
  color: var(--muted);
  transition: background 0.15s, color 0.15s;
}

.btn-back:hover {
  background: var(--fg-soft);
  color: var(--fg);
}

.btn-back:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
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

.chat-input-area .btn-primary {
  font-weight: 600;
  letter-spacing: 0.04em;
}

.chat-input-area input:disabled {
  background: var(--bg);
  color: var(--muted);
}

.chat-input-area .btn {
  flex-shrink: 0;
}

.input-hint {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  font-size: 11px;
  color: var(--border);
  letter-spacing: 0.03em;
  font-family: var(--font-mono);
  user-select: none;
}

/* ── 侧边栏 ── */
.triage-sidebar {
  display: flex;
  flex-direction: column;
  gap: var(--gap-md);
}

/* 通用卡片 */
.sidebar-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 20px;
}

.sidebar-card-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: var(--gap-md);
  display: flex;
  align-items: center;
  gap: 6px;
}

.sidebar-card-title svg {
  width: 16px; height: 16px;
  color: var(--muted);
}

/* 阶段列表 (3 阶段替代 9 步骤) */
.phase-list {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.phase-row {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}

.phase-row:last-child {
  border-bottom: none;
}

.phase-dot {
  width: 22px; height: 22px;
  border-radius: 50%;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  font-size: 11px;
  font-weight: 700;
  font-family: var(--font-mono);
  transition: all 0.3s;
  position: relative;
}

.phase-done .phase-dot {
  background: var(--success);
  color: white;
  animation: phaseDonePop 0.4s cubic-bezier(0.25, 0.75, 0.5, 1);
}

@keyframes phaseDonePop {
  0% { transform: scale(0.8); }
  50% { transform: scale(1.15); }
  100% { transform: scale(1); }
}

.phase-active .phase-dot {
  background: var(--accent);
  color: white;
  width: 26px;
  height: 26px;
  font-size: 12px;
  box-shadow: 0 0 0 4px color-mix(in oklch, var(--accent) 15%, transparent);
}

.phase-pending .phase-dot {
  background: var(--fg-soft);
  color: var(--muted);
}

.phase-pulse {
  position: absolute;
  width: 100%; height: 100%;
  border-radius: 50%;
  background: var(--accent);
  animation: phasePulse 1.8s ease-in-out infinite;
}

@keyframes phasePulse {
  0%, 100% { opacity: 0.4; transform: scale(1); }
  50% { opacity: 0.1; transform: scale(1.5); }
}

.phase-text {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.phase-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--fg);
}

.phase-desc {
  font-size: 11px;
  color: var(--muted);
}

.phase-pending .phase-label {
  color: var(--muted);
}

.phase-pending .phase-desc {
  color: var(--border);
}

/* 温馨提示卡片 */
.sidebar-card--tip {
  background: color-mix(in oklch, var(--accent) 3%, var(--surface));
  border-color: color-mix(in oklch, var(--accent) 8%, var(--border));
}

.tip-text {
  font-size: 12px;
  color: var(--muted);
  line-height: 1.6;
}

/* 紧急提示 (侧栏底部) */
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

.sidebar-emergency svg {
  flex-shrink: 0;
}

/* ── 响应式 ── */
@media (max-width: 960px) {
  .triage-layout {
    grid-template-columns: 1fr;
  }

  .triage-sidebar {
    display: grid;
    grid-template-columns: 1fr 1fr;
  }

  .chat-panel {
    height: calc(100dvh - 280px);
    min-height: 400px;
  }
}

@media (max-width: 640px) {
  .triage-sidebar {
    grid-template-columns: 1fr;
  }

  .chat-panel {
    height: calc(100dvh - 240px);
    min-height: 350px;
  }

  .pain-btn {
    flex: 0 0 calc(33.33% - 6px);
  }

  .msg {
    max-width: 92%;
  }
}
</style>
