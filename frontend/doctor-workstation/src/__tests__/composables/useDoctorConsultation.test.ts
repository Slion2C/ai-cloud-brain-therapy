import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  attributeSegments: vi.fn(),
  saveConsultation: vi.fn(),
  generateMedicalRecord: vi.fn(),
  saveMedicalRecord: vi.fn(),
  fetchDoctorMedicalRecords: vi.fn(),
  fetchDoctorMedicalRecordDetail: vi.fn(),
  fetchDoctorWorkbench: vi.fn(),
  fetchDoctorTodayStatistics: vi.fn(),
}))

import * as client from '@/api/client'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'

describe('useDoctorConsultation()', () => {
  beforeEach(() => vi.clearAllMocks())

  it('delegates saveConsultation', () => {
    const p = { registrationId: 1, patientId: 1, presentIllness: '', pastHistory: '', physicalExam: '', initialDiagnosis: '', chiefComplaint: '头痛' }
    useDoctorConsultation().saveConsultation(p)
    expect(client.saveConsultation).toHaveBeenCalledWith(p)
  })

  it('delegates generateMedicalRecord', () => {
    const p = { consultationId: 1, registrationId: 1, patientId: 1 }
    useDoctorConsultation().generateMedicalRecord(p)
    expect(client.generateMedicalRecord).toHaveBeenCalledWith(p)
  })

  it('delegates saveMedicalRecord', () => {
    const p = { consultationId: 1, registrationId: 1, patientId: 1, chiefComplaint: '', presentIllness: '', pastHistory: '', physicalExam: '', treatmentAdvice: '', aiGenerated: false, diagnosis: '感冒' }
    useDoctorConsultation().saveMedicalRecord(p)
    expect(client.saveMedicalRecord).toHaveBeenCalledWith(p)
  })

  it('delegates fetchDoctorMedicalRecords', () => {
    useDoctorConsultation().fetchDoctorMedicalRecords(42)
    expect(client.fetchDoctorMedicalRecords).toHaveBeenCalledWith(42)
  })

  it('delegates fetchDoctorMedicalRecordDetail', () => {
    useDoctorConsultation().fetchDoctorMedicalRecordDetail(99)
    expect(client.fetchDoctorMedicalRecordDetail).toHaveBeenCalledWith(99)
  })

  it('delegates fetchDoctorWorkbench', () => {
    useDoctorConsultation().fetchDoctorWorkbench('doctor')
    expect(client.fetchDoctorWorkbench).toHaveBeenCalledWith('doctor')
  })

  it('delegates fetchDoctorTodayStatistics', () => {
    useDoctorConsultation().fetchDoctorTodayStatistics()
    expect(client.fetchDoctorTodayStatistics).toHaveBeenCalledTimes(1)
  })

  it('returns all 8 expected keys', () => {
    const keys = Object.keys(useDoctorConsultation()).sort()
    expect(keys).toEqual([
      'attributeSegments',
      'fetchDoctorMedicalRecordDetail', 'fetchDoctorMedicalRecords',
      'fetchDoctorTodayStatistics', 'fetchDoctorWorkbench',
      'generateMedicalRecord', 'saveConsultation', 'saveMedicalRecord',
    ])
  })
})
