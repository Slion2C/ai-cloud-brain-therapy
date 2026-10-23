import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { defineComponent } from 'vue'
import ElementPlus from 'element-plus'
import LoginView from '@/views/auth/LoginView.vue'

const actions = vi.hoisted(() => ({ sendCaptcha: vi.fn(), login: vi.fn(), push: vi.fn() }))
vi.mock('@/composables/useAuth', () => ({ useAuth: () => actions }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push: actions.push }), useRoute: () => ({ query: {} }) }))

describe('patient phone login', () => {
  let wrapper: ReturnType<typeof mount>
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.clear()
    actions.sendCaptcha.mockResolvedValue('original-token')
    actions.login.mockResolvedValue({})
    wrapper = mount(LoginView, { global: { plugins: [ElementPlus], stubs: {
      RouterLink: defineComponent({ template: '<a><slot /></a>' }),
    } } })
  })
  afterEach(() => wrapper.unmount())

  async function openPhone() {
    const tab = wrapper.findAll('[role="tab"]').find(item => item.text().includes('手机号'))!
    await tab.trigger('click')
    await wrapper.get('input[placeholder="请输入手机号"]').setValue('13800138000')
    await wrapper.get('input[placeholder="验证码"]').setValue('654321')
  }

  it('does not send SMS when login is clicked without acquiring a code', async () => {
    await openPhone()
    await wrapper.findAll('.login-btn')[0].trigger('click')
    await flushPromises()
    expect(actions.sendCaptcha).not.toHaveBeenCalled()
    expect(actions.login).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请先为当前手机号获取验证码')
  })

  it('sends once and logs in using the original token without a fabricated password', async () => {
    await openPhone()
    await wrapper.get('.captcha-btn').trigger('click')
    await flushPromises()
    expect(wrapper.get('.captcha-btn').text()).toContain('60s')
    await wrapper.get('.login-consent input[type="checkbox"]').setValue(true)
    await wrapper.findAll('.login-btn')[0].trigger('click')
    await flushPromises()
    expect(actions.sendCaptcha).toHaveBeenCalledTimes(1)
    expect(actions.login).toHaveBeenCalledWith(expect.objectContaining({
      loginMode: 'PHONE_CODE', username: '13800138000', password: '',
      captchaCode: '654321', captchaToken: 'original-token',
    }))
    expect(actions.push).toHaveBeenCalledWith('/')
  })

  it('disables sending while the provider is pending', async () => {
    let resolveSend: (token: string) => void = () => {}
    actions.sendCaptcha.mockImplementation(() => new Promise<string>(resolve => { resolveSend = resolve }))
    await openPhone()
    await wrapper.get('.captcha-btn').trigger('click')
    expect(wrapper.get('.captcha-btn').attributes('disabled')).toBeDefined()
    await wrapper.get('.captcha-btn').trigger('click')
    expect(actions.sendCaptcha).toHaveBeenCalledTimes(1)
    resolveSend('original-token')
    await flushPromises()
  })
})
