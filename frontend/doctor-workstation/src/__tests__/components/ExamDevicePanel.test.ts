import { mount, flushPromises } from '@vue/test-utils'
import { describe, it, expect, vi, beforeEach } from 'vitest'
import ExamDevicePanel from '@/components/exam/ExamDevicePanel.vue'
import { fetchExamDevices, fetchExamDeviceUsage, startExamOrder, bindExamDevice } from '@/api/client'
vi.mock('@/api/client', () => ({ fetchExamDevices: vi.fn(), fetchExamDeviceUsage: vi.fn(), startExamOrder: vi.fn(), bindExamDevice: vi.fn() }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn() } }))
const render = (status = 'PENDING') => mount(ExamDevicePanel, {
  props: { orderId: 42, status }, global: { directives: { loading: {} }, stubs: {
    ElAlert: { props: ['title'], template: '<p role="alert">{{ title }}</p>' },
    ElButton: { template: '<button><slot /></button>' },
    ElSelect: { props: ['modelValue'], emits: ['update:modelValue'], template: '<select @change="$emit(\'update:modelValue\', Number($event.target.value))"><option value="">选择</option><slot /></select>' },
    ElOption: { props: ['value', 'label'], template: '<option :value="value">{{ label }}</option>' },
  } },
})
beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(fetchExamDeviceUsage).mockResolvedValue(null)
  vi.mocked(fetchExamDevices).mockResolvedValue([{ deviceId: 8, deviceName: 'CT', deviceCode: 'CT-8', categoryName: '影像', departmentName: '影像科', location: 'CT室' }])
})
describe('device registration', () => {
  it('requires explicit device choice and sends it with the start operation', async () => {
    const view = render(); await flushPromises()
    expect(view.find('button').attributes('disabled')).toBeDefined()
    await view.find('select').setValue('8')
    await view.find('button').trigger('click'); await flushPromises()
    expect(startExamOrder).toHaveBeenCalledWith(42, 8)
    expect(view.emitted('started')).toHaveLength(1)
    view.unmount()
  })
  it('binds a historical processing order without starting it again', async () => {
    const view = render('PROCESSING'); await flushPromises()
    expect(view.text()).toContain('不回填历史使用时长')
    await view.find('select').setValue('8'); await view.find('button').trigger('click'); await flushPromises()
    expect(bindExamDevice).toHaveBeenCalledWith(42, 8)
    expect(startExamOrder).not.toHaveBeenCalled()
    view.unmount()
  })
  it('shows unavailable data as an error and blocks start', async () => {
    vi.mocked(fetchExamDevices).mockRejectedValue(new Error('网络不可用'))
    const view = render(); await flushPromises()
    expect(view.get('[role=alert]').text()).toContain('网络不可用')
    expect(view.find('button').attributes('disabled')).toBeDefined()
    expect(view.emitted('started')).toBeUndefined()
    view.unmount()
  })
  it('does not offer backfill for a completed order', async () => {
    const view = render('COMPLETED'); await flushPromises()
    expect(view.text()).toContain('无法确认实际使用设备')
    expect(view.find('select').exists()).toBe(false)
    expect(fetchExamDevices).not.toHaveBeenCalled()
    view.unmount()
  })
})
