import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import { useSpeechInput } from '@/composables/useSpeechInput'

const getUserMedia = vi.fn()
const stopTrack = vi.fn()
const startRecognition = vi.fn()
const stopRecognition = vi.fn()
const abortRecognition = vi.fn()

class FakeRecognition {
  static instances: FakeRecognition[] = []
  lang = ''
  continuous = false
  interimResults = false
  start = startRecognition
  stop = stopRecognition
  abort = abortRecognition
  onresult: ((event: { resultIndex: number; results: { isFinal: boolean; 0: { transcript: string } }[] }) => void) | null = null
  onerror: ((event: { error: string }) => void) | null = null
  onend: (() => void) | null = null
  constructor() { FakeRecognition.instances.push(this) }
}

const wrappers: ReturnType<typeof mount>[] = []
function createVoice() {
  let voice!: ReturnType<typeof useSpeechInput>
  const transcript = vi.fn()
  const wrapper = mount(defineComponent({
    setup() {
      voice = useSpeechInput(transcript)
      return () => null
    },
  }))
  wrappers.push(wrapper)
  return { voice, transcript, wrapper }
}

describe('useSpeechInput', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    FakeRecognition.instances = []
    vi.stubGlobal('isSecureContext', true)
    vi.stubGlobal('SpeechRecognition', FakeRecognition)
    vi.stubGlobal('webkitSpeechRecognition', undefined)
    vi.stubGlobal('navigator', { mediaDevices: { getUserMedia } })
    getUserMedia.mockResolvedValue({ getTracks: () => [{ stop: stopTrack }] })
  })

  afterEach(() => {
    wrappers.splice(0).forEach(wrapper => wrapper.unmount())
    vi.unstubAllGlobals()
  })

  it('explains insecure HTTP without attempting a permission request or recognition', async () => {
    vi.stubGlobal('isSecureContext', false)
    const { voice } = createVoice()
    await voice.toggleVoiceInput()
    expect(voice.voiceError.value).toContain('不会弹出麦克风授权')
    expect(voice.voiceError.value).toContain('HTTPS')
    expect(voice.voiceError.value).not.toContain('权限未开启')
    expect(getUserMedia).not.toHaveBeenCalled()
    expect(startRecognition).not.toHaveBeenCalled()
  })

  it('only requests audio after a user action and releases the permission stream before recognition', async () => {
    const { voice, transcript } = createVoice()
    expect(getUserMedia).not.toHaveBeenCalled()
    await voice.toggleVoiceInput()
    expect(getUserMedia).toHaveBeenCalledWith({ audio: true })
    expect(stopTrack).toHaveBeenCalledOnce()
    expect(stopTrack.mock.invocationCallOrder[0]).toBeLessThan(startRecognition.mock.invocationCallOrder[0])
    expect(startRecognition).toHaveBeenCalledOnce()
    expect(voice.isListening.value).toBe(true)
    expect(transcript).not.toHaveBeenCalled()

    FakeRecognition.instances[0].onresult?.({
      resultIndex: 0,
      results: [{ isFinal: false, 0: { transcript: '尚未完成' } }, { isFinal: true, 0: { transcript: '合成症状描述' } }],
    })
    expect(transcript).toHaveBeenCalledExactlyOnceWith('合成症状描述')
  })

  it('does not issue duplicate requests while microphone permission is pending', async () => {
    let resolvePermission!: (value: unknown) => void
    getUserMedia.mockReturnValue(new Promise(resolve => { resolvePermission = resolve }))
    const { voice } = createVoice()
    const first = voice.toggleVoiceInput()
    expect(voice.isRequestingMicrophone.value).toBe(true)
    await voice.toggleVoiceInput()
    expect(getUserMedia).toHaveBeenCalledOnce()
    resolvePermission({ getTracks: () => [{ stop: stopTrack }] })
    await first
    expect(voice.isRequestingMicrophone.value).toBe(false)
    expect(startRecognition).toHaveBeenCalledOnce()
  })

  it.each([
    ['NotAllowedError', '浏览器或系统已阻止麦克风访问'],
    ['SecurityError', '安全策略'],
    ['NotFoundError', '未检测到可用麦克风'],
    ['NotReadableError', '其他应用占用'],
    ['AbortError', '启动被中断'],
  ])('describes %s without starting recognition', async (name, message) => {
    getUserMedia.mockRejectedValueOnce(new DOMException('Synthetic device error', name))
    const { voice } = createVoice()
    await voice.toggleVoiceInput()
    expect(voice.voiceError.value).toContain(message)
    expect(voice.isRequestingMicrophone.value).toBe(false)
    expect(voice.isListening.value).toBe(false)
    expect(startRecognition).not.toHaveBeenCalled()
  })

  it.each([
    ['network', '无法连接浏览器的语音识别服务'],
    ['service-not-allowed', '语音识别服务不可用或被禁用'],
    ['language-not-supported', '不支持中文'],
  ])('distinguishes recognition error %s from microphone permission', async (error, message) => {
    const { voice } = createVoice()
    await voice.toggleVoiceInput()
    FakeRecognition.instances[0].onerror?.({ error })
    expect(voice.voiceError.value).toContain(message)
    expect(voice.voiceError.value).not.toContain('权限未开启')
    expect(voice.isListening.value).toBe(false)
    expect(abortRecognition).toHaveBeenCalledOnce()
  })

  it.each(['SpeechRecognition', 'mediaDevices'])('reports missing %s support without requesting the microphone', async missing => {
    if (missing === 'SpeechRecognition') vi.stubGlobal('SpeechRecognition', undefined)
    else vi.stubGlobal('navigator', {})
    const { voice } = createVoice()
    await voice.toggleVoiceInput()
    expect(voice.voiceError.value).toContain('当前浏览器不支持语音输入')
    expect(getUserMedia).not.toHaveBeenCalled()
  })

  it.each(['unmount', 'cancel'])('releases a late permission stream after %s without starting recognition', async action => {
    let resolvePermission!: (value: unknown) => void
    getUserMedia.mockReturnValue(new Promise(resolve => { resolvePermission = resolve }))
    const { voice, wrapper } = createVoice()
    const pending = voice.toggleVoiceInput()
    if (action === 'unmount') wrapper.unmount()
    else voice.cancelVoiceInput()
    resolvePermission({ getTracks: () => [{ stop: stopTrack }] })
    await pending
    expect(stopTrack).toHaveBeenCalledOnce()
    expect(startRecognition).not.toHaveBeenCalled()
    expect(voice.isListening.value).toBe(false)
  })

  it('aborts and ignores late transcripts after cancellation', async () => {
    const { voice, transcript } = createVoice()
    await voice.toggleVoiceInput()
    const current = FakeRecognition.instances[0]
    const queuedResult = current.onresult
    voice.cancelVoiceInput()
    queuedResult?.({ resultIndex: 0, results: [{ isFinal: true, 0: { transcript: '过期结果' } }] })
    expect(abortRecognition).toHaveBeenCalledOnce()
    expect(current.onresult).toBeNull()
    expect(transcript).not.toHaveBeenCalled()
    expect(voice.isListening.value).toBe(false)
  })

  it('keeps the final transcript when the user stops recording explicitly', async () => {
    const { voice, transcript } = createVoice()
    await voice.toggleVoiceInput()
    await voice.toggleVoiceInput()
    await voice.toggleVoiceInput()
    expect(stopRecognition).toHaveBeenCalledOnce()
    const current = FakeRecognition.instances[0]
    current.onresult?.({ resultIndex: 0, results: [{ isFinal: true, 0: { transcript: '完整语音内容' } }] })
    current.onend?.()
    expect(transcript).toHaveBeenCalledWith('完整语音内容')
    expect(voice.isListening.value).toBe(false)
  })

  it('cleans up when recognition startup throws', async () => {
    startRecognition.mockImplementationOnce(() => { throw new Error('Synthetic start error') })
    const { voice } = createVoice()
    await voice.toggleVoiceInput()
    expect(voice.voiceError.value).toContain('语音识别暂时无法启动')
    expect(voice.isListening.value).toBe(false)
    expect(abortRecognition).toHaveBeenCalledOnce()
  })
})
