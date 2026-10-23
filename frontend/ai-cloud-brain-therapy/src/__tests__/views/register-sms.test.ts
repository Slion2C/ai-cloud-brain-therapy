import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import RegisterView from '@/views/auth/RegisterView.vue'

const actions = vi.hoisted(() => ({ sendCaptcha: vi.fn(), register: vi.fn(), push: vi.fn() }))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => actions }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: actions.push }) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn() } }))

describe('manual patient registration verifies phone ownership', () => {
  let wrapper: ReturnType<typeof mount>
  beforeEach(async () => {
    vi.clearAllMocks()
    actions.sendCaptcha.mockResolvedValue('register-token')
    actions.register.mockRejectedValue(new Error('stop-after-request'))
    wrapper = mount(RegisterView, { global: { stubs: {
      RouterLink: defineComponent({ template: '<a><slot /></a>' }),
    } } })
    await wrapper.get('input[placeholder="请设置登录用户名"]').setValue('patient-new')
    await wrapper.get('input[placeholder="请输入手机号"]').setValue('13800138000')
    await wrapper.get('input[placeholder="请设置登录密码"]').setValue('secret123')
  })
  afterEach(() => wrapper.unmount())

  it('does not silently send a code to advance or register', async () => {
    await wrapper.get('.nav-next').trigger('click')
    expect(wrapper.text()).toContain('请先为当前手机号获取验证码')
    expect(actions.sendCaptcha).not.toHaveBeenCalled()
    expect(actions.register).not.toHaveBeenCalled()
  })

  it('uses the sent token and exact phone when registering', async () => {
    await wrapper.get('.captcha-btn').trigger('click')
    await flushPromises()
    expect(wrapper.get('.captcha-btn').text()).toContain('60s')
    await wrapper.get('#register-sms-code').setValue('654321')
    await wrapper.get('.nav-next').trigger('click')
    await wrapper.get('input[placeholder="请输入真实姓名"]').setValue('测试患者')
    await wrapper.get('.nav-next').trigger('click')
    const consents = wrapper.findAll('.privacy-consent input')
    await consents[0].setValue(true)
    await consents[1].setValue(true)
    await wrapper.get('.login-btn').trigger('click')
    await flushPromises()
    expect(actions.sendCaptcha).toHaveBeenCalledTimes(1)
    expect(actions.register).toHaveBeenCalledWith(expect.objectContaining({
      phone: '13800138000', captchaToken: 'register-token', captchaCode: '654321',
      privacyConsent: true, sensitiveDataConsent: true,
    }))
  })

  it('invalidates the previous token after phone changes', async () => {
    await wrapper.get('.captcha-btn').trigger('click')
    await flushPromises()
    await wrapper.get('#register-sms-code').setValue('654321')
    await wrapper.get('input[placeholder="请输入手机号"]').setValue('13900139000')
    expect((wrapper.get('#register-sms-code').element as HTMLInputElement).value).toBe('')
    await wrapper.get('.nav-next').trigger('click')
    expect(wrapper.text()).toContain('请先为当前手机号获取验证码')
    expect(actions.register).not.toHaveBeenCalled()
  })

  it('guards repeated sends while the request is pending', async () => {
    let finishSend: (token: string) => void = () => {}
    actions.sendCaptcha.mockImplementation(() => new Promise<string>(resolve => { finishSend = resolve }))
    await wrapper.get('.captcha-btn').trigger('click')
    expect(wrapper.get('.captcha-btn').attributes('disabled')).toBeDefined()
    await wrapper.get('.captcha-btn').trigger('click')
    expect(actions.sendCaptcha).toHaveBeenCalledTimes(1)
    finishSend('register-token')
    await flushPromises()
  })
})
