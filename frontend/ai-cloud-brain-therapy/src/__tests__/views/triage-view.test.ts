// @vitest-environment happy-dom
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { ref } from 'vue'

const push = vi.fn()
const consultChat = vi.fn()
const confirmTriage = vi.fn()
const reset = vi.fn()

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
      isCompleted: ref(false),
      aiStatus: ref('online'),
      reset,
      error: ref(null),
    }),
  }
})

describe('TriageView.vue interactions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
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
})
