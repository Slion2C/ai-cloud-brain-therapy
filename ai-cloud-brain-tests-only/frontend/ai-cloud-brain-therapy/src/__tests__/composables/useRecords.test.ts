import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  getJson: vi.fn(),
}))

import { useRecords } from '@/composables/useRecords'
import * as client from '@/api/client'

describe('useRecords()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('getMedicalRecordList calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRecords().getMedicalRecordList()
    expect(client.getJson).toHaveBeenCalledWith('/api/medical-record/list')
  })

  it('getMedicalRecordDetail calls getJson with id', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ recordId: 1 })
    const result = await useRecords().getMedicalRecordDetail(1)
    expect(client.getJson).toHaveBeenCalledWith('/api/medical-record/detail/1')
    expect(result.recordId).toBe(1)
  })

  it('getPrescriptionList calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRecords().getPrescriptionList()
    expect(client.getJson).toHaveBeenCalledWith('/api/prescription/list')
  })

  it('getPrescriptionDetail calls getJson with id', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ prescriptionId: 1 })
    const result = await useRecords().getPrescriptionDetail(1)
    expect(client.getJson).toHaveBeenCalledWith('/api/prescription/detail/1')
    expect(result.prescriptionId).toBe(1)
  })

  it('getExamResultList calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRecords().getExamResultList()
    expect(client.getJson).toHaveBeenCalledWith('/api/exam-result/list')
  })

  it('getExamResultDetail calls getJson with id', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ resultId: 1 })
    const result = await useRecords().getExamResultDetail(1)
    expect(client.getJson).toHaveBeenCalledWith('/api/exam-result/detail/1')
    expect(result.resultId).toBe(1)
  })

  it('getLabResultList calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue([])
    await useRecords().getLabResultList()
    expect(client.getJson).toHaveBeenCalledWith('/api/lab-result/list')
  })

  it('getLabResultDetail calls getJson with id', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ resultId: 1 })
    const result = await useRecords().getLabResultDetail('LAB001')
    expect(client.getJson).toHaveBeenCalledWith('/api/lab-result/detail/LAB001')
    expect(result.resultId).toBe(1)
  })

  it('exposes all 8 functions', () => {
    const keys = Object.keys(useRecords()).sort()
    expect(keys).toEqual([
      'getExamResultDetail', 'getExamResultList',
      'getLabResultDetail', 'getLabResultList',
      'getMedicalRecordDetail', 'getMedicalRecordList',
      'getPrescriptionDetail', 'getPrescriptionList',
    ])
  })
})
