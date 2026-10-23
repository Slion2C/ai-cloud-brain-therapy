import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { ref } from 'vue'
import LandingView from '@/views/LandingView.vue'

const actions = vi.hoisted(() => ({ requestCaptcha: vi.fn(), loginPatient: vi.fn() }))
vi.mock('@/composables/useLandingAuth', () => ({ useLandingAuth: () => ({
  loading: ref(false), error: ref(''), ...actions, isLoggedIn: () => false,
}) }))
vi.mock('@/composables/useReveal', () => ({ useReveal: vi.fn() }))

describe('Landing patient SMS flow', () => {
  let wrapper: ReturnType<typeof mount>
  beforeEach(() => {
    vi.clearAllMocks()
    actions.requestCaptcha.mockResolvedValue({ captchaToken: 'original-token' })
    actions.loginPatient.mockRejectedValue(new Error('test-login-stop'))
    wrapper = mount(LandingView, { global: { stubs: {
      TheNav: true, HeroSection: true, JourneySection: true, TrainingPreviewSection: true,
      CapabilitiesSection: true, CtaSection: true, TheFooter: true,
    } } })
  })
  afterEach(() => wrapper.unmount())

  async function openPhone() {
    await wrapper.get('button[aria-controls="patient-login"]').trigger('click')
    await wrapper.get('#patient-login [role="tab"]:nth-child(2)').trigger('click')
    await wrapper.get('#patient-phone').setValue('13800138000')
    await wrapper.get('#patient-captcha').setValue('654321')
  }

  it('keeps the original token and never resends on first phone login', async () => {
    await openPhone()
    await wrapper.get('.captcha-btn').trigger('click')
    await flushPromises()
    await wrapper.get('.remember-field input[type="checkbox"]').setValue(true)
    await wrapper.get('#patient-login form').trigger('submit')
    await flushPromises()
    expect(actions.requestCaptcha).toHaveBeenCalledTimes(1)
    expect(actions.loginPatient).toHaveBeenCalledWith(expect.objectContaining({
      loginMode: 'PHONE_CODE', username: '13800138000', password: '',
      captchaToken: 'original-token', captchaCode: '654321',
    }))
  })

  it('requires an intentional send for a missing or changed phone token', async () => {
    await openPhone()
    await wrapper.get('#patient-login form').trigger('submit')
    await flushPromises()
    expect(actions.requestCaptcha).not.toHaveBeenCalled()
    expect(actions.loginPatient).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请先为当前手机号获取验证码')
    await wrapper.get('.captcha-btn').trigger('click')
    await flushPromises()
    await wrapper.get('#patient-phone').setValue('13900139000')
    await wrapper.get('#patient-login form').trigger('submit')
    await flushPromises()
    expect(actions.requestCaptcha).toHaveBeenCalledTimes(1)
    expect(actions.loginPatient).not.toHaveBeenCalled()
  })

  it('password login does not include a previous phone token', async () => {
    await openPhone()
    await wrapper.get('.captcha-btn').trigger('click')
    await flushPromises()
    await wrapper.get('#patient-login [role="tab"]:nth-child(1)').trigger('click')
    await wrapper.get('#patient-username').setValue('patient001')
    await wrapper.get('#patient-password').setValue('my-password')
    await wrapper.get('#patient-login form').trigger('submit')
    await flushPromises()
    expect(actions.loginPatient).toHaveBeenCalledWith(expect.objectContaining({
      loginMode: 'PASSWORD', password: 'my-password', captchaCode: '', captchaToken: '',
    }))
  })
})
