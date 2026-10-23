import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import ProfileView from '@/views/profile/ProfileView.vue'

const actions = vi.hoisted(() => ({
  getPatientInfo: vi.fn(), updatePatientInfo: vi.fn(), sendCaptcha: vi.fn(), logout: vi.fn(),
  push: vi.fn(),
}))
const store = vi.hoisted(() => ({ currentUser: null, setUser: vi.fn() }))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => actions }))
vi.mock('@/stores/useAppStore', () => ({ useAppStore: () => store }))
vi.mock('vue-router', () => ({
  useRouter: () => ({ push: actions.push }),
  useRoute: () => ({ query: { onboarding: '1', redirect: '/triage' } }),
}))

describe('patient phone onboarding profile', () => {
  let wrapper: ReturnType<typeof mount>
  beforeEach(async () => {
    vi.clearAllMocks()
    actions.getPatientInfo.mockResolvedValue({ id: 2, username: 'p_opaque', name: '', phone: '13800138000', profileCompleted: false })
    actions.updatePatientInfo.mockImplementation(async (value) => ({ id: 2, username: 'p_opaque', ...value, profileCompleted: true }))
    wrapper = mount(ProfileView, { global: { stubs: {
      RouterLink: defineComponent({ template: '<a><slot /></a>' }),
    } } })
    await flushPromises()
  })
  afterEach(() => wrapper.unmount())

  it('locks the verified phone and requires both consent choices before completion', async () => {
    const phone = wrapper.get('input[type="tel"]')
    expect(phone.attributes('readonly')).toBeDefined()
    await wrapper.get('input[placeholder="请输入真实姓名"]').setValue('测试患者')
    await wrapper.get('.profile-consents input').setValue(true)
    await wrapper.get('form.profile-form').trigger('submit')
    await flushPromises()
    expect(actions.updatePatientInfo).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请单独同意敏感个人信息处理')
    await wrapper.findAll('.profile-consents input')[1].setValue(true)
    await wrapper.get('form.profile-form').trigger('submit')
    await flushPromises()
    expect(actions.updatePatientInfo).toHaveBeenCalledWith(expect.objectContaining({
      name: '测试患者', phone: '13800138000', privacyConsent: true, sensitiveDataConsent: true,
    }))
    expect(actions.push).toHaveBeenCalledWith('/triage')
  })

  it('shows the credential setup entry after completion and hides the generated internal username', async () => {
    wrapper.unmount()
    const generated = 'p_0123456789abcdef0123456789abcdef'
    actions.getPatientInfo.mockResolvedValue({ id: 2, username: generated, name: '测试患者', phone: '13800138000', profileCompleted: true })
    wrapper = mount(ProfileView, { global: { stubs: { RouterLink: defineComponent({ template: '<a><slot /></a>' }) } } })
    await flushPromises()
    expect(wrapper.text()).toContain('设置账号密码')
    expect(wrapper.text()).toContain('手机号登录 · 已绑定')
    expect(wrapper.text()).not.toContain(generated)
    expect(wrapper.find('a[to="/profile/account-security"]').exists()).toBe(true)
  })

  it('keeps credential setup behind profile completion during onboarding', () => {
    expect(wrapper.find('a[to="/profile/account-security"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('完善患者信息后')
  })
})
