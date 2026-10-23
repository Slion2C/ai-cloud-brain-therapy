<template>
  <div class="chat-panel">
    <div v-if="!patientId" class="chat-empty">
      <p>请先在左侧选择患者开始问诊</p>
    </div>

    <template v-else>
      <div class="chat-header">
        <span class="chat-title">问诊转写 · {{ patientName }}</span>
        <span class="chat-count">
          共 {{ messages.length }} 段<span
            v-if="speakerSummary.doctor + speakerSummary.patient > 0"
            class="speaker-summary"
          > · 医生 {{ speakerSummary.doctor }} · 患者 {{ speakerSummary.patient }}<span
            v-if="speakerSummary.unknown > 0"
            class="unknown-count"
          > · 待定 {{ speakerSummary.unknown }}</span></span>
        </span>
      </div>

      <div class="chat-messages" ref="messagesRef" role="log" aria-live="polite" aria-label="问诊转写记录">
        <div
          v-for="msg in messages"
          :key="msg.id"
          class="chat-segment"
          :class="`speaker-${msg.speaker || 'unknown'}`"
        >
          <div class="segment-time">{{ formatTime(msg.ts) }}</div>
          <div class="segment-body">
            <span
              v-if="classifyingIds.has(msg.id)"
              class="segment-role-chip chip-pending"
              title="正在识别说话人角色…"
            ><span class="pending-dot" aria-hidden="true"></span>识别中</span>
            <button
              v-else-if="msg.speaker"
              type="button"
              class="segment-role-chip"
              :class="`chip-${msg.speaker}`"
              :title="'点击切换为' + (msg.speaker === 'doctor' ? '患者' : '医生')"
              @click="emit('flipSpeaker', msg.id)"
            >{{ msg.speaker === 'doctor' ? '医生' : '患者' }}</button>
            <button
              v-else
              type="button"
              class="segment-role-chip chip-unassigned"
              title="点击指定角色（先默认为医生，再点可切换）"
              @click="emit('flipSpeaker', msg.id)"
            >指定角色</button>
            <div v-if="editingId !== msg.id" class="segment-text" @dblclick="startEdit(msg)">
              {{ msg.text }}
            </div>
            <textarea
              v-else
              ref="editInputRef"
              v-model="editText"
              class="segment-edit-input"
              rows="2"
              @blur="confirmEdit(msg)"
              @keydown.enter.prevent="confirmEdit(msg)"
              @keydown.escape="cancelEdit"
            ></textarea>
            <div v-if="editingId !== msg.id" class="segment-actions">
              <button class="seg-edit-btn" @click="startEdit(msg)" title="编辑">✎</button>
              <button class="seg-del-btn" @click="emit('deleteMessage', msg.id)" title="删除">✕</button>
            </div>
          </div>
        </div>
        <div v-if="messages.length === 0" class="chat-empty">
          <p>暂无转写记录，点麦克风开始录音，或用下方文字栏补录</p>
        </div>
      </div>

      <div class="chat-input-bar">
        <button
          type="button"
          class="mic-btn"
          :class="{ recording: asrStatus === 'recording' }"
          :title="micTitle"
          @click="toggleVoice"
          aria-label="语音输入"
        >
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" width="18" height="18">
            <path d="M12 2a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3z"/>
            <path d="M19 10v2a7 7 0 0 1-14 0v-2"/>
            <line x1="12" y1="19" x2="12" y2="22"/>
            <line x1="8" y1="22" x2="16" y2="22"/>
          </svg>
          <span v-if="asrStatus !== 'idle'" class="mic-dot"></span>
        </button>
        <input
          v-model="draftText"
          type="text"
          class="chat-input"
          placeholder="补录文字…（AI 会一起纳入病历）"
          :disabled="loading"
          @keydown.enter.prevent="onSend"
          aria-label="补录文字"
        />
        <button
          type="button"
          class="btn btn-ghost"
          :disabled="!draftText.trim() || loading"
          @click="onSend"
        >发送</button>
      </div>
      <div v-if="speechTip" class="speech-tip" :class="{ error: speechTip.includes('失败') || speechTip.includes('拒绝') || speechTip.includes('中断') }">
        {{ speechTip }}
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, nextTick, watch, computed } from 'vue'
import { fetchAsrConfig } from '@/api/client'

const props = defineProps({
  patientId: { type: Number, default: null },
  patientName: { type: String, default: '患者' },
  messages: { type: Array, required: true },
  classifyingIds: { type: Set, default: () => new Set() },
  speakerSummary: { type: Object, default: () => ({ doctor: 0, patient: 0, unknown: 0 }) },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['sendMessage', 'editMessage', 'deleteMessage', 'flipSpeaker'])

const draftText = ref('')
const messagesRef = ref(null)
const editingId = ref(null)
const editText = ref('')
const editInputRef = ref(null)
const speechTip = ref('')
let speechTipTimer = null

// ── ASR 状态机 ──
const asrConfig = ref(null)  // { baseUrl, model, apiKeyConfigured, sessionToken }
const asrConfigLoading = ref(false)
const asrStatus = ref('idle')  // idle → connecting → recording → stopping → idle

const micTitle = computed(() => {
  if (asrStatus.value === 'idle') return '语音输入（云端或浏览器）'
  if (asrStatus.value === 'recording') return '点击停止录音'
  return '语音处理中...'
})

let ws = null
let audioCtx = null
let mediaStream = null
let processor = null
// When the DashScope credentials/session are unavailable, use the browser's
// built-in Web Speech API.  Keep this separate from the PCM/WebSocket state so
// stopping one mode cannot accidentally tear down the other.
let browserRecognition = null

function browserRecognitionConstructor() {
  if (typeof window === 'undefined') return null
  return window.SpeechRecognition || window.webkitSpeechRecognition || null
}

// ─── VAD 自然断句 ───
// DashScope Realtime 用 VAD 自然断句：一次 800ms 停顿 = 一个 item_id = 一段话
// .text 事件 same-item 内累积（text 越来越长）；换 item_id 时 text 重置
let currentItemId = null
let currentItemText = ''

function commitCurrentItem() {
  const text = (currentItemText || '').trim()
  if (text) emit('sendMessage', text)
  currentItemId = null
  currentItemText = ''
}

function setSpeechTip(msg, isError = false) {
  speechTip.value = msg
  if (speechTipTimer) clearTimeout(speechTipTimer)
  speechTipTimer = setTimeout(() => { speechTip.value = '' }, isError ? 10000 : 3000)
}

function sendWsEvent(type, extra = {}) {
  if (!ws || ws.readyState !== WebSocket.OPEN) return
  ws.send(JSON.stringify({ event_id: 'evt_' + Date.now(), type, ...extra }))
}

function cleanup() {
  // 兜底：断连前提交任何未落地的最后一句
  commitCurrentItem()
  asrStatus.value = 'idle'
  const recognition = browserRecognition
  browserRecognition = null
  if (recognition) {
    // Calling stop() gives the browser one last chance to deliver a final
    // result.  Its callbacks check browserRecognition identity, so callbacks
    // arriving after cleanup cannot append stale text to a later recording.
    try { recognition.stop() } catch {}
  }
  if (processor) { processor.disconnect(); processor = null }
  if (audioCtx) { audioCtx.close().catch(() => {}); audioCtx = null }
  if (mediaStream) { mediaStream.getTracks().forEach(t => t.stop()); mediaStream = null }
  if (ws) {
    try { if (ws.readyState === WebSocket.OPEN) ws.close() } catch {}
    ws = null
  }
}

/**
 * Start the browser's native speech recognizer.  This is intentionally a
 * fallback for local/demo deployments: it does not send audio to our backend
 * and therefore does not need an ASR API key or a DashScope session token.
 */
function startBrowserRecognition(reason = '') {
  const Recognition = browserRecognitionConstructor()
  if (!Recognition) {
    setSpeechTip('当前浏览器不支持语音识别，请使用 Chrome/Edge 或继续文字录入', true)
    cleanup()
    return false
  }

  try {
    const recognition = new Recognition()
    browserRecognition = recognition
    recognition.continuous = true
    recognition.interimResults = false
    recognition.lang = 'zh-CN'

    recognition.onstart = () => {
      if (browserRecognition !== recognition) return
      asrStatus.value = 'recording'
      setSpeechTip(reason || '浏览器语音识别中，说话会自动转为文字')
    }

    recognition.onresult = (event) => {
      if (browserRecognition !== recognition) return
      // A result event may contain both interim and final alternatives.  Only
      // submit final text so a sentence is not duplicated in the transcript.
      const start = Number(event.resultIndex || 0)
      const finalText = Array.from(event.results || [])
        .slice(start)
        .filter(result => result && result.isFinal)
        .map(result => result[0]?.transcript || '')
        .join(' ')
        .trim()
      if (finalText) emit('sendMessage', finalText)
    }

    recognition.onerror = (event) => {
      if (browserRecognition !== recognition) return
      const code = event?.error || ''
      if (code === 'not-allowed' || code === 'service-not-allowed') {
        setSpeechTip('麦克风权限未开启，请允许浏览器使用麦克风，或继续文字录入', true)
      } else if (code === 'audio-capture') {
        setSpeechTip('未检测到麦克风，请检查设备权限或继续文字录入', true)
      } else {
        setSpeechTip('浏览器语音识别失败，已回退文字录入' + (code ? `（${code}）` : ''), true)
      }
      cleanup()
    }

    recognition.onend = () => {
      if (browserRecognition !== recognition) return
      // Native recognition can end on its own after a browser/network timeout.
      // Leave the transcript intact and return to idle so the doctor can start
      // another short recording without a stale recognition object.
      browserRecognition = null
      asrStatus.value = 'idle'
    }

    recognition.start()
    return true
  } catch (err) {
    setSpeechTip('启动浏览器语音识别失败，已回退文字录入' + (err?.message ? `：${err.message}` : ''), true)
    cleanup()
    return false
  }
}

async function toggleVoice() {
  // 录音中 → 停止
  if (asrStatus.value === 'recording') {
    asrStatus.value = 'stopping'
    setSpeechTip('正在收尾，等最后几秒转写…')
    if (browserRecognition) {
      // Let Web Speech deliver any final result before its onend callback
      // returns the control to idle.
      try { browserRecognition.stop() } catch { cleanup() }
    } else if (ws && ws.readyState === WebSocket.OPEN) {
      // 关键：延迟 700ms 再发 session.finish
      // 让 mic ScriptProcessor 4096 采样缓冲（≈256ms）+ WebSocket 在途音频
      // 有时间抵达 DashScope，避免最后一句被截断
      // 期间 onaudioprocess 允许在 'stopping' 状态继续发音频（见下方处理器逻辑）
      setTimeout(() => {
        if (!ws || ws.readyState !== WebSocket.OPEN) { cleanup(); return }
        sendWsEvent('session.finish')
        // 再等 3s 收 session.finished / 最终 delta，否则强制 cleanup
        setTimeout(() => { if (asrStatus.value !== 'idle') cleanup() }, 3000)
      }, 700)
    } else {
      cleanup()
    }
    return
  }
  // 过渡状态中 → 不响应
  if (asrStatus.value !== 'idle') return

  await startVoice()
}

async function startVoice() {
  if (asrStatus.value !== 'idle') return
  asrStatus.value = 'connecting'

  // 从后端获取 ASR 配置
  if (!asrConfig.value) {
    try {
      asrConfigLoading.value = true
      const cfg = await fetchAsrConfig()
      if (!cfg.apiKeyConfigured) {
        // The browser recognizer keeps the demo usable before an administrator
        // configures DashScope.  It runs locally in the browser and follows
        // the same microphone permission prompt as the patient experience.
        startBrowserRecognition('云端语音未配置，已切换浏览器语音识别')
        return
      }
      if (!cfg.sessionToken) {
        startBrowserRecognition('云端语音会话未启用，已切换浏览器语音识别')
        return
      }
      asrConfig.value = cfg
    } catch {
      // A transient config/API failure should not prevent a local demo from
      // recording.  Try the browser API and keep the text input available if
      // this browser does not implement SpeechRecognition.
      startBrowserRecognition('云端配置不可用，已切换浏览器语音识别')
      return
    } finally {
      asrConfigLoading.value = false
    }
  }

  try {
    const model = asrConfig.value.model || 'qwen3-asr-flash-realtime'
    const proxyUrl = `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/asr-proxy/api-ws/v1/realtime?model=${encodeURIComponent(model)}&token=${encodeURIComponent(asrConfig.value.sessionToken)}`
    ws = new WebSocket(proxyUrl)

    ws.onopen = () => {
      sendWsEvent('session.update', {
        session: {
          input_audio_format: 'pcm',
          sample_rate: 16000,
          input_audio_transcription: { language: 'zh' },
          // 800ms 静音断段 — 自然停顿断成一段，医生按停止才真正停
          turn_detection: { type: 'server_vad', threshold: 0.0, silence_duration_ms: 800 }
        }
      })
    }

    ws.onopen = ws.onopen /* no-op keep */
    ws.addEventListener('open', () => console.log('[ASR] WS opened'))

    ws.onmessage = (event) => {
      let data
      try { data = JSON.parse(event.data) } catch { console.log('[ASR] raw non-json:', event.data); return }
      console.log('[ASR] event:', data.type, data)

      const t = data.type || ''
      if (t === 'session.updated') {
        startMicrophone()
        asrStatus.value = 'recording'
        setSpeechTip('录音中，说话会自动转为文字')
        return
      }
      if (t === 'session.finished') {
        commitCurrentItem()
        cleanup()
        return
      }
      if (t === 'error') {
        setSpeechTip('识别错误: ' + (data.error?.message || ''), true)
        cleanup()
        return
      }
      // DashScope Realtime 事件模式：
      // - conversation.item.input_audio_transcription.text  累积式流式，text 随说话变长
      // - conversation.item.input_audio_transcription.done/completed  一句结束（如果 API 会发）
      if (t.startsWith('conversation.item.input_audio_transcription')) {
        const isFinal = t.endsWith('.done') || t.endsWith('.completed') || t.endsWith('.commit')
        const incomingItem = data.item_id || null
        const incomingText = (data.transcript || data.text || '').trim()

        // 新 item 开始：提交上一 item 为最终段
        if (incomingItem && currentItemId && incomingItem !== currentItemId) {
          commitCurrentItem()
        }
        if (incomingItem) currentItemId = incomingItem
        if (incomingText) currentItemText = incomingText

        // 显式的一句结束事件：commit
        if (isFinal) commitCurrentItem()
        return
      }
      // 兜底：如果模型直接发了 done/completed 顶层事件
      if (t === 'response.done' || t === 'conversation.item.done') {
        commitCurrentItem()
      }
    }

    ws.onerror = (e) => {
      console.log('[ASR] WS error', e)
      setSpeechTip('连接失败，请检查网络', true)
      cleanup()
    }

    ws.onclose = (e) => {
      console.log('[ASR] WS closed', e.code, e.reason)
      if (asrStatus.value !== 'idle') cleanup()
    }
  } catch (err) {
    setSpeechTip('启动失败: ' + (err.message || ''), true)
    cleanup()
  }
}

async function startMicrophone() {
  if (mediaStream || audioCtx || processor) return
  try {
    mediaStream = await navigator.mediaDevices.getUserMedia({ audio: true })
    audioCtx = new AudioContext({ sampleRate: 16000 })
    const source = audioCtx.createMediaStreamSource(mediaStream)
    processor = audioCtx.createScriptProcessor(4096, 1, 1)

    processor.onaudioprocess = (e) => {
      // 允许 'stopping' 期间继续送音频：给 mic 缓冲和网络在途包 700ms 窗口抵达服务器
      // session.finish 发出后由 cleanup() 断开 processor 才真正止音
      const s = asrStatus.value
      if ((s !== 'recording' && s !== 'stopping') || !ws || ws.readyState !== WebSocket.OPEN) return
      const input = e.inputBuffer.getChannelData(0)
      const pcm = new Int16Array(input.length)
      for (let i = 0; i < input.length; i++) {
        const s = Math.max(-1, Math.min(1, input[i]))
        pcm[i] = s < 0 ? s * 0x8000 : s * 0x7FFF
      }
      const bytes = new Uint8Array(pcm.buffer)
      let binary = ''
      for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i])
      sendWsEvent('input_audio_buffer.append', { audio: btoa(binary) })
    }

    source.connect(processor)
    processor.connect(audioCtx.destination)
  } catch (err) {
    setSpeechTip('麦克风启动失败: ' + (err.message || ''), true)
    cleanup()
  }
}

// ── 消息操作 ──
function formatTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  const pad = n => String(n).padStart(2, '0')
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

function onSend() {
  const text = draftText.value.trim()
  if (!text) return
  emit('sendMessage', text)
  draftText.value = ''
}

function startEdit(msg) {
  editingId.value = msg.id
  editText.value = msg.text
  nextTick(() => {
    if (editInputRef.value) {
      editInputRef.value.focus()
      editInputRef.value.select()
    }
  })
}

function confirmEdit(msg) {
  const newText = editText.value.trim()
  if (newText && newText !== msg.text) {
    emit('editMessage', { id: msg.id, text: newText })
  }
  editingId.value = null
  editText.value = ''
}

function cancelEdit() {
  editingId.value = null
  editText.value = ''
}

// ── 自动滚动 ──
watch(() => props.messages.length, async () => {
  await nextTick()
  if (messagesRef.value) messagesRef.value.scrollTop = messagesRef.value.scrollHeight
})
</script>

<style scoped>
.chat-panel { display: flex; flex-direction: column; height: 100%; min-height: 480px; }
.chat-empty { display: grid; place-items: center; flex: 1; color: var(--muted); font: 400 13px/1.4 var(--font-body); padding: 40px 20px; text-align: center; }
.chat-header { display: flex; align-items: baseline; justify-content: space-between; padding: 0 0 8px; border-bottom: 1px solid var(--border); }
.chat-title { font: 600 13px/1.3 var(--font-body); }
.chat-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.chat-messages { flex: 1; overflow-y: auto; padding: 12px 0; display: flex; flex-direction: column; gap: 12px; }
.chat-segment { display: grid; grid-template-columns: 62px 1fr; align-items: baseline; gap: 8px; padding: 4px 8px 4px 4px; border-bottom: 1px dashed var(--border); border-left: 3px solid transparent; transition: border-left-color 0.2s, background 0.2s; }
.chat-segment:last-child { border-bottom: 0; }
.chat-segment.speaker-doctor { border-left-color: var(--accent, #10b981); background: color-mix(in oklch, var(--accent, #10b981) 5%, transparent); }
.chat-segment.speaker-patient { border-left-color: #94a3b8; background: color-mix(in oklch, #94a3b8 5%, transparent); }
.segment-time { font: 400 11px/1.4 var(--font-mono); color: var(--muted); white-space: nowrap; }
.segment-body { position: relative; padding-right: 40px; }
.segment-role-chip { display: inline-block; padding: 1px 6px; margin: 0 6px 4px 0; border-radius: 999px; border: 1px solid transparent; font: 500 10px/1.4 var(--font-body); cursor: pointer; user-select: none; vertical-align: middle; }
.segment-role-chip.chip-doctor { color: var(--accent, #10b981); background: color-mix(in oklch, var(--accent, #10b981) 12%, transparent); border-color: color-mix(in oklch, var(--accent, #10b981) 30%, transparent); }
.segment-role-chip.chip-patient { color: #64748b; background: color-mix(in oklch, #94a3b8 15%, transparent); border-color: color-mix(in oklch, #94a3b8 30%, transparent); }
.segment-role-chip.chip-pending { color: var(--muted); background: color-mix(in oklch, var(--muted, #6b7c7a) 8%, transparent); border-color: color-mix(in oklch, var(--muted, #6b7c7a) 22%, transparent); display: inline-flex; align-items: center; gap: 4px; cursor: default; }
.segment-role-chip.chip-unassigned { color: var(--muted); background: transparent; border: 1px dashed color-mix(in oklch, var(--muted, #6b7c7a) 40%, transparent); }
.segment-role-chip.chip-unassigned:hover { color: var(--accent); border-color: var(--accent); background: color-mix(in oklch, var(--accent, #10b981) 8%, transparent); }
.pending-dot { width: 6px; height: 6px; background: currentColor; border-radius: 50%; opacity: 0.6; animation: role-pulse 1.1s ease-in-out infinite; }
@keyframes role-pulse { 0%, 100% { opacity: 0.25; transform: scale(0.85); } 50% { opacity: 0.9; transform: scale(1); } }
.speaker-summary { color: var(--muted); font-weight: 400; }
.unknown-count { color: var(--warning, #c17c00); }
.segment-role-chip:hover:not(.chip-pending) { filter: brightness(0.95); }
.segment-text { font: 400 13px/1.55 var(--font-body); color: var(--fg); word-break: break-word; white-space: pre-wrap; cursor: text; padding: 2px 0; display: inline; }
.segment-edit-input { width: 100%; padding: 4px 6px; border: 1px solid var(--accent); border-radius: 6px; font: 400 13px/1.4 var(--font-body); background: var(--bg); color: var(--fg); outline: none; resize: vertical; box-sizing: border-box; }
.segment-actions { position: absolute; top: 0; right: 0; display: flex; gap: 4px; opacity: 0; transition: opacity 0.15s; }
.chat-segment:hover .segment-actions { opacity: 1; }
.seg-edit-btn, .seg-del-btn { background: none; border: none; padding: 0 2px; font-size: 12px; color: var(--muted); cursor: pointer; line-height: 1; }
.seg-edit-btn:hover { color: var(--accent); }
.seg-del-btn:hover { color: var(--danger, #e53e3e); }
.chat-input-bar { display: flex; gap: 6px; padding-top: 10px; border-top: 1px solid var(--border); margin-top: 8px; align-items: center; }
.chat-input { flex: 1; padding: 7px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.chat-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.chat-input:disabled { opacity: 0.5; }
.mic-btn { position: relative; display: grid; place-items: center; width: 34px; height: 34px; border: 1px solid var(--border); border-radius: 50%; background: var(--bg); color: var(--muted); cursor: pointer; transition: all 0.15s; flex-shrink: 0; }
.mic-btn:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); }
.mic-btn.recording { border-color: var(--danger, #e53e3e); color: var(--danger, #e53e3e); }
.mic-btn:disabled { opacity: 0.35; cursor: not-allowed; }
.mic-dot { position: absolute; top: -1px; right: -1px; width: 7px; height: 7px; border-radius: 50%; background: var(--danger, #e53e3e); }
.btn-ghost { white-space: nowrap; padding: 6px 14px; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); color: var(--muted); font-size: 13px; cursor: pointer; transition: all 0.15s; }
.btn-ghost:hover:not(:disabled) { border-color: var(--muted); color: var(--fg); }
.btn-ghost:disabled { opacity: 0.4; cursor: not-allowed; }
.speech-tip { margin-top: 6px; padding: 5px 10px; border-radius: 6px; font: 400 12px/1.4 var(--font-body); color: var(--muted); background: var(--fg-soft); }
.speech-tip.error { color: var(--danger, #c53030); background: color-mix(in oklch, var(--danger, #c53030) 8%, transparent); }
</style>
