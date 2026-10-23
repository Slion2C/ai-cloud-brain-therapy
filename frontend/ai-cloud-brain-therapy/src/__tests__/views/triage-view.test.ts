// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { ref } from 'vue'

const push = vi.fn()
const consultChat = vi.fn()
const confirmTriage = vi.fn()
const reset = vi.fn()
const completed = ref(false)

vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
}))

vi.mock('@/composables/useTriage', async () => {
  const actual = await vi.importActual<typeof import('@/composables/useTriage')>('@/composables/useTriage')
  return {
    ...actual,
    useTriage: () => ({
      messages: ref([]),
      consultChat,
      confirmTriage,
      draftTriageId: ref(null),
      isWaiting: ref(false),
      isCompleted: completed,
      aiStatus: ref('online'),
      reset,
      error: ref(null),
    }),
  }
})

describe('TriageView.vue interactions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    completed.value = false
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('restores the submitted text when streaming fails and the input is still empty', async () => {
    consultChat.mockRejectedValueOnce(new Error('Failed to fetch'))
    const { default: TriageView } = await import('@/views/triage/TriageView.vue')
    const wrapper = mount(TriageView, {
      global: { directives: { animate: {} } },
    })

    const input = wrapper.find('input[aria-label="症状描述"]')
    await input.setValue('咳嗽三天')
    await wrapper.find('button.btn-primary').trigger('click')
    await flushPromises()

    expect(consultChat).toHaveBeenCalledWith('咳嗽三天')
    expect((input.element as HTMLInputElement).value).toBe('咳嗽三天')
  })

  it('does not overwrite newer patient input after a failed stream', async () => {
    let rejectConsult: (error: Error) => void = () => {}
    consultChat.mockImplementationOnce(() => new Promise((_resolve, reject) => { rejectConsult = reject }))
    const { default: TriageView } = await import('@/views/triage/TriageView.vue')
    const wrapper = mount(TriageView, {
      global: { directives: { animate: {} } },
    })

    const input = wrapper.find('input[aria-label="症状描述"]')
    await input.setValue('咳嗽三天')
    await wrapper.find('button.btn-primary').trigger('click')
    await input.setValue('我又补充了胸闷')

    rejectConsult(new Error('Failed to fetch'))
    await flushPromises()

    expect((input.element as HTMLInputElement).value).toBe('我又补充了胸闷')
  })

  it('shows the HTTPS requirement instead of claiming the patient denied permission', async () => {
    vi.stubGlobal('isSecureContext', false)
    const { default: TriageView } = await import('@/views/triage/TriageView.vue')
    const wrapper = mount(TriageView, { global: { directives: { animate: {} } } })
    await wrapper.find('.voice-btn').trigger('click')
    expect(wrapper.find('[role="alert"]').text()).toContain('不会弹出麦克风授权')
    expect(wrapper.find('[role="alert"]').text()).toContain('HTTPS')
    expect(wrapper.text()).not.toContain('麦克风权限未开启')
    wrapper.unmount()
  })

  it('disables duplicate permission requests, inserts recognized text and sends only after an explicit click', async () => {
    vi.stubGlobal('isSecureContext', true)
    let resolvePermission!: (value: unknown) => void
    const getUserMedia = vi.fn(() => new Promise(resolve => { resolvePermission = resolve }))
    const stopTrack = vi.fn()
    const abort = vi.fn()
    let recognition!: {
      onresult?: (event: { resultIndex: number; results: { isFinal: boolean; 0: { transcript: string } }[] }) => void
    }
    vi.stubGlobal('navigator', { mediaDevices: { getUserMedia } })
    vi.stubGlobal('SpeechRecognition', class {
      start = vi.fn()
      stop = vi.fn()
      abort = abort
      constructor() { recognition = this }
      onresult?: (event: { resultIndex: number; results: { isFinal: boolean; 0: { transcript: string } }[] }) => void
    })
    consultChat.mockResolvedValueOnce({})
    const { default: TriageView } = await import('@/views/triage/TriageView.vue')
    const wrapper = mount(TriageView, { global: { directives: { animate: {} } } })
    const input = wrapper.find('input[aria-label="症状描述"]')
    await input.setValue('合成症状')
    await wrapper.find('.voice-btn').trigger('click')
    expect(wrapper.find('.voice-btn').attributes('disabled')).toBeDefined()
    expect(wrapper.find('.voice-btn').attributes('aria-busy')).toBe('true')
    expect(wrapper.find('.voice-status').text()).toContain('正在申请麦克风权限')
    await wrapper.find('.voice-btn').trigger('click')
    expect(getUserMedia).toHaveBeenCalledOnce()

    resolvePermission({ getTracks: () => [{ stop: stopTrack }] })
    await flushPromises()
    recognition.onresult?.({ resultIndex: 0, results: [{ isFinal: true, 0: { transcript: '补充语音' } }] })
    await flushPromises()
    expect((input.element as HTMLInputElement).value).toBe('合成症状，补充语音')
    expect(consultChat).not.toHaveBeenCalled()
    expect(stopTrack).toHaveBeenCalledOnce()

    await wrapper.find('button.btn-primary').trigger('click')
    await flushPromises()
    expect(consultChat).toHaveBeenCalledExactlyOnceWith('合成症状，补充语音')
    expect(abort).toHaveBeenCalledOnce()
    wrapper.unmount()
  })

  it('cancels active recognition when restarting the triage', async () => {
    vi.stubGlobal('isSecureContext', true)
    const abort = vi.fn()
    vi.stubGlobal('navigator', { mediaDevices: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) } })
    vi.stubGlobal('SpeechRecognition', class {
      start = vi.fn()
      stop = vi.fn()
      abort = abort
    })
    const { default: TriageView } = await import('@/views/triage/TriageView.vue')
    const wrapper = mount(TriageView, { global: { directives: { animate: {} } } })
    await wrapper.find('.voice-btn').trigger('click')
    await flushPromises()
    completed.value = true
    await flushPromises()
    await wrapper.find('.chat-completed button').trigger('click')
    expect(abort).toHaveBeenCalledOnce()
    expect(wrapper.find('.voice-btn').attributes('aria-pressed')).toBe('false')
    wrapper.unmount()
  })
})
