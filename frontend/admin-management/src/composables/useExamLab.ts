import { ref } from 'vue'
import { get } from '@/api/client'
import type { ExamItem, LabItem } from '@/types'

export function useExamItems() {
  const items = ref<ExamItem[]>([])
  async function fetch() {
    const r = await get<any>('/api/admin/exam-items')
    const rows = Array.isArray(r.data) ? r.data : (Array.isArray(r.items) ? r.items : [])
    items.value = rows.map((item: any) => {
      const normalized = { ...item }
      if (normalized.itemId == null && normalized.id != null) normalized.itemId = Number(normalized.id)
      if (!normalized.name && normalized.itemName) normalized.name = String(normalized.itemName).trim()
      if (normalized.category == null && normalized.type != null) normalized.category = String(normalized.type).trim()
      if (normalized.price != null) normalized.price = Number(normalized.price)
      if (normalized.enabled == null && normalized.status != null) normalized.enabled = normalized.status !== 'inactive'
      return normalized
    }).filter((item: ExamItem) => Number.isFinite(item.itemId) && item.name)
  }
  return { items, fetch }
}

export function useLabItems() {
  const items = ref<LabItem[]>([])
  async function fetch() {
    const r = await get<any>('/api/admin/lab-items')
    const rows = Array.isArray(r.data) ? r.data : (Array.isArray(r.items) ? r.items : [])
    items.value = rows.map((item: any) => {
      const normalized = { ...item }
      if (normalized.itemId == null && normalized.id != null) normalized.itemId = Number(normalized.id)
      if (!normalized.name && normalized.itemName) normalized.name = String(normalized.itemName).trim()
      if (normalized.sampleType == null && normalized.specimenType != null) normalized.sampleType = String(normalized.specimenType).trim()
      if (normalized.category == null && normalized.type != null) normalized.category = String(normalized.type).trim()
      if (normalized.price != null) normalized.price = Number(normalized.price)
      if (normalized.enabled == null && normalized.status != null) normalized.enabled = normalized.status !== 'inactive'
      return normalized
    }).filter((item: LabItem) => Number.isFinite(item.itemId) && item.name)
  }
  return { items, fetch }
}
