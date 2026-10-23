import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  adjustPharmacyBatch: vi.fn(),
  confirmPharmacyDispense: vi.fn(),
  confirmPharmacyReturn: vi.fn(),
  fetchPharmacyDispenseList: vi.fn(),
  fetchPharmacyInventory: vi.fn(),
  fetchPharmacyInventoryBatches: vi.fn(),
  fetchPharmacyReview: vi.fn(),
  fetchPharmacyReturnList: vi.fn(),
  fetchPharmacyTransactions: vi.fn(),
  savePharmacyInventoryBatch: vi.fn(),
  updatePharmacyBatchStatus: vi.fn(),
}))

import * as client from '@/api/client'
import { usePharmacyWorkbench } from '@/composables/usePharmacyWorkbench'

describe('usePharmacyWorkbench()', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(client.fetchPharmacyDispenseList).mockResolvedValue([])
    vi.mocked(client.fetchPharmacyReturnList).mockResolvedValue([])
    vi.mocked(client.fetchPharmacyInventory).mockResolvedValue([])
    vi.mocked(client.fetchPharmacyTransactions).mockResolvedValue([])
    vi.mocked(client.fetchPharmacyReview).mockResolvedValue({
      snapshotId: 1,
      prescriptionId: 8,
      stage: 'PHARMACY',
      sourceType: 'STRUCTURED_OUTPATIENT_REVIEW',
      interactions: [],
      allergyRisks: [],
      ruleFindings: [],
      status: 'READY',
      hardBlocked: false,
      requiresAcknowledgement: false,
    } as any)
  })

  it('loads all workbench sources using the server keyword contract', async () => {
    vi.mocked(client.fetchPharmacyDispenseList).mockResolvedValueOnce([{ prescriptionId: 1 }] as any)
    vi.mocked(client.fetchPharmacyInventory).mockResolvedValueOnce([{ inventoryId: 1, drugName: '药品', specification: '规格', stockQuantity: 2, warningThreshold: 5, enabled: true, warning: true }] as any)

    const workbench = usePharmacyWorkbench()
    await workbench.loadOverview('王小明')

    expect(client.fetchPharmacyDispenseList).toHaveBeenCalledWith({ keyword: '王小明' })
    expect(client.fetchPharmacyReturnList).toHaveBeenCalledWith({ keyword: '王小明' })
    expect(workbench.pending.items).toHaveLength(1)
    expect(workbench.lowStockCount.value).toBe(1)
    expect(workbench.state.error).toBe('')
  })

  it('exposes a retryable error without replacing data with fake rows', async () => {
    vi.mocked(client.fetchPharmacyDispenseList).mockRejectedValueOnce(new Error('服务不可用'))
    const workbench = usePharmacyWorkbench()

    await expect(workbench.loadOverview()).rejects.toThrow('服务不可用')
    expect(workbench.state.error).toBe('服务不可用')
    expect(workbench.pending.items).toEqual([])
  })

  it('delegates batch queries and pharmacy actions', async () => {
    vi.mocked(client.fetchPharmacyInventoryBatches).mockResolvedValueOnce({ total: 1, items: [] })
    vi.mocked(client.confirmPharmacyDispense).mockResolvedValueOnce({ prescriptionId: 8, prescriptionStatus: 'DISPENSED' })
    vi.mocked(client.confirmPharmacyReturn).mockResolvedValueOnce({ prescriptionId: 9, prescriptionStatus: 'RETURNED_PARTIAL' })

    const workbench = usePharmacyWorkbench()
    await workbench.loadBatches({ keyword: '阿司匹林', page: 1, pageSize: 50 })
    await workbench.loadReview(8)
    await workbench.dispense({ prescriptionId: 8, allocationMode: 'AUTO' })
    await workbench.returnPrescription({ prescriptionId: 9, returnMode: 'PARTIAL', reason: '患者拒绝继续用药' })

    expect(client.fetchPharmacyInventoryBatches).toHaveBeenCalledWith({ keyword: '阿司匹林', page: 1, pageSize: 50 })
    expect(client.fetchPharmacyReview).toHaveBeenCalledWith(8)
    expect(workbench.review.item?.status).toBe('READY')
    expect(client.confirmPharmacyDispense).toHaveBeenCalledWith({ prescriptionId: 8, allocationMode: 'AUTO' })
    expect(client.confirmPharmacyReturn).toHaveBeenCalledWith({ prescriptionId: 9, returnMode: 'PARTIAL', reason: '患者拒绝继续用药' })
  })

  it('uses type when loading transaction history', async () => {
    const workbench = usePharmacyWorkbench()
    await workbench.loadTransactions('INVENTORY_ADJUST')
    expect(client.fetchPharmacyTransactions).toHaveBeenCalledWith('INVENTORY_ADJUST')
  })
})
