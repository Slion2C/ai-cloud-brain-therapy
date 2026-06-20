import type {
  Patient,
  ExamItem,
  LabItem,
  OrderRecord,
  Prescription,
  InventoryItem,
  Transaction,
} from '@/types'

export const mockPatients: Patient[]
export function getPatientById(id: number | string): Patient | undefined

export const EXAM_CATEGORIES: Record<string, ExamItem[]>
export const LAB_CATEGORIES: Record<string, LabItem[]>
export const mockOrders: OrderRecord[]
export const mockPrescriptions: Prescription[]
export const mockInventory: InventoryItem[]
export const mockTransactions: Transaction[]
