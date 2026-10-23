import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  checkPrescription: vi.fn(),
  createPrescription: vi.fn(),
  fetchDoctorPrescriptionDetail: vi.fn(),
  generatePrescription: vi.fn(),
}))

import * as client from '@/api/client'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'

describe('useDoctorPrescription()', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  // ── NORMAL ──

  it('delegates checkPrescription with payload', () => {
    const payload = {
      registrationId: 1,
      patientId: 1,
      diagnosis: '感冒',
      items: [{ drugName: '阿莫西林', specification: '0.5g', dosage: '1粒', frequency: 'tid', usageMethod: '口服', quantity: '10' }],
    }
    useDoctorPrescription().checkPrescription(payload)
    expect(client.checkPrescription).toHaveBeenCalledWith(payload)
  })

  it('delegates createPrescription with payload', () => {
    const payload = {
      registrationId: 1,
      patientId: 1,
      diagnosis: '感冒',
      riskLevel: 'low',
      reviewResult: '通过',
      reviewSuggestion: '',
      allowSubmit: true,
      items: [{ drugName: '布洛芬', specification: '0.3g', dosage: '1粒', frequency: 'prn', usageMethod: '口服', quantity: '5' }],
    }
    useDoctorPrescription().createPrescription(payload)
    expect(client.createPrescription).toHaveBeenCalledWith(payload)
  })

  it('delegates fetchDoctorPrescriptionDetail with prescriptionId', () => {
    useDoctorPrescription().fetchDoctorPrescriptionDetail(42)
    expect(client.fetchDoctorPrescriptionDetail).toHaveBeenCalledWith(42)
  })

  // ── BOUNDARY ──

  it('fetchDoctorPrescriptionDetail with string id', () => {
    useDoctorPrescription().fetchDoctorPrescriptionDetail('rx-100')
    expect(client.fetchDoctorPrescriptionDetail).toHaveBeenCalledWith('rx-100')
  })

  it('checkPrescription with minimal items array', () => {
    const payload = {
      registrationId: 0,
      patientId: 0,
      diagnosis: '',
      items: [],
    }
    useDoctorPrescription().checkPrescription(payload)
    expect(client.checkPrescription).toHaveBeenCalledWith(payload)
  })

  it('createPrescription with minimal valid payload', () => {
    const payload = {
      registrationId: 0,
      patientId: 0,
      diagnosis: '',
      riskLevel: '',
      reviewResult: '',
      reviewSuggestion: '',
      allowSubmit: false,
      items: [],
    }
    useDoctorPrescription().createPrescription(payload)
    expect(client.createPrescription).toHaveBeenCalledWith(payload)
  })

  // ── EXCEPTION ──

  it('propagates error when checkPrescription throws', async () => {
    vi.mocked(client.checkPrescription).mockRejectedValueOnce(new Error('Drug interaction detected'))
    await expect(useDoctorPrescription().checkPrescription({} as any)).rejects.toThrow('Drug interaction detected')
  })

  it('propagates error when createPrescription throws', async () => {
    vi.mocked(client.createPrescription).mockRejectedValueOnce(new Error('Invalid prescription'))
    await expect(useDoctorPrescription().createPrescription({} as any)).rejects.toThrow('Invalid prescription')
  })

  it('propagates error when fetchDoctorPrescriptionDetail throws', async () => {
    vi.mocked(client.fetchDoctorPrescriptionDetail).mockRejectedValueOnce(new Error('Prescription not found'))
    await expect(useDoctorPrescription().fetchDoctorPrescriptionDetail(-1)).rejects.toThrow('Prescription not found')
  })

  // ── STRUCTURE ──

  it('returns all expected keys', () => {
    const keys = Object.keys(useDoctorPrescription()).sort()
    expect(keys).toEqual(['checkPrescription', 'createPrescription', 'fetchDoctorPrescriptionDetail', 'generatePrescription'])
  })
})
