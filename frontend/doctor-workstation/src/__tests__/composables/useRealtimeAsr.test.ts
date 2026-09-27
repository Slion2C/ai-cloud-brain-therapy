import { describe, expect, it, beforeEach, afterEach, vi } from 'vitest'

const sockets: MockSocket[] = []
const getUserMedia = vi.fn()

class MockSocket {
  static readonly OPEN = 1
  static readonly CONNECTING = 0
  readonly url: string
  readyState = MockSocket.CONNECTING
  sent: string[] = []
  onopen: (() => void) | null = null
  onmessage: ((event: { data: string }) => void) | null = null
  onerror: (() => void) | null = null
  onclose: (() => void) | null = null

  constructor(url: string) {
    this.url = url
    sockets.push(this)
  }

  send(payload: string) { this.sent.push(payload) }
  close() {
    this.readyState = 3
    this.onclose?.()
  }
  open() {
    this.readyState = MockSocket.OPEN
    this.onopen?.()
  }
  message(payload: Record<string, unknown>) { this.onmessage?.({ data: JSON.stringify(payload) }) }
}

class MockAudioContext {
  destination = {}
  async close() {}
  createMediaStreamSource() {
    return { connect: vi.fn(), disconnect: vi.fn() }
  }
  createScriptProcessor() {
    return { connect: vi.fn(), disconnect: vi.fn(), onaudioprocess: null }
  }
}

vi.mock('@/api/client', () => ({ fetchAsrConfig: vi.fn() }))

describe('useRealtimeAsr', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    vi.resetModules()
    vi.clearAllMocks()
    sockets.splice(0)
    getUserMedia.mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] })
    Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: { getUserMedia } })
    vi.stubGlobal('WebSocket', MockSocket)
    vi.stubGlobal('AudioContext', MockAudioContext)
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('connects through the legacy DashScope proxy and emits final transcript segments', async () => {
    const api = await import('@/api/client')
    vi.mocked(api.fetchAsrConfig).mockResolvedValue({
      baseUrl: 'dashscope.aliyuncs.com',
      model: 'qwen3-asr-flash-realtime',
      apiKeyConfigured: true,
      sessionToken: 'test-token',
    })
    const { useRealtimeAsr } = await import('@/composables/useRealtimeAsr')
    const asr = useRealtimeAsr()
    const onTranscript = vi.fn()

    await expect(asr.start(onTranscript)).resolves.toBe(true)
    const socket = sockets[0]
    expect(socket?.url).toContain('/asr-proxy/api-ws/v1/realtime?model=qwen3-asr-flash-realtime&token=test-token')
    socket?.open()
    socket?.message({ type: 'session.updated' })
    await Promise.resolve()
    await Promise.resolve()
    expect(asr.status.value).toBe('recording')
    expect(JSON.parse(socket?.sent[0] || '{}').type).toBe('session.update')

    socket?.message({ type: 'conversation.item.input_audio_transcription.text', item_id: 'item-1', text: '患者有头痛' })
    socket?.message({ type: 'conversation.item.input_audio_transcription.done', item_id: 'item-1', text: '患者有头痛' })
    expect(onTranscript).toHaveBeenCalledWith({ text: '患者有头痛', confidence: undefined })

    const stopPromise = asr.stop()
    await vi.advanceTimersByTimeAsync(700)
    const lastSent = socket ? socket.sent[socket.sent.length - 1] : undefined
    expect(JSON.parse(lastSent || '{}').type).toBe('session.finish')
    socket?.message({ type: 'session.finished' })
    await stopPromise
    expect(asr.status.value).toBe('idle')
  })

  it('keeps the text fallback when the backend has no ASR key', async () => {
    const api = await import('@/api/client')
    vi.mocked(api.fetchAsrConfig).mockResolvedValue({ baseUrl: 'dashscope.aliyuncs.com', model: '', apiKeyConfigured: false })
    const { useRealtimeAsr } = await import('@/composables/useRealtimeAsr')
    const asr = useRealtimeAsr()

    await expect(asr.start(vi.fn())).resolves.toBe(false)
    expect(asr.voiceRecording.value).toBe(false)
    expect(asr.voiceError.value).toContain('API Key')
  })
})
