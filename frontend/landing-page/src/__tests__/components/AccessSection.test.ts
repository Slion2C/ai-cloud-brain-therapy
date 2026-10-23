import { describe, expect, it, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import AccessSection from '@/components/AccessSection.vue'

describe('AccessSection.vue', () => {
  it('prevents double clicks while sending and waits 60 seconds after success', async () => {
    vi.useFakeTimers()
    let resolveSend: () => void = () => {}
    const requestCaptcha = vi.fn(() => new Promise<void>(resolve => { resolveSend = resolve }))
    const wrapper = mount(AccessSection, { props: { auth: { patient: { requestCaptcha } } } })
    try {
      await wrapper.get('button[aria-controls="patient-login"]').trigger('click')
      await wrapper.get('#patient-login [role="tab"]:nth-child(2)').trigger('click')
      await wrapper.get('#patient-phone').setValue('13800138000')
      await wrapper.get('.captcha-btn').trigger('click')
      expect(wrapper.get('.captcha-btn').attributes('disabled')).toBeDefined()
      await wrapper.get('.captcha-btn').trigger('click')
      expect(requestCaptcha).toHaveBeenCalledTimes(1)
      resolveSend()
      await flushPromises()
      expect(wrapper.get('.captcha-btn').text()).toContain('60s')
      await vi.advanceTimersByTimeAsync(60000)
      expect(wrapper.get('.captcha-btn').attributes('disabled')).toBeUndefined()
    } finally {
      wrapper.unmount()
      vi.useRealTimers()
    }
  })
  it('renders patient and doctor entry cards', () => {
    const wrapper = mount(AccessSection)
    expect(wrapper.get('#patient-title').text()).toContain('患者入口')
    expect(wrapper.get('#doctor-title').text()).toContain('医生入口')
    expect(wrapper.findAll('a[href*="localhost"]').length).toBe(0)
  })

  it('opens one login panel and emits patient credentials', async () => {
    const wrapper = mount(AccessSection)
    await wrapper.get('button[aria-controls="patient-login"]').trigger('click')
    expect(wrapper.find('#patient-security-code').exists()).toBe(false)
    await wrapper.get('#patient-login [role="tab"]:nth-child(1)').trigger('click')
    await wrapper.get('#patient-username').setValue('patient-1')
    await wrapper.get('#patient-password').setValue('secret')
    await wrapper.get('#patient-login form').trigger('submit')
    expect(wrapper.emitted('patient-submit')?.[0]?.[0]).toMatchObject({
      mode: 'password',
      username: 'patient-1',
      password: 'secret',
    })
    expect(wrapper.find('#doctor-login').exists()).toBe(false)
  })

  it('uses injected auth actions and shows logged-in continuation', async () => {
    const submit = vi.fn()
    const continueAction = vi.fn()
    const wrapper = mount(AccessSection, {
      props: { auth: { patient: { loggedIn: true, continue: continueAction, submit } } },
    })
    await wrapper.get('button[aria-controls="patient-login"]').trigger('click')
    expect(wrapper.text()).toContain('继续进入患者端')
    await wrapper.get('#patient-login .submit-btn').trigger('click')
    expect(continueAction).toHaveBeenCalledOnce()
    expect(submit).not.toHaveBeenCalled()
  })

  it('supports the phone tab and exposes auth failures as live form feedback', async () => {
    const requestCaptcha = vi.fn()
    const submit = vi.fn().mockRejectedValue(new Error('验证码服务暂不可用'))
    const wrapper = mount(AccessSection, {
      props: { auth: { patient: { requestCaptcha, submit } } },
    })
    await wrapper.get('button[aria-controls="patient-login"]').trigger('click')
    await wrapper.get('#patient-login [role="tab"]:nth-child(2)').trigger('click')
    await wrapper.get('#patient-phone').setValue('13800138000')
    await wrapper.get('.captcha-btn').trigger('click')
    expect(requestCaptcha).toHaveBeenCalledWith({ phone: '13800138000' })
    await wrapper.get('#patient-captcha').setValue('123456')
    await wrapper.get('#patient-login form').trigger('submit')
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(wrapper.find('.form-error').text()).toContain('验证码服务暂不可用')
  })
})
