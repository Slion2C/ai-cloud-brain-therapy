import { computed, reactive } from 'vue'
import {
  adjustPharmacyBatch,
  confirmPharmacyDispense,
  confirmPharmacyReturn,
  fetchPharmacyDispenseList,
  fetchPharmacyInventory,
  fetchPharmacyInventoryBatches,
  fetchPharmacyReview,
  fetchPharmacyReturnList,
  fetchPharmacyTransactions,
  savePharmacyInventoryBatch,
  updatePharmacyBatchStatus,
} from '@/api/client'
import type {
  PharmacyBatchAdjustRequest,
  PharmacyBatchListResponse,
  PharmacyBatchSaveRequest,
  PharmacyBatchStatusRequest,
  PharmacyBatchStatusResponse,
  PharmacyConfirmRequest,
  PharmacyConfirmResponse,
  PharmacyDispensePrescription,
  PharmacyInventoryItem,
  PharmacyReviewResponse,
  PharmacyReturnPrescription,
  PharmacyTransaction,
} from '@/types'

export type PharmacyWorkbenchView = 'queue' | 'inventory' | 'transactions'

export function usePharmacyWorkbench() {
  const state = reactive({
    loading: false,
    error: '',
    lastSyncedAt: '',
  })

  const pending = reactive<{ items: PharmacyDispensePrescription[] }>({ items: [] })
  const returns = reactive<{ items: PharmacyReturnPrescription[] }>({ items: [] })
  const inventory = reactive<{ items: PharmacyInventoryItem[] }>({ items: [] })
  const transactions = reactive<{ items: PharmacyTransaction[] }>({ items: [] })
  const review = reactive<{ item: PharmacyReviewResponse | null; loading: boolean; error: string }>({
    item: null,
    loading: false,
    error: '',
  })

  const lowStockCount = computed(() => inventory.items.filter(item =>
    item.stockStatus === 'LOW' || item.warning || item.stockQuantity <= item.warningThreshold,
  ).length)

  async function loadOverview(keyword = '') {
    state.loading = true
    state.error = ''
    try {
      const [pendingItems, returnItems, inventoryItems, transactionItems] = await Promise.all([
        fetchPharmacyDispenseList(keyword ? { keyword } : undefined),
        fetchPharmacyReturnList(keyword ? { keyword } : undefined),
        fetchPharmacyInventory(),
        fetchPharmacyTransactions(),
      ])
      pending.items = pendingItems || []
      returns.items = returnItems || []
      inventory.items = inventoryItems || []
      transactions.items = transactionItems || []
      state.lastSyncedAt = new Date().toISOString()
      return { pending: pending.items, returns: returns.items, inventory: inventory.items, transactions: transactions.items }
    } catch (error) {
      state.error = error instanceof Error ? error.message : '药房数据加载失败'
      throw error
    } finally {
      state.loading = false
    }
  }

  async function loadBatches(params?: Parameters<typeof fetchPharmacyInventoryBatches>[0]): Promise<PharmacyBatchListResponse> {
    return fetchPharmacyInventoryBatches(params)
  }

  async function loadTransactions(type?: string) {
    const items = await fetchPharmacyTransactions(type)
    transactions.items = items || []
    return transactions.items
  }

  async function loadReview(prescriptionId: number): Promise<PharmacyReviewResponse> {
    review.loading = true
    review.error = ''
    try {
      const result = await fetchPharmacyReview(prescriptionId)
      review.item = result
      return result
    } catch (error) {
      review.item = null
      review.error = error instanceof Error ? error.message : '药房复核加载失败'
      throw error
    } finally {
      review.loading = false
    }
  }

  function clearReview() {
    review.item = null
    review.loading = false
    review.error = ''
  }

  async function dispense(request: PharmacyConfirmRequest): Promise<PharmacyConfirmResponse> {
    return confirmPharmacyDispense(request)
  }

  async function returnPrescription(request: PharmacyConfirmRequest): Promise<PharmacyConfirmResponse> {
    return confirmPharmacyReturn(request)
  }

  async function saveBatch(request: PharmacyBatchSaveRequest) {
    return savePharmacyInventoryBatch(request)
  }

  async function setBatchStatus(request: PharmacyBatchStatusRequest): Promise<PharmacyBatchStatusResponse> {
    return updatePharmacyBatchStatus(request)
  }

  async function adjustBatch(request: PharmacyBatchAdjustRequest) {
    return adjustPharmacyBatch(request)
  }

  return {
    state,
    pending,
    returns,
    inventory,
    transactions,
    review,
    lowStockCount,
    loadOverview,
    loadBatches,
    loadTransactions,
    loadReview,
    clearReview,
    dispense,
    returnPrescription,
    saveBatch,
    setBatchStatus,
    adjustBatch,
  }
}
