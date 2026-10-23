import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { NotificationTemplate, NotificationAuditLog } from '@/types'

export function useNotificationTemplates() {
  const items = ref<NotificationTemplate[]>([])
  async function fetch() { const r = await get<any>('/api/admin/notification-templates'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
  async function save(data: Partial<NotificationTemplate>) { return post('/api/admin/notification-templates/save', data) }
  return { items, fetch, save }
}

export function useNotificationAudit() {
  const items = ref<NotificationAuditLog[]>([])
  async function fetch() { const r = await get<any>('/api/admin/notification-audit'); items.value = (Array.isArray(r.data) ? r.data : r.items) ?? [] }
  return { items, fetch }
}
