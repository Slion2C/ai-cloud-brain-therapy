import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  createExamOrder: vi.fn(),
  createLabOrder: vi.fn(),
  fetchExamItems: vi.fn(),
  fetchLabItems: vi.fn(),
  fetchDoctorExamOrders: vi.fn(),
  fetchDoctorExamResults: vi.fn(),
  fetchDoctorLabOrders: vi.fn(),
  fetchDoctorLabResults: vi.fn(),
  fetchExamDoctorOrders: vi.fn(),
  fetchExamDoctorOrderDetail: vi.fn(),
  fetchLabDoctorOrders: vi.fn(),
  fetchLabDoctorOrderDetail: vi.fn(),
  startExamOrder: vi.fn(),
  startLabOrder: vi.fn(),
  completeExamOrder: vi.fn(),
  completeLabOrder: vi.fn(),
  interpretExamResult: vi.fn(),
  interpretLabResult: vi.fn(),
}))

import * as client from '@/api/client'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

describe('useDoctorOrder()', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  // ── NORMAL ──

  it('delegates createExamOrder with payload', () => {
    const p = { registrationId: 1, patientId: 1, itemIds: [10, 20], clinicalDiagnosis: '头晕', purpose: '检查' }
    useDoctorOrder().createExamOrder(p)
    expect(client.createExamOrder).toHaveBeenCalledWith(p)
  })

  it('delegates createLabOrder with payload', () => {
    const p = { registrationId: 1, patientId: 1, itemIds: [5], clinicalDiagnosis: '感染', purpose: '化验' }
    useDoctorOrder().createLabOrder(p)
    expect(client.createLabOrder).toHaveBeenCalledWith(p)
  })

  it('delegates fetchExamItems', () => {
    useDoctorOrder().fetchExamItems()
    expect(client.fetchExamItems).toHaveBeenCalledTimes(1)
  })

  it('delegates fetchLabItems', () => {
    useDoctorOrder().fetchLabItems()
    expect(client.fetchLabItems).toHaveBeenCalledTimes(1)
  })

  it('delegates fetchDoctorExamOrders with params', () => {
    const params = { patientId: 1, registrationId: 2 }
    useDoctorOrder().fetchDoctorExamOrders(params)
    expect(client.fetchDoctorExamOrders).toHaveBeenCalledWith(params)
  })

  it('delegates fetchDoctorLabResults with params', () => {
    const params = { patientId: 3 }
    useDoctorOrder().fetchDoctorLabResults(params)
    expect(client.fetchDoctorLabResults).toHaveBeenCalledWith(params)
  })

  it('delegates fetchExamDoctorOrders', () => {
    const params = { status: 'pending', keyword: 'CT' }
    useDoctorOrder().fetchExamDoctorOrders(params)
    expect(client.fetchExamDoctorOrders).toHaveBeenCalledWith(params)
  })

  it('delegates fetchExamDoctorOrderDetail', () => {
    useDoctorOrder().fetchExamDoctorOrderDetail(55)
    expect(client.fetchExamDoctorOrderDetail).toHaveBeenCalledWith(55)
  })

  it('delegates startExamOrder', () => {
    useDoctorOrder().startExamOrder(1)
    expect(client.startExamOrder).toHaveBeenCalledWith(1)
  })

  it('delegates completeExamOrder with payload', () => {
    const p = { orderId: 1, aiInterpretation: '', summary: '正常', abnormalFlags: '', doctorInterpretation: '无异常' }
    useDoctorOrder().completeExamOrder(p)
    expect(client.completeExamOrder).toHaveBeenCalledWith(p)
  })

  it('delegates interpretExamResult with payload', () => {
    const p = { orderId: 1, summary: '正常', abnormalFlags: '', doctorInterpretation: '' }
    useDoctorOrder().interpretExamResult(p)
    expect(client.interpretExamResult).toHaveBeenCalledWith(p)
  })

  it('delegates interpretLabResult with payload', () => {
    const p = { orderId: 2, resultSummary: '阳性', abnormalFlags: '高', doctorInterpretation: '需复查' }
    useDoctorOrder().interpretLabResult(p)
    expect(client.interpretLabResult).toHaveBeenCalledWith(p)
  })

  it('delegates fetchLabDoctorOrders', () => {
    useDoctorOrder().fetchLabDoctorOrders({ status: 'completed' })
    expect(client.fetchLabDoctorOrders).toHaveBeenCalledWith({ status: 'completed' })
  })

  it('delegates fetchLabDoctorOrderDetail', () => {
    useDoctorOrder().fetchLabDoctorOrderDetail(77)
    expect(client.fetchLabDoctorOrderDetail).toHaveBeenCalledWith(77)
  })

  it('delegates startLabOrder', () => {
    useDoctorOrder().startLabOrder(3)
    expect(client.startLabOrder).toHaveBeenCalledWith(3)
  })

  it('delegates completeLabOrder with payload', () => {
    const p = { orderId: 3, resultSummary: '阴性', abnormalFlags: '', doctorInterpretation: '正常', aiInterpretation: '' }
    useDoctorOrder().completeLabOrder(p)
    expect(client.completeLabOrder).toHaveBeenCalledWith(p)
  })

  // ── BOUNDARY ──

  it('calls fetchDoctorExamOrders with undefined/empty params', () => {
    useDoctorOrder().fetchDoctorExamOrders(undefined)
    expect(client.fetchDoctorExamOrders).toHaveBeenCalledWith(undefined)
  })

  it('calls fetchDoctorLabOrders with empty params', () => {
    useDoctorOrder().fetchDoctorLabOrders({})
    expect(client.fetchDoctorLabOrders).toHaveBeenCalledWith({})
  })

  it('calls fetchDoctorExamResults with no params', () => {
    useDoctorOrder().fetchDoctorExamResults()
    expect(client.fetchDoctorExamResults).toHaveBeenCalledTimes(1)
  })

  it('calling no-argument functions does not throw', () => {
    const o = useDoctorOrder()
    expect(() => o.fetchExamItems()).not.toThrow()
    expect(() => o.fetchLabItems()).not.toThrow()
    expect(() => o.fetchDoctorExamOrders()).not.toThrow()
    expect(() => o.fetchDoctorLabOrders()).not.toThrow()
  })

  // ── EXCEPTION ──

  it('propagates error when createExamOrder throws', async () => {
    vi.mocked(client.createExamOrder).mockRejectedValueOnce(new Error('Validation failed'))
    await expect(useDoctorOrder().createExamOrder({} as any)).rejects.toThrow('Validation failed')
  })

  it('propagates error when fetchExamDoctorOrderDetail throws', async () => {
    vi.mocked(client.fetchExamDoctorOrderDetail).mockRejectedValueOnce(new Error('Not found'))
    await expect(useDoctorOrder().fetchExamDoctorOrderDetail(999)).rejects.toThrow('Not found')
  })

  // ── STRUCTURE ──

  it('returns all expected keys', () => {
    const keys = Object.keys(useDoctorOrder()).sort()
    expect(keys).toEqual([
      'completeExamOrder', 'completeLabOrder',
      'createExamOrder', 'createLabOrder',
      'fetchDoctorExamOrders', 'fetchDoctorExamResults',
      'fetchDoctorLabOrders', 'fetchDoctorLabResults',
      'fetchExamDoctorOrderDetail', 'fetchExamDoctorOrders',
      'fetchExamItems',
      'fetchLabDoctorOrderDetail', 'fetchLabDoctorOrders',
      'fetchLabItems',
      'interpretExamResult', 'interpretLabResult',
      'startExamOrder', 'startLabOrder',
    ])
  })
})
