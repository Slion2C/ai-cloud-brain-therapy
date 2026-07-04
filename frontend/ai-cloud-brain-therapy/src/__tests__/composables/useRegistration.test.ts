import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  getJson: vi.fn(),
  postJson: vi.fn(),
}))

import { useRegistration } from '@/composables/useRegistration'
import * as client from '@/api/client'

describe('useRegistration()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('getDepartmentList calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([{ id: 1, name: '呼吸内科' }])
    const result = await useRegistration().getDepartmentList()
    expect(client.getJson).toHaveBeenCalledWith('/api/department/list')
    expect(result).toHaveLength(1)
  })

  it('getSchedules calls getJson with params', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRegistration().getSchedules(1, '2026-07-01')
    expect(client.getJson).toHaveBeenCalledWith('/api/registration/schedules?departmentId=1&visitDate=2026-07-01')
  })

  it('getSchedules encodes visitDate', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRegistration().getSchedules(1, '2026-07-01')
    expect(client.getJson).toHaveBeenCalledWith(expect.stringContaining('visitDate=2026-07-01'))
  })

  it('getDoctorList without departmentId calls bare path', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRegistration().getDoctorList()
    expect(client.getJson).toHaveBeenCalledWith('/api/doctor/list')
  })

  it('getDoctorList with departmentId adds query', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRegistration().getDoctorList(3)
    expect(client.getJson).toHaveBeenCalledWith('/api/doctor/list?departmentId=3')
  })

  it('getQueueEstimate calls with all params', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ queueCount: 3 })
    const result = await useRegistration().getQueueEstimate(1, '2026-07-01', '09:30')
    expect(client.getJson).toHaveBeenCalledWith(expect.stringContaining('doctorId=1'))
    expect(client.getJson).toHaveBeenCalledWith(expect.stringContaining('visitDate=2026-07-01'))
    expect(client.getJson).toHaveBeenCalledWith(expect.stringContaining('timeSlot=09%3A30'))
    expect(result.queueCount).toBe(3)
  })

  it('createRegistration calls postJson', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ registrationId: 1 })
    const payload = { doctorId: 1, departmentId: 1, visitDate: '2026-07-01', timeSlot: '09:30', paymentMethod: '医保' }
    const result = await useRegistration().createRegistration(payload)
    expect(client.postJson).toHaveBeenCalledWith('/api/registration/create', payload)
    expect(result.registrationId).toBe(1)
  })

  it('getRegistrationDetail calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ registrationId: 1 })
    const result = await useRegistration().getRegistrationDetail(1)
    expect(client.getJson).toHaveBeenCalledWith('/api/registration/detail/1')
    expect(result.registrationId).toBe(1)
  })

  it('getRegistrationList calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    const result = await useRegistration().getRegistrationList()
    expect(client.getJson).toHaveBeenCalledWith('/api/registration/list')
    expect(result).toEqual([])
  })

  it('cancelRegistration calls postJson', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ status: 'CANCELLED' })
    const result = await useRegistration().cancelRegistration(1)
    expect(client.postJson).toHaveBeenCalledWith('/api/registration/cancel', { registrationId: 1 })
    expect(result.status).toBe('CANCELLED')
  })

  it('exposes all 8 functions', () => {
    const keys = Object.keys(useRegistration()).sort()
    expect(keys).toEqual([
      'cancelRegistration', 'createRegistration', 'getDepartmentList',
      'getDoctorList', 'getQueueEstimate', 'getRegistrationDetail',
      'getRegistrationList', 'getSchedules',
    ])
  })
})
