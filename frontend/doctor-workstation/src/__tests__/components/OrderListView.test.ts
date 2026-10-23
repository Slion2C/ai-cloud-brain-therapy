import { describe, expect, it, beforeEach, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const roleState = vi.hoisted(() => ({ role: 'doctor' as 'doctor' | 'exam' | 'lab' | 'pharmacy' }))
const orderApi = vi.hoisted(() => ({
  fetchDoctorExamOrders: vi.fn(),
  fetchDoctorLabOrders: vi.fn(),
  fetchExamDoctorOrders: vi.fn(),
  fetchLabDoctorOrders: vi.fn(),
}))

vi.mock('@/composables/useRole', () => ({
  useRole: () => ({
    isRole: (role: string) => roleState.role === role,
  }),
}))

vi.mock('@/composables/useDoctorOrder', () => ({
  useDoctorOrder: () => orderApi,
}))

import OrderListView from '@/views/OrderListView.vue'

function render() {
  return mount(OrderListView, {
    global: {
      stubs: { RouterLink: true },
    },
  })
}

describe('OrderListView role-specific list APIs', () => {
  beforeEach(() => {
    roleState.role = 'doctor'
    vi.clearAllMocks()
    orderApi.fetchDoctorExamOrders.mockResolvedValue([
      { orderId: 1, patientName: '门诊患者', itemName: '头颅 CT', status: 'PENDING', createdAt: '2026-09-25 09:00' },
    ])
    orderApi.fetchDoctorLabOrders.mockResolvedValue([
      { orderId: 2, patientName: '门诊患者', itemName: '血常规', status: 'COMPLETED', createdAt: '2026-09-25 09:01' },
    ])
    orderApi.fetchExamDoctorOrders.mockResolvedValue([])
    orderApi.fetchLabDoctorOrders.mockResolvedValue([])
  })

  it('uses outpatient list APIs and never calls protected worker APIs for an outpatient doctor', async () => {
    const wrapper = render()
    await flushPromises()

    expect(orderApi.fetchDoctorExamOrders).toHaveBeenCalledTimes(1)
    expect(orderApi.fetchDoctorLabOrders).toHaveBeenCalledTimes(1)
    expect(orderApi.fetchExamDoctorOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchLabDoctorOrders).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('门诊患者')
  })

  it('only calls the exam worker API for an exam doctor', async () => {
    roleState.role = 'exam'
    const wrapper = render()
    await flushPromises()

    expect(orderApi.fetchExamDoctorOrders).toHaveBeenCalledTimes(1)
    expect(orderApi.fetchLabDoctorOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchDoctorExamOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchDoctorLabOrders).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('only calls the lab worker API for a lab doctor', async () => {
    roleState.role = 'lab'
    const wrapper = render()
    await flushPromises()

    expect(orderApi.fetchLabDoctorOrders).toHaveBeenCalledTimes(1)
    expect(orderApi.fetchExamDoctorOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchDoctorExamOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchDoctorLabOrders).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('does not load order APIs for roles without an order queue', async () => {
    roleState.role = 'pharmacy'
    const wrapper = render()
    await flushPromises()

    expect(orderApi.fetchDoctorExamOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchDoctorLabOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchExamDoctorOrders).not.toHaveBeenCalled()
    expect(orderApi.fetchLabDoctorOrders).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
