import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const state = vi.hoisted(() => ({
  route: { query: {} as Record<string, string | string[]>, params: {} as Record<string, string> },
  studentRegister: vi.fn(),
}))

vi.mock('vue-router', () => ({
  useRoute: () => state.route,
}))
vi.mock('@/composables/useTraining', () => ({
  studentRegister: state.studentRegister,
}))

import StudentRegisterView from '@/views/StudentRegisterView.vue'

describe('StudentRegisterView invite links', () => {
  beforeEach(() => {
    state.route.query = {}
    state.route.params = {}
    state.studentRegister.mockReset()
  })

  it('prefills the invite code from the registration link query', async () => {
    state.route.query = { invite: ' DEMO1-TRAIN ' }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()

    expect(w.find('#sr-code').element).toHaveProperty('value', 'DEMO1-TRAIN')
    expect(w.find('#sr-code').attributes('disabled')).toBeUndefined()
  })

  it('prefills the invite code from the path when the query is missing', async () => {
    state.route.params = { invite: 'DH2EB-7NDNR' }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()
    expect(w.find('#sr-code').element).toHaveProperty('value', 'DH2EB-7NDNR')
  })

  it('uses the first invite when the query parameter is repeated', async () => {
    state.route.query = { invite: [' DH2EB-7NDNR ', 'IGNORED'] as unknown as string }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()

    expect(w.find('#sr-code').element).toHaveProperty('value', 'DH2EB-7NDNR')
  })

  it('submits the invite code together with the student number', async () => {
    state.route.query = { invite: 'DEMO1TRAIN' }
    state.studentRegister.mockResolvedValue({ username: '2023010101' })
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()
    await w.find('#sr-user').setValue('2023010101')
    await w.find('#sr-pwd').setValue('secret1')
    await w.find('#sr-pwd2').setValue('secret1')
    await w.find('form').trigger('submit')
    await flushPromises()

    expect(state.studentRegister).toHaveBeenCalledWith({ username: '2023010101', password: 'secret1', inviteCode: 'DEMO1TRAIN' })
    expect(w.find('.success').text()).toContain('2023010101')
  })

  it('ignores a registration link that captured a click instead of an invite code', async () => {
    state.route.query = { invite: '[object PointerEvent]' }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()
    expect(w.find('#sr-code').element).toHaveProperty('value', '')
  })

  it('rejects a name in place of a student number', async () => {
    state.route.query = { invite: 'DEMO1TRAIN' }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await w.find('#sr-user').setValue('影像学习者')
    await w.find('#sr-pwd').setValue('secret1')
    await w.find('#sr-pwd2').setValue('secret1')
    await w.find('form').trigger('submit')

    expect(state.studentRegister).not.toHaveBeenCalled()
    expect(w.find('.error').text()).toContain('学号')
  })
})
