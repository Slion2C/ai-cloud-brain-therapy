import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  fetchPharmacyDispenseList: vi.fn(),
  confirmPharmacyDispense: vi.fn(),
  fetchPharmacyReturnList: vi.fn(),
  confirmPharmacyReturn: vi.fn(),
  fetchPharmacyInventory: vi.fn(),
  updatePharmacyInventory: vi.fn(),
  fetchPharmacyTransactions: vi.fn(),
}))

import * as client from '@/api/client'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

describe('useDoctorPharmacy()', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  // ── NORMAL ──

  it('delegates fetchPharmacyDispenseList with params', () => {
    const params = { outpatientNo: 'OP001', patientName: '张三' }
    useDoctorPharmacy().fetchPharmacyDispenseList(params)
    expect(client.fetchPharmacyDispenseList).toHaveBeenCalledWith(params)
  })

  it('delegates confirmPharmacyDispense with payload', () => {
    const payload = { prescriptionId: 1 }
    useDoctorPharmacy().confirmPharmacyDispense(payload)
    expect(client.confirmPharmacyDispense).toHaveBeenCalledWith(payload)
  })

  it('delegates fetchPharmacyReturnList with params', () => {
    const params = { prescriptionNo: 'RX-001' }
    useDoctorPharmacy().fetchPharmacyReturnList(params)
    expect(client.fetchPharmacyReturnList).toHaveBeenCalledWith(params)
  })

  it('delegates confirmPharmacyReturn with payload', () => {
    const payload = { prescriptionId: 2, reason: '发药错误' }
    useDoctorPharmacy().confirmPharmacyReturn(payload)
    expect(client.confirmPharmacyReturn).toHaveBeenCalledWith(payload)
  })

  it('delegates fetchPharmacyInventory', () => {
    useDoctorPharmacy().fetchPharmacyInventory()
    expect(client.fetchPharmacyInventory).toHaveBeenCalledTimes(1)
  })

  it('delegates updatePharmacyInventory with payload', () => {
    const payload = { inventoryId: 5, stockQuantity: 100, warningThreshold: 10 }
    useDoctorPharmacy().updatePharmacyInventory(payload)
    expect(client.updatePharmacyInventory).toHaveBeenCalledWith(payload)
  })

  it('delegates fetchPharmacyTransactions with transactionType', () => {
    useDoctorPharmacy().fetchPharmacyTransactions('DISPENSE')
    expect(client.fetchPharmacyTransactions).toHaveBeenCalledWith('DISPENSE')
  })

  // ── BOUNDARY ──

  it('fetchPharmacyDispenseList with no params', () => {
    useDoctorPharmacy().fetchPharmacyDispenseList()
    expect(client.fetchPharmacyDispenseList).toHaveBeenCalledTimes(1)
  })

  it('fetchPharmacyReturnList with empty object', () => {
    useDoctorPharmacy().fetchPharmacyReturnList({})
    expect(client.fetchPharmacyReturnList).toHaveBeenCalledWith({})
  })

  it('fetchPharmacyTransactions with "ALL" type', () => {
    useDoctorPharmacy().fetchPharmacyTransactions('ALL')
    expect(client.fetchPharmacyTransactions).toHaveBeenCalledWith('ALL')
  })

  it('fetchPharmacyTransactions with undefined', () => {
    useDoctorPharmacy().fetchPharmacyTransactions()
    expect(client.fetchPharmacyTransactions).toHaveBeenCalledTimes(1)
  })

  it('confirmPharmacyReturn with reason empty string', () => {
    const payload = { prescriptionId: 1, reason: '' }
    useDoctorPharmacy().confirmPharmacyReturn(payload)
    expect(client.confirmPharmacyReturn).toHaveBeenCalledWith(payload)
  })

  it('calling no-argument functions does not throw', () => {
    const p = useDoctorPharmacy()
    expect(() => p.fetchPharmacyInventory()).not.toThrow()
    expect(() => p.fetchPharmacyTransactions()).not.toThrow()
  })

  // ── EXCEPTION ──

  it('propagates error when fetchPharmacyDispenseList throws', async () => {
    vi.mocked(client.fetchPharmacyDispenseList).mockRejectedValueOnce(new Error('Database error'))
    await expect(useDoctorPharmacy().fetchPharmacyDispenseList()).rejects.toThrow('Database error')
  })

  it('propagates error when confirmPharmacyDispense throws', async () => {
    vi.mocked(client.confirmPharmacyDispense).mockRejectedValueOnce(new Error('Prescription already dispensed'))
    await expect(useDoctorPharmacy().confirmPharmacyDispense({} as any)).rejects.toThrow('Prescription already dispensed')
  })

  it('propagates error when updatePharmacyInventory throws', async () => {
    vi.mocked(client.updatePharmacyInventory).mockRejectedValueOnce(new Error('Inventory not found'))
    await expect(useDoctorPharmacy().updatePharmacyInventory({} as any)).rejects.toThrow('Inventory not found')
  })

  // ── STRUCTURE ──

  it('returns all 7 expected keys', () => {
    const keys = Object.keys(useDoctorPharmacy()).sort()
    expect(keys).toEqual([
      'confirmPharmacyDispense', 'confirmPharmacyReturn',
      'fetchPharmacyDispenseList', 'fetchPharmacyInventory',
      'fetchPharmacyReturnList', 'fetchPharmacyTransactions',
      'updatePharmacyInventory',
    ])
  })
})
