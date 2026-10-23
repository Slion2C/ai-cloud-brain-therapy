import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const state = vi.hoisted(() => ({
  route: { query: {} as Record<string, string> },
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

  it('uses the first invite when the query parameter is repeated', async () => {
    state.route.query = { invite: [' DH2EB-7NDNR ', 'IGNORED'] as unknown as string }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()

    expect(w.find('#sr-code').element).toHaveProperty('value', 'DH2EB-7NDNR')
  })

  it('submits the invite code together with the anonymous login credentials', async () => {
    state.route.query = { invite: 'DEMO1TRAIN' }
    state.studentRegister.mockResolvedValue({ username: 'team-blue' })
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await flushPromises()
    await w.find('#sr-user').setValue('team-blue')
    await w.find('#sr-pwd').setValue('secret1')
    await w.find('#sr-pwd2').setValue('secret1')
    await w.find('form').trigger('submit')
    await flushPromises()

    expect(state.studentRegister).toHaveBeenCalledWith({ username: 'team-blue', password: 'secret1', inviteCode: 'DEMO1TRAIN' })
    expect(w.find('.success').text()).toContain('team-blue')
  })

  it('keeps Chinese names in the display-name field and rejects them as login accounts', async () => {
    state.route.query = { invite: 'DEMO1TRAIN' }
    const w = mount(StudentRegisterView, {
      global: { stubs: { RouterLink: { template: '<a><slot /></a>' } } },
    })
    await w.find('#sr-user').setValue('影像学习者')
    await w.find('#sr-pwd').setValue('secret1')
    await w.find('#sr-pwd2').setValue('secret1')
    await w.find('form').trigger('submit')

    expect(state.studentRegister).not.toHaveBeenCalled()
    expect(w.find('.error').text()).toContain('以英文字母开头')
  })
})
