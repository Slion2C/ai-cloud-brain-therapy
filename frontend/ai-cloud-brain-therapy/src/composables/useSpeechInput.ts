import { computed, onBeforeUnmount, ref } from 'vue'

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
type VoiceStatus = 'idle' | 'requesting' | 'listening' | 'stopping'

function microphoneError(cause: unknown): string {
  const name = cause && typeof cause === 'object' && 'name' in cause ? String(cause.name) : ''
  const messages: Record<string, string> = {
    NotAllowedError: '浏览器或系统已阻止麦克风访问。请检查地址栏的网站麦克风权限及系统隐私设置，再重试。',
    SecurityError: '当前页面的安全策略禁止使用麦克风，请在独立的 HTTPS 页面中打开后重试。',
    NotFoundError: '未检测到可用麦克风，请连接设备后重试。',
    NotReadableError: '麦克风无法读取，可能被其他应用占用，请关闭其他录音应用后重试。',
    AbortError: '麦克风启动被中断，请稍后重试。',
  }
  return messages[name] || '麦克风暂时无法启动，请检查设备后重试，或使用文字输入。'
}

export function useSpeechInput(onTranscript: (text: string) => void) {
  const status = ref<VoiceStatus>('idle')
  const voiceError = ref('')
  const isListening = computed(() => status.value === 'listening' || status.value === 'stopping')
  const isRequestingMicrophone = computed(() => status.value === 'requesting')
  let recognition: SpeechRecognitionLike | null = null
  let generation = 0
  let disposed = false

  function detach(current: SpeechRecognitionLike) {
    current.onresult = null
    current.onerror = null
    current.onend = null
  }

  function cancelVoiceInput(clearError = true) {
    generation += 1
    const current = recognition
    recognition = null
    status.value = 'idle'
    if (clearError) voiceError.value = ''
    if (current) {
      detach(current)
      try {
        if (current.abort) current.abort()
        else current.stop()
      } catch {
        // Recognition may already have ended. Its callbacks are detached above.
      }
    }
  }

  async function toggleVoiceInput() {
    if (disposed || status.value === 'requesting' || status.value === 'stopping') return
    if (status.value === 'listening') {
      status.value = 'stopping'
      try {
        // Keep final recognition results when the user explicitly stops recording.
        recognition?.stop()
      } catch {
        cancelVoiceInput()
      }
      return
    }
    voiceError.value = ''
    if (!window.isSecureContext) {
      voiceError.value = '当前页面使用 HTTP 等非安全连接，浏览器不会弹出麦克风授权。请通过 HTTPS 地址打开后使用语音输入，或继续使用文字输入。'
      return
    }
    const speechWindow = window as Window & {
      SpeechRecognition?: SpeechRecognitionFactory
      webkitSpeechRecognition?: SpeechRecognitionFactory
    }
    const Factory = speechWindow.SpeechRecognition || speechWindow.webkitSpeechRecognition
    if (!Factory || !navigator.mediaDevices?.getUserMedia) {
      voiceError.value = '当前浏览器不支持语音输入，请使用支持语音识别的浏览器，或继续使用文字输入。'
      return
    }

    status.value = 'requesting'
    const attempt = ++generation
    try {
      // Request permission only after a user gesture, and release the preflight
      // stream immediately; SpeechRecognition manages its own audio capture.
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      stream.getTracks().forEach(track => track.stop())
    } catch (cause) {
      if (attempt === generation && !disposed) {
        voiceError.value = microphoneError(cause)
        status.value = 'idle'
      }
      return
    }
    if (attempt !== generation || disposed) return

    try {
      const current = new Factory()
      recognition = current
      current.lang = 'zh-CN'
      current.continuous = false
      current.interimResults = false
      current.onresult = event => {
        if (recognition !== current || attempt !== generation || disposed) return
        const transcripts: string[] = []
        for (let index = event.resultIndex; index < event.results.length; index += 1) {
          const result = event.results[index]
          if (result?.isFinal) transcripts.push(result[0].transcript)
        }
        const text = transcripts.join('').trim()
        if (text) onTranscript(text)
      }
      current.onerror = event => {
        if (recognition !== current) return
        const messages: Record<string, string> = {
          'not-allowed': '浏览器或系统已阻止语音输入。请检查网站麦克风权限、系统隐私设置及浏览器语音服务设置。',
          'service-not-allowed': '浏览器的语音识别服务不可用或被禁用，请更换浏览器或使用文字输入。',
          'audio-capture': '语音识别无法读取麦克风，请检查设备连接及其他应用的占用情况。',
          'no-speech': '没有听到语音，请靠近麦克风再试一次。',
          'network': '无法连接浏览器的语音识别服务，请检查网络后重试，或使用文字输入。',
          'language-not-supported': '当前语音识别服务不支持中文，请更换浏览器或使用文字输入。',
          'aborted': '语音输入已中断，请点击麦克风重试。',
        }
        voiceError.value = messages[event.error] || '语音输入失败，请重试或使用文字输入。'
        cancelVoiceInput(false)
      }
      current.onend = () => {
        if (recognition !== current) return
        detach(current)
        recognition = null
        status.value = 'idle'
      }
      status.value = 'listening'
      current.start()
    } catch {
      voiceError.value = '浏览器语音识别暂时无法启动，请稍后重试或使用文字输入。'
      cancelVoiceInput(false)
    }
  }

  onBeforeUnmount(() => {
    disposed = true
    cancelVoiceInput()
  })

  return { isListening, isRequestingMicrophone, voiceError, toggleVoiceInput, cancelVoiceInput }
}
