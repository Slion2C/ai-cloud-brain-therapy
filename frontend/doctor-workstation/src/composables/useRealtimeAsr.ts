import { computed, ref } from 'vue'
import { fetchAsrConfig } from '@/api/client'
import type { AsrConfigResponse } from '@/types'

export interface AsrTranscript {
  text: string
  confidence?: number
}

export type AsrStatus = 'idle' | 'connecting' | 'recording' | 'stopping'

type TranscriptHandler = (transcript: AsrTranscript) => void

// This is the realtime protocol used by the legacy consultation panel,
// extracted for the outpatient copilot so both entry points use the same
// DashScope proxy, PCM format, VAD settings, and finish window.
const status = ref<AsrStatus>('idle')
const voiceError = ref('')
const voiceRecording = computed(() => status.value !== 'idle')
const voiceSupported = computed(() => (
  typeof navigator !== 'undefined'
  && !!navigator.mediaDevices?.getUserMedia
  && typeof WebSocket !== 'undefined'
  && typeof AudioContext !== 'undefined'
))

let asrConfig: AsrConfigResponse | null = null
let ws: WebSocket | null = null
let audioCtx: AudioContext | null = null
let mediaStream: MediaStream | null = null
let audioSource: MediaStreamAudioSourceNode | null = null
let processor: ScriptProcessorNode | null = null
let finishTimer: ReturnType<typeof setTimeout> | null = null
let finishResolve: (() => void) | null = null
let currentItemId: string | null = null
let currentItemText = ''
let currentConfidence: number | undefined
let transcriptHandler: TranscriptHandler | null = null

function errorMessage(cause: unknown): string {
  return cause instanceof Error ? cause.message : String(cause || '')
}

function setError(message: string) {
  voiceError.value = message
}

function sendWsEvent(type: string, extra: Record<string, unknown> = {}) {
  if (!ws || ws.readyState !== WebSocket.OPEN) return
  ws.send(JSON.stringify({ event_id: 'evt_' + Date.now(), type, ...extra }))
}

function commitCurrentItem() {
  const text = currentItemText.trim()
  if (text && transcriptHandler) {
    transcriptHandler({ text, confidence: currentConfidence })
  }
  currentItemId = null
  currentItemText = ''
  currentConfidence = undefined
}

function cleanup(commit = true) {
  if (commit) commitCurrentItem()
  if (finishTimer) {
    clearTimeout(finishTimer)
    finishTimer = null
  }

  status.value = 'idle'
  processor?.disconnect()
  processor = null
  audioSource?.disconnect()
  audioSource = null
  if (audioCtx) {
    void audioCtx.close().catch(() => {})
    audioCtx = null
  }
  mediaStream?.getTracks().forEach(track => track.stop())
  mediaStream = null

  const socket = ws
  ws = null
  if (socket) {
    try {
      if (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING) socket.close()
    } catch {
      // The browser may already have closed the socket.
    }
  }

  currentItemId = null
  currentItemText = ''
  currentConfidence = undefined
  transcriptHandler = null
  finishResolve?.()
  finishResolve = null
}

async function startMicrophone() {
  if (mediaStream || audioCtx || processor) return

  try {
    mediaStream = await navigator.mediaDevices.getUserMedia({ audio: true })
    audioCtx = new AudioContext({ sampleRate: 16000 })
    audioSource = audioCtx.createMediaStreamSource(mediaStream)
    processor = audioCtx.createScriptProcessor(4096, 1, 1)

    processor.onaudioprocess = (event) => {
      // Keep sending the buffered audio while stopping. This mirrors the old
      // panel's 700 ms finish window so the last sentence is not truncated.
      if ((status.value !== 'recording' && status.value !== 'stopping') || !ws || ws.readyState !== WebSocket.OPEN) return
      const input = event.inputBuffer.getChannelData(0)
      const pcm = new Int16Array(input.length)
      for (let i = 0; i < input.length; i += 1) {
        const sample = Math.max(-1, Math.min(1, input[i] || 0))
        pcm[i] = sample < 0 ? sample * 0x8000 : sample * 0x7FFF
      }
      const bytes = new Uint8Array(pcm.buffer)
      let binary = ''
      for (let i = 0; i < bytes.length; i += 1) binary += String.fromCharCode(bytes[i] || 0)
      sendWsEvent('input_audio_buffer.append', { audio: btoa(binary) })
    }

    audioSource.connect(processor)
    processor.connect(audioCtx.destination)
  } catch (cause) {
    setError('麦克风启动失败，已回退文字录入：' + errorMessage(cause))
    cleanup()
  }
}

async function start(handler: TranscriptHandler): Promise<boolean> {
  if (status.value !== 'idle') return false
  voiceError.value = ''
  transcriptHandler = handler

  if (!voiceSupported.value) {
    setError('当前浏览器不支持实时语音识别，已回退文字录入。')
    transcriptHandler = null
    return false
  }

  status.value = 'connecting'
  try {
    if (!asrConfig) {
      asrConfig = await fetchAsrConfig()
      if (!asrConfig?.apiKeyConfigured || !asrConfig?.sessionToken) {
        setError('管理员尚未配置语音识别 API Key，已回退文字录入，请联系管理员。')
        cleanup(false)
        return false
      }
    }

    const model = asrConfig.model || 'qwen3-asr-flash-realtime'
    const sessionToken = asrConfig.sessionToken
    if (!sessionToken) {
      setError('语音识别会话令牌不可用，已回退文字录入，请联系管理员。')
      cleanup(false)
      return false
    }
    const scheme = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const proxyUrl = `${scheme}//${window.location.host}/asr-proxy/api-ws/v1/realtime?model=${encodeURIComponent(model)}&token=${encodeURIComponent(sessionToken)}`
    ws = new WebSocket(proxyUrl)

    ws.onopen = () => {
      if (status.value !== 'connecting') return
      sendWsEvent('session.update', {
        session: {
          input_audio_format: 'pcm',
          sample_rate: 16000,
          input_audio_transcription: { language: 'zh' },
          turn_detection: { type: 'server_vad', threshold: 0.0, silence_duration_ms: 800 },
        },
      })
    }

    ws.onmessage = (event) => {
      let data: Record<string, any>
      try {
        data = JSON.parse(event.data as string) as Record<string, any>
      } catch {
        return
      }

      const type = String(data.type || '')
      if (type === 'session.updated') {
        if (status.value !== 'connecting') return
        void startMicrophone().then(() => {
          if (status.value === 'connecting') status.value = 'recording'
        })
        return
      }
      if (type === 'session.finished') {
        commitCurrentItem()
        cleanup(false)
        return
      }
      if (type === 'error') {
        setError('识别错误，已回退文字录入：' + (data.error?.message || '实时语音识别失败'))
        cleanup()
        return
      }

      if (type.startsWith('conversation.item.input_audio_transcription')) {
        const isFinal = type.endsWith('.done') || type.endsWith('.completed') || type.endsWith('.commit')
        const incomingItem = data.item_id || null
        const incomingText = String(data.transcript || data.text || '').trim()
        if (incomingItem && currentItemId && incomingItem !== currentItemId) commitCurrentItem()
        if (incomingItem) currentItemId = incomingItem
        if (incomingText) currentItemText = incomingText
        if (typeof data.confidence === 'number') currentConfidence = data.confidence
        if (isFinal) commitCurrentItem()
        return
      }
      if (type === 'response.done' || type === 'conversation.item.done') commitCurrentItem()
    }

    ws.onerror = () => {
      setError('语音识别连接失败，已回退文字录入，请检查网络或稍后重试。')
      cleanup()
    }

    ws.onclose = () => {
      if (status.value !== 'idle') cleanup()
    }
    return true
  } catch (cause) {
    setError('启动语音识别失败，已回退文字录入：' + errorMessage(cause))
    cleanup()
    return false
  }
}

async function stop() {
  if (status.value === 'idle') return
  if (status.value === 'connecting') {
    cleanup()
    return
  }

  status.value = 'stopping'
  if (!ws || ws.readyState !== WebSocket.OPEN) {
    cleanup()
    return
  }

  // Allow the ScriptProcessor buffer and in-flight websocket packets to reach
  // DashScope before asking the realtime session to finish.
  await new Promise<void>(resolve => {
    finishResolve = resolve
    finishTimer = setTimeout(() => {
      if (!ws || ws.readyState !== WebSocket.OPEN) {
        cleanup()
        return
      }
      sendWsEvent('session.finish')
      finishTimer = setTimeout(() => {
        if (status.value !== 'idle') cleanup()
      }, 3000)
    }, 700)
  })
}

export function useRealtimeAsr() {
  return {
    status,
    voiceRecording,
    voiceSupported,
    voiceError,
    start,
    stop,
  }
}
