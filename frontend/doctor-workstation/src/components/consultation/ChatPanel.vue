<template>
  <div class="chat-panel">
    <div v-if="!patientId" class="chat-empty">
      <p>请先在左侧选择患者开始问诊</p>
    </div>

    <template v-else>
      <div class="chat-header">
        <span class="chat-title">与 {{ patientName }} 的对话</span>
        <span class="chat-count">共 {{ messages.length }} 条</span>
      </div>

      <div class="chat-messages" ref="messagesRef" role="log" aria-live="polite" aria-label="问诊对话记录">
        <div
          v-for="msg in messages"
          :key="msg.id"
          class="chat-msg"
          :class="msg.sender"
        >
          <div class="chat-avatar" :class="msg.sender" aria-hidden="true">
            {{ msg.sender === 'doctor' ? '医' : '患' }}
          </div>
          <div class="chat-bubble" :class="msg.sender">
            <div class="chat-sender">{{ msg.sender === 'doctor' ? '医生' : '患者' }}</div>
            <div class="chat-text">{{ msg.text }}</div>
            <div class="chat-time">{{ formatTime(msg.ts) }}</div>
          </div>
        </div>
        <div v-if="messages.length === 0" class="chat-empty">
          <p>暂无对话记录</p>
        </div>
      </div>

      <div class="chat-input-bar">
        <input
          v-model="draftText"
          type="text"
          class="chat-input"
          placeholder="输入问诊内容…"
          :disabled="loading"
          @keydown.enter.prevent="onSend"
          aria-label="问诊内容输入"
        />
        <button
          type="button"
          class="btn btn-secondary"
          :disabled="!draftText.trim() || loading"
          @click="onSend"
        >发送</button>
        <button
          type="button"
          class="btn btn-primary"
          :disabled="loading || messages.length === 0"
          :aria-busy="loading"
          :aria-label="loading ? 'AI 正在生成病历' : '调用 AI 生成结构化病历'"
          @click="onGenerate"
        >
          <span v-if="loading" class="spinner spinner-sm" aria-hidden="true"></span>
          {{ loading ? 'AI 生成中…' : 'AI 生成病历' }}
        </button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, nextTick, watch } from 'vue'

const props = defineProps({
  patientId: { type: Number, default: null },
  patientName: { type: String, default: '患者' },
  messages: { type: Array, required: true },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['generate', 'sendMessage'])

const draftText = ref('')
const messagesRef = ref(null)

function formatTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

function onSend() {
  const text = draftText.value.trim()
  if (!text) return
  emit('sendMessage', text)
  draftText.value = ''
}

function onGenerate() {
  emit('generate')
}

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

.chat-messages { flex: 1; overflow-y: auto; padding: 12px 0; display: flex; flex-direction: column; gap: 10px; }

.chat-msg { display: flex; gap: 8px; align-items: flex-start; }
.chat-msg.patient { flex-direction: row-reverse; }
.chat-avatar { width: 28px; height: 28px; border-radius: 50%; display: grid; place-items: center; font: 600 11px/1 var(--font-display); flex-shrink: 0; }
.chat-avatar.doctor { background: var(--accent); color: #fff; }
.chat-avatar.patient { background: var(--fg-soft); color: var(--muted); }

.chat-bubble { max-width: 70%; padding: 8px 12px; border-radius: 10px; }
.chat-bubble.doctor { background: var(--accent-soft); border: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); }
.chat-bubble.patient { background: var(--fg-soft); border: 1px solid var(--border); }
.chat-sender { font: 500 10px/1 var(--font-mono); color: var(--muted); margin-bottom: 2px; }
.chat-text { font: 400 13px/1.5 var(--font-body); color: var(--fg); word-break: break-word; white-space: pre-wrap; }
.chat-time { font: 400 10px/1 var(--font-mono); color: var(--muted); margin-top: 4px; }

.chat-input-bar { display: flex; gap: 6px; padding-top: 10px; border-top: 1px solid var(--border); margin-top: 8px; }
.chat-input { flex: 1; padding: 7px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.chat-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.chat-input:disabled { opacity: 0.5; }

.btn-secondary { white-space: nowrap; }
.btn-primary { white-space: nowrap; }
</style>
