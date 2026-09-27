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

                <!-- 内联分诊结果卡片（含医生名片 + 确认/挂号操作） -->
                <div v-if="msg.extras?.draftTriageId" class="ir-card" :class="{ 'ir-card--confirmed': confirmedTriageId === msg.extras.draftTriageId }">
                  <!-- 风险 + 科室 -->
                  <div class="ir-top">
                    <span class="ir-risk" :class="irRiskClass(msg.extras.riskLevel)">{{ msg.extras.riskLevel || '未评估' }}</span>
                    <span class="ir-dept">{{ msg.extras.recommendedDepartment }}</span>
                    <span v-if="msg.extras.mockUsed" class="ir-mock">演示建议</span>
                  </div>

                  <!-- 医生名片 -->
                  <div v-if="msg.extras.recommendedDoctor" class="ir-doctor-card">
                    <div class="ir-doc-avatar">{{ msg.extras.recommendedDoctor[0] }}</div>
                    <div class="ir-doc-info">
                      <div class="ir-doc-name">
                        {{ msg.extras.recommendedDoctor }}
                        <span v-if="msg.extras.doctorTitle" class="ir-doc-title">{{ msg.extras.doctorTitle }}</span>
                      </div>
                      <div class="ir-doc-dept">{{ msg.extras.recommendedDepartment }}</div>
                      <div v-if="msg.extras.doctorSpecialty" class="ir-doc-tags">
                        <span v-for="tag in (msg.extras.doctorSpecialty as string).split('、')" :key="tag" class="ir-doc-tag">{{ tag }}</span>
                      </div>
                      <p class="portal-muted">具体号源请在预约时选择日期查看。</p>
                    </div>
                  </div>

                  <!-- 分诊依据 -->
                  <div v-if="msg.extras.evidence" class="ir-row">
                    <span class="ir-label">分诊依据</span>
                    <p class="ir-evidence">{{ msg.extras.evidence }}</p>
                  </div>

                  <!-- 操作按钮 -->
                  <div class="ir-actions">
                    <button
                      v-if="confirmedTriageId !== msg.extras.draftTriageId"
                      class="ir-btn ir-btn-primary"
                      :disabled="confirmingId === msg.extras.draftTriageId"
                      @click.stop="handleInlineConfirm(msg.extras.draftTriageId)"
                    >
                      {{ confirmingId === msg.extras.draftTriageId ? '确认中…' : '确认分诊结果' }}
                    </button>
                    <template v-else>
                      <span class="ir-badge-ok">✓ 已确认</span>
                      <button class="ir-btn ir-btn-accent" @click.stop="handleGoToRegistration">
                        去挂号 →
                      </button>
                    </template>
                  </div>
                </div>

                <!-- 无草稿的简易标签（降级/错误场景） -->
                <div v-else-if="msg.extras?.recommendedDepartment" class="ai-extras">
                  <div class="extra-tag">{{ msg.extras.recommendedDepartment }}</div>
                  <div class="extra-tag extra-tag--risk" :class="riskClass(msg.extras.riskLevel)">{{ msg.extras.riskLevel }}</div>
                  <div v-if="msg.extras.mockUsed" class="extra-tag extra-tag--mock">演示建议</div>
                </div>
              </div>
            </div>
          </div>
          <div v-if="error" class="portal-error" role="alert">{{ error }}</div>
          <div class="chat-input-area">
            <input
              type="text"
              v-model="inputText"
              placeholder="描述您的症状…"
              :disabled="isWaiting || isCompleted"
              aria-label="症状描述"
              @keydown.enter="!$event.isComposing && sendMessage()"
              autofocus
            />
            <button
              type="button"
              class="voice-btn"
              :class="{ 'is-listening': isListening }"
              :disabled="isWaiting || isCompleted"
              :aria-label="isListening ? '停止语音输入' : '开始语音输入'"
              :aria-pressed="isListening"
              title="语音输入"
              @click="toggleVoiceInput"
            >
              <svg v-if="!isListening" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <rect x="9" y="3" width="6" height="11" rx="3" />
                <path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M8.5 21h7" />
              </svg>
              <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <rect x="9" y="3" width="6" height="11" rx="3" />
                <path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M8.5 21h7" />
              </svg>
            </button>
            <button class="btn btn-primary" :disabled="isWaiting || isCompleted || !inputText.trim()" @click="sendMessage">
              {{ isWaiting ? '分析中…' : '发送' }}
            </button>
          </div>
          <p v-if="isListening" class="voice-status" role="status">正在听取，请描述您的症状...</p>
          <p v-else-if="voiceError" class="voice-status voice-status--error" role="alert">{{ voiceError }}</p>
          <div v-if="isCompleted" class="chat-completed">本次分诊已完成，可确认建议并预约。<button class="btn btn-ghost" :disabled="!!confirmingId" @click="restart">重新分诊</button></div>
        </div>

        <!-- 侧边栏 -->
        <aside class="triage-sidebar">
          <div class="sidebar-card">
            <h3 class="sidebar-card-title">本次分诊建议</h3>
            <template v-if="recommendation"><span class="portal-tag">AI 辅助建议</span><h3 style="margin-top:16px">{{ recommendation.recommendedDepartment || '科室待确认' }}</h3><p class="portal-muted">{{ recommendation.recommendedDoctor || '暂未推荐医生' }}</p><hr class="portal-rule"/><p class="portal-muted">{{ recommendation.evidence || '请查看对话中的详细说明。' }}</p><p v-if="recommendation.riskLevel" class="portal-muted" style="margin-top:12px">风险提示：{{ recommendation.riskLevel }}</p></template>
            <p v-else class="portal-muted">补充症状和持续时间后，推荐的科室与医生将在这里显示。</p>
          </div>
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
            <template v-if="!confirmedTriageId">
              <button class="btn btn-primary btn-lg" style="width:100%;" :disabled="!!confirmingId" @click="handleInlineConfirm(draftTriageId)">
                {{ confirmingId ? '确认中…' : '确认分诊结果' }}
              </button>
            </template>
            <template v-else>
              <button class="btn btn-primary btn-lg" style="width:100%;" @click="handleGoToRegistration">
                去挂号 →
              </button>
            </template>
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
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { isPatientConfirmedTriage, useTriage } from '@/composables/useTriage'

const { messages, consultChat, confirmTriage, draftTriageId, isWaiting, isCompleted, aiStatus, reset, error } = useTriage()

const router = useRouter()
const chatRef = ref<HTMLElement | null>(null)
const inputText = ref('')
const isListening = ref(false)
const voiceError = ref('')
const confirmedTriageId = ref<number | null>(null)
const confirmingId = ref<number | null>(null)
const recommendation = computed(() => [...messages.value].reverse().find(message => message.extras?.recommendedDepartment)?.extras)

interface SpeechRecognitionResultLike {
  isFinal: boolean
  [index: number]: { transcript: string }
}

interface SpeechRecognitionEventLike extends Event {
  resultIndex: number
  results: { length: number; [index: number]: SpeechRecognitionResultLike }
}

interface SpeechRecognitionLike {
  lang: string
  continuous: boolean
  interimResults: boolean
  start: () => void
  stop: () => void
  onresult: ((event: SpeechRecognitionEventLike) => void) | null
  onerror: ((event: { error: string }) => void) | null
  onend: (() => void) | null
}

type SpeechRecognitionFactory = new () => SpeechRecognitionLike
let speechRecognition: SpeechRecognitionLike | null = null

function getSpeechRecognitionFactory(): SpeechRecognitionFactory | null {
  const speechWindow = window as Window & { SpeechRecognition?: SpeechRecognitionFactory; webkitSpeechRecognition?: SpeechRecognitionFactory }
  return speechWindow.SpeechRecognition || speechWindow.webkitSpeechRecognition || null
}

function toggleVoiceInput() {
  voiceError.value = ''
  if (isListening.value) {
    speechRecognition?.stop()
    return
  }
  const Factory = getSpeechRecognitionFactory()
  if (!Factory) {
    voiceError.value = '当前浏览器不支持语音输入，请使用文字输入。'
    return
  }
  speechRecognition = new Factory()
  speechRecognition.lang = 'zh-CN'
  speechRecognition.continuous = false
  speechRecognition.interimResults = false
  speechRecognition.onresult = (event) => {
    const transcripts: string[] = []
    for (let index = event.resultIndex; index < event.results.length; index += 1) {
      const result = event.results[index]
      if (result?.isFinal) transcripts.push(result[0].transcript)
    }
    const transcript = transcripts.join('').trim()
    if (transcript) inputText.value = `${inputText.value.trim()}${inputText.value.trim() ? '，' : ''}${transcript}`
  }
  speechRecognition.onerror = (event) => {
    const messages: Record<string, string> = {
      'not-allowed': '麦克风权限未开启，请允许浏览器使用麦克风。',
      'audio-capture': '未检测到可用麦克风，请检查设备后重试。',
      'no-speech': '没有听到语音，请靠近麦克风再试一次。',
    }
    voiceError.value = messages[event.error] || '语音输入失败，请改用文字输入。'
    isListening.value = false
  }
  speechRecognition.onend = () => { isListening.value = false }
  try {
    speechRecognition.start()
    isListening.value = true
  } catch {
    voiceError.value = '语音输入暂时无法启动，请稍后重试。'
    isListening.value = false
  }
}
function restart() {
  reset(); inputText.value = ''; confirmedTriageId.value = null
  for (const key of ['triageDept', 'triageDoctor', 'latestTriageId', 'latestTriageResult']) sessionStorage.removeItem(key)
}

const statusText = computed(() => {
  const map: Record<string, string> = { online: '在线', generating: 'AI 分析中…', error: '响应异常' }
  return map[aiStatus.value] || '在线'
})

function formatText(text: string) {
  if (!text) return ''
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/\n/g, '<br/>')
}

function riskClass(level?: string) {
  if (!level) return ''
  if (level.includes('高')) return 'extra-tag--high'
  if (level.includes('中')) return 'extra-tag--medium'
  return ''
}

function irRiskClass(level?: string) {
  if (!level) return ''
  if (level.includes('高')) return 'ir-risk--high'
  if (level.includes('中')) return 'ir-risk--medium'
  return 'ir-risk--low'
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
    // Composable keeps the error state; restore only when the patient has not typed again.
    if (!inputText.value.trim()) inputText.value = text
  }
}

async function handleInlineConfirm(draftId: number) {
  if (confirmingId.value) return
  confirmingId.value = draftId
  try {
    const result = await confirmTriage(draftId)
    const confirmed = isPatientConfirmedTriage(result)
    if (!confirmed) throw new Error('分诊尚未确认，请重试。')
    confirmedTriageId.value = draftId
    sessionStorage.setItem('latestTriageId', String(result.triageId))
    sessionStorage.setItem('latestTriageResult', JSON.stringify(result))
  } catch (e) {
    error.value = e instanceof Error ? e.message : '分诊确认失败，请重试。'
  } finally {
    confirmingId.value = null
  }
}

function handleGoToRegistration() {
  if (!confirmedTriageId.value) return
  const confirmedMsg = messages.value.find(m => m.extras?.draftTriageId === confirmedTriageId.value)
  if (confirmedMsg?.extras?.recommendedDepartment) {
    sessionStorage.setItem('triageDept', confirmedMsg.extras.recommendedDepartment)
  }
  if (confirmedMsg?.extras?.recommendedDoctor) {
    sessionStorage.setItem('triageDoctor', confirmedMsg.extras.recommendedDoctor)
  }
  router.push('/registration')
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

onBeforeUnmount(() => {
  speechRecognition?.stop()
  speechRecognition = null
})
</script>

<style scoped>
.triage-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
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

/* 内联分诊结果卡片（含医生名片） */
.ir-card {
  margin-top: var(--gap-sm);
  padding: var(--gap-sm) var(--gap-md);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  font-size: 13px;
  transition: border-color 0.3s, background 0.3s;
}
.ir-card--confirmed {
  border-color: var(--success);
  background: color-mix(in oklch, var(--success) 4%, var(--bg));
}
.ir-top {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: var(--gap-sm);
}
.ir-risk {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.5;
}
.ir-risk--low { background: var(--success-soft); color: var(--success); }
.ir-risk--medium { background: var(--warn-soft); color: var(--warn); }
.ir-risk--high { background: var(--danger-soft); color: var(--danger); }
.ir-dept { font-weight: 600; font-size: 14px; }
.ir-mock { font-size: 10px; padding: 1px 5px; border-radius: 4px; background: var(--fg-soft); color: var(--muted); margin-left: auto; }

/* 医生名片 */
.ir-doctor-card {
  display: flex;
  gap: var(--gap-sm);
  padding: var(--gap-sm);
  margin-bottom: var(--gap-sm);
  background: color-mix(in oklch, var(--accent) 3%, var(--surface));
  border: 1px solid var(--border);
  border-radius: var(--radius);
}
.ir-doc-avatar {
  width: 44px; height: 44px;
  border-radius: 50%;
  background: var(--accent-bg);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-size: 17px;
  font-weight: 700;
  flex-shrink: 0;
}
.ir-doc-info { flex: 1; min-width: 0; }
.ir-doc-name { font-size: 14px; font-weight: 700; display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.ir-doc-title { font-size: 11px; font-weight: 500; color: var(--accent); background: var(--accent-soft); padding: 1px 6px; border-radius: 4px; }
.ir-doc-dept { font-size: 12px; color: var(--muted); margin-top: 1px; }
.ir-doc-tags { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 4px; }
.ir-doc-tag { font-size: 10px; padding: 1px 6px; border-radius: 4px; background: var(--fg-soft); color: var(--muted); }
.ir-doc-meta { display: flex; align-items: center; gap: var(--gap-sm); margin-top: 4px; font-size: 11px; flex-wrap: wrap; }
.ir-doc-queue { color: var(--muted); }
.ir-doc-wait { color: var(--muted); }
.ir-doc-available { font-weight: 600; padding: 0 4px; }
.ir-doc-available.avail { color: var(--success); }
.ir-doc-available.full { color: var(--danger); }

.ir-row { display: flex; gap: 6px; margin-top: 4px; font-size: 12px; line-height: 1.5; }
.ir-label { color: var(--muted); flex-shrink: 0; min-width: 56px; }
.ir-evidence { margin: 0; color: var(--muted); }
.ir-actions { display: flex; align-items: center; gap: var(--gap-sm); margin-top: var(--gap-sm); padding-top: var(--gap-sm); border-top: 1px solid var(--border); }
.ir-btn {
  padding: 5px 14px; border: none; border-radius: var(--radius); font-size: 12px; font-weight: 600;
  cursor: pointer; transition: all 0.15s; line-height: 1.5;
}
.ir-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.ir-btn-primary { background: var(--accent); color: white; }
.ir-btn-primary:hover:not(:disabled) { filter: brightness(1.1); }
.ir-btn-accent { background: var(--success); color: white; }
.ir-btn-accent:hover { filter: brightness(1.1); }
.ir-badge-ok { font-size: 12px; font-weight: 600; color: var(--success); display: flex; align-items: center; gap: 3px; }

.chat-input-area {
  padding: 12px 16px;
  border-top: 1px solid var(--border);
  display: flex;
  gap: var(--gap-sm);
  background: var(--bg);
}
.chat-completed { padding:12px 16px; border-top:1px solid var(--border); background:var(--accent-bg); font-size:13px; }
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
.voice-btn {
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  display: grid;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  color: var(--muted);
  transition: color .15s, border-color .15s, background .15s;
}
.voice-btn svg { width: 19px; height: 19px; }
.voice-btn:hover:not(:disabled) { color: var(--accent); border-color: var(--accent); }
.voice-btn.is-listening { color: var(--danger); border-color: var(--danger); background: var(--danger-soft); animation: voicePulse 1.2s ease-in-out infinite; }
.voice-btn:disabled { opacity: .5; cursor: not-allowed; }
.voice-status { margin: -5px 16px 10px; color: var(--accent); font-size: 12px; }
.voice-status--error { color: var(--danger); }
@keyframes voicePulse { 0%, 100% { box-shadow: 0 0 0 0 color-mix(in oklch, var(--danger) 18%, transparent); } 50% { box-shadow: 0 0 0 4px color-mix(in oklch, var(--danger) 10%, transparent); } }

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
  .voice-btn { width: 40px; flex-basis: 40px; }
  .chat-header { padding: 12px 14px; }
  .triage-sidebar {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--gap-sm);
  }
  .sidebar-card { margin-bottom: 0; padding: 14px; }
  .sidebar-card--action { grid-column: 1 / -1; }
  .sidebar-card--tip { grid-column: 1 / -1; }
  .sidebar-emergency { grid-column: 1 / -1; }
}
</style>
