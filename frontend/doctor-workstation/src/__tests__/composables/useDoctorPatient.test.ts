import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  fetchDoctorPatientQueue: vi.fn(),
  fetchDoctorPatientHistory: vi.fn(),
  fetchDoctorPatientDetail: vi.fn(),
  saveCurrentPatientContext: vi.fn(),
  getCurrentPatientContext: vi.fn(),
  clearCurrentPatientContext: vi.fn(),
  completeDoctorVisit: vi.fn(),
}))

import * as client from '@/api/client'
import { useDoctorPatient } from '@/composables/useDoctorPatient'

describe('useDoctorPatient()', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  // ── NORMAL ──

  it('delegates fetchDoctorPatientQueue', () => {
    useDoctorPatient().fetchDoctorPatientQueue()
    expect(client.fetchDoctorPatientQueue).toHaveBeenCalledTimes(1)
  })

  it('delegates fetchDoctorPatientHistory with the requested window', () => {
    useDoctorPatient().fetchDoctorPatientHistory(7)
    expect(client.fetchDoctorPatientHistory).toHaveBeenCalledWith(7)
  })

  it('delegates fetchDoctorPatientDetail with registrationId', () => {
    useDoctorPatient().fetchDoctorPatientDetail(42)
    expect(client.fetchDoctorPatientDetail).toHaveBeenCalledWith(42)
  })

  it('delegates saveCurrentPatientContext with patient object', () => {
    const patient = { registrationId: 1, patientId: 2, patientName: '张三' }
    useDoctorPatient().saveCurrentPatientContext(patient)
    expect(client.saveCurrentPatientContext).toHaveBeenCalledWith(patient)
  })

  it('delegates getCurrentPatientContext', () => {
    useDoctorPatient().getCurrentPatientContext()
    expect(client.getCurrentPatientContext).toHaveBeenCalledTimes(1)
  })

  it('delegates clearCurrentPatientContext', () => {
    useDoctorPatient().clearCurrentPatientContext()
    expect(client.clearCurrentPatientContext).toHaveBeenCalledTimes(1)
  })

  it('delegates completeDoctorVisit with registrationId', () => {
    useDoctorPatient().completeDoctorVisit(7)
    expect(client.completeDoctorVisit).toHaveBeenCalledWith(7)
  })

  // ── BOUNDARY ──

  it('fetchDoctorPatientDetail with string registrationId', () => {
    useDoctorPatient().fetchDoctorPatientDetail('reg-123')
    expect(client.fetchDoctorPatientDetail).toHaveBeenCalledWith('reg-123')
  })

  it('completeDoctorVisit with string registrationId', () => {
    useDoctorPatient().completeDoctorVisit('99')
    expect(client.completeDoctorVisit).toHaveBeenCalledWith('99')
  })

  it('saveCurrentPatientContext with minimal object', () => {
    const minimal = { registrationId: 1, patientId: 1, patientName: 'T' }
    useDoctorPatient().saveCurrentPatientContext(minimal)
    expect(client.saveCurrentPatientContext).toHaveBeenCalledWith(minimal)
  })

  it('calling no-argument functions does not throw', () => {
    const p = useDoctorPatient()
    expect(() => p.fetchDoctorPatientQueue()).not.toThrow()
    expect(() => p.getCurrentPatientContext()).not.toThrow()
    expect(() => p.clearCurrentPatientContext()).not.toThrow()
  })

  // ── EXCEPTION ──

  it('propagates error when fetchDoctorPatientQueue throws', async () => {
    vi.mocked(client.fetchDoctorPatientQueue).mockRejectedValueOnce(new Error('Network error'))
    await expect(useDoctorPatient().fetchDoctorPatientQueue()).rejects.toThrow('Network error')
  })

  it('propagates error when completeDoctorVisit throws', async () => {
    vi.mocked(client.completeDoctorVisit).mockRejectedValueOnce(new Error('Invalid registration'))
    await expect(useDoctorPatient().completeDoctorVisit(-1)).rejects.toThrow('Invalid registration')
  })

  // ── STRUCTURE ──

  it('returns all expected keys', () => {
    const keys = Object.keys(useDoctorPatient()).sort()
    expect(keys).toEqual([
      'clearCurrentPatientContext', 'completeDoctorVisit',
      'fetchDoctorPatientDetail', 'fetchDoctorPatientHistory', 'fetchDoctorPatientQueue',
      'getCurrentPatientContext', 'saveCurrentPatientContext',
    ])
  })
})
