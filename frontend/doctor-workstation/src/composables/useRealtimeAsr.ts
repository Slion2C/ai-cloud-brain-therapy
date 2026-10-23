import { computed, ref } from 'vue'
import { fetchAsrConfig } from '@/api/client'
import type { AsrConfigResponse } from '@/types'

export interface AsrTranscript {
  text: string
  confidence?: number
}

export type AsrStatus = 'idle' | 'connecting' | 'recording' | 'stopping'

type TranscriptHandler = (transcript: AsrTranscript) => void

/**
 * Browser speech recognition is deliberately kept as a small, local fallback.
 * DashScope remains the preferred path, but a doctor should still be able to
 * dictate a draft when the optional realtime ASR service has not been
 * configured on the server.
 */
interface SpeechRecognitionResultLike {
  isFinal: boolean
  [index: number]: { transcript: string }
}

interface SpeechRecognitionEventLike {
  resultIndex: number
  results: { length: number; [index: number]: SpeechRecognitionResultLike }
}

interface SpeechRecognitionLike {
  lang: string
  continuous: boolean
  interimResults: boolean
  start: () => void
  stop: () => void
  abort?: () => void
  onresult: ((event: SpeechRecognitionEventLike) => void) | null
  onerror: ((event: { error: string }) => void) | null
  onend: (() => void) | null
}

type SpeechRecognitionFactory = new () => SpeechRecognitionLike

// This is the realtime protocol used by the legacy consultation panel,
// extracted for the outpatient copilot so both entry points use the same
// DashScope proxy, PCM format, VAD settings, and finish window.
const status = ref<AsrStatus>('idle')
const voiceError = ref('')
const voiceRecording = computed(() => status.value !== 'idle')
const voiceSupported = computed(() => (
  nativeVoiceSupported()
  || (
    typeof navigator !== 'undefined'
    && !!navigator.mediaDevices?.getUserMedia
    && typeof WebSocket !== 'undefined'
    && typeof AudioContext !== 'undefined'
  )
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
let nativeRecognition: SpeechRecognitionLike | null = null
let nativeGeneration = 0
let nativeStopTimer: ReturnType<typeof setTimeout> | null = null
let nativeStopResolve: (() => void) | null = null

function speechRecognitionFactory(): SpeechRecognitionFactory | null {
  if (typeof window === 'undefined') return null
  const speechWindow = window as Window & {
    SpeechRecognition?: SpeechRecognitionFactory
    webkitSpeechRecognition?: SpeechRecognitionFactory
  }
  return speechWindow.SpeechRecognition || speechWindow.webkitSpeechRecognition || null
}

function nativeVoiceSupported(): boolean {
  return !!speechRecognitionFactory()
    && typeof navigator !== 'undefined'
    && !!navigator.mediaDevices?.getUserMedia
}

function microphoneError(cause: unknown): string {
  const name = cause && typeof cause === 'object' && 'name' in cause
    ? String(cause.name)
    : ''
  const messages: Record<string, string> = {
    NotAllowedError: '浏览器或系统已阻止麦克风访问。请检查地址栏的网站麦克风权限及系统隐私设置，再重试。',
    SecurityError: '当前页面的安全策略禁止使用麦克风，请通过 HTTPS 地址打开后重试。',
    NotFoundError: '未检测到可用麦克风，请连接设备后重试。',
    NotReadableError: '麦克风无法读取，可能被其他应用占用，请关闭其他录音应用后重试。',
    AbortError: '麦克风启动被中断，请稍后重试。',
  }
  return messages[name] || '麦克风暂时无法启动，请检查设备后重试，或使用文字输入。'
}

function detachNativeRecognition(current: SpeechRecognitionLike) {
  current.onresult = null
  current.onerror = null
  current.onend = null
}

function clearNativeStopTimer() {
  if (nativeStopTimer) {
    clearTimeout(nativeStopTimer)
    nativeStopTimer = null
  }
}

function cleanupNativeRecognition(abort = true) {
  clearNativeStopTimer()
  const current = nativeRecognition
  nativeRecognition = null
  nativeGeneration += 1
  if (current) {
    detachNativeRecognition(current)
    if (abort) {
      try {
        if (current.abort) current.abort()
        else current.stop()
      } catch {
        // Recognition may already have ended.
      }
    }
  }
  nativeStopResolve?.()
  nativeStopResolve = null
}

async function startNativeRecognition(handler: TranscriptHandler): Promise<boolean> {
  const Factory = speechRecognitionFactory()
  if (!Factory || typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
    setError('当前浏览器不支持语音输入，已回退文字录入。')
    transcriptHandler = null
    cleanup(false)
    return false
  }

  // getUserMedia is called from the button gesture to make the permission
  // prompt explicit. SpeechRecognition owns the actual audio stream.
  if (typeof window !== 'undefined' && window.isSecureContext === false) {
    setError('当前页面使用 HTTP 等非安全连接，浏览器不会弹出麦克风授权。请通过 HTTPS 地址打开后使用语音输入，或继续使用文字输入。')
    transcriptHandler = null
    cleanup(false)
    return false
  }

  status.value = 'connecting'
  const attempt = ++nativeGeneration
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    stream.getTracks().forEach(track => track.stop())
  } catch (cause) {
    if (attempt === nativeGeneration) {
      setError(microphoneError(cause))
      transcriptHandler = null
      cleanup(false)
    }
    return false
  }
  if (attempt !== nativeGeneration) return false

  try {
    const current = new Factory()
    nativeRecognition = current
    current.lang = 'zh-CN'
    current.continuous = true
    current.interimResults = false
    current.onresult = event => {
      if (nativeRecognition !== current || attempt !== nativeGeneration) return
      const transcripts: string[] = []
      for (let index = event.resultIndex; index < event.results.length; index += 1) {
        const result = event.results[index]
        if (result?.isFinal) transcripts.push(result[0]?.transcript || '')
      }
      const text = transcripts.join('').trim()
      if (text && transcriptHandler) transcriptHandler({ text })
    }
    current.onerror = event => {
      if (nativeRecognition !== current || attempt !== nativeGeneration) return
      const messages: Record<string, string> = {
        'not-allowed': '浏览器或系统已阻止语音输入。请检查网站麦克风权限及系统隐私设置。',
        'service-not-allowed': '浏览器的语音识别服务不可用，请更换浏览器或使用文字输入。',
        'audio-capture': '语音识别无法读取麦克风，请检查设备连接及其他应用的占用情况。',
        'no-speech': '没有听到语音，请靠近麦克风再试一次。',
        'network': '无法连接浏览器的语音识别服务，请检查网络后重试。',
        'language-not-supported': '当前语音识别服务不支持中文，请更换浏览器或使用文字输入。',
        'aborted': '语音输入已中断，请点击麦克风重试。',
      }
      setError(messages[event.error] || '语音输入失败，请重试或使用文字输入。')
      cleanupNativeRecognition(false)
      status.value = 'idle'
      transcriptHandler = null
    }
    current.onend = () => {
      if (nativeRecognition !== current || attempt !== nativeGeneration) return
      cleanupNativeRecognition(false)
      status.value = 'idle'
      transcriptHandler = null
    }
    status.value = 'recording'
    current.start()
    return true
  } catch (cause) {
    setError('浏览器语音识别暂时无法启动，请稍后重试或使用文字输入：' + errorMessage(cause))
    cleanupNativeRecognition(false)
    status.value = 'idle'
    transcriptHandler = null
    return false
  }
}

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
  cleanupNativeRecognition()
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
    }
    if (!asrConfig?.apiKeyConfigured) {
      // DashScope is optional for the doctor workstation. If the browser can
      // provide speech recognition, request permission and continue locally.
      if (nativeVoiceSupported()) {
        asrConfig = null
        return await startNativeRecognition(handler)
      }
      setError('管理员尚未配置语音识别 API Key，已回退文字录入，请联系管理员。')
      asrConfig = null
      cleanup(false)
      return false
    }

    const model = asrConfig.model || 'qwen3-asr-flash-realtime'
    const sessionToken = asrConfig.sessionToken
    if (!sessionToken) {
      if (nativeVoiceSupported()) {
        asrConfig = null
        return await startNativeRecognition(handler)
      }
      setError('实时语音会话服务尚未启用，已回退文字录入，请联系管理员。')
      asrConfig = null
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
    // A temporary config endpoint failure should not make the local/demo
    // workflow unusable when the browser has its own speech recognizer.
    if (nativeVoiceSupported()) {
      asrConfig = null
      return await startNativeRecognition(handler)
    }
    setError('启动语音识别失败，已回退文字录入：' + errorMessage(cause))
    cleanup()
    return false
  }
}

async function stop() {
  if (status.value === 'idle') return

  // Native browser recognition has no websocket finish event. Keep the event
  // handlers attached briefly so the final result delivered by stop() is not
  // discarded, then resolve even if a browser never emits `onend`.
  if (nativeRecognition) {
    status.value = 'stopping'
    const current = nativeRecognition
    await new Promise<void>(resolve => {
      nativeStopResolve = resolve
      try {
        current.stop()
      } catch {
        cleanupNativeRecognition(false)
        status.value = 'idle'
        transcriptHandler = null
        resolve()
        return
      }
      nativeStopTimer = setTimeout(() => {
        if (nativeRecognition === current) {
          cleanupNativeRecognition(false)
          status.value = 'idle'
          transcriptHandler = null
        }
        resolve()
      }, 1500)
    })
    return
  }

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
