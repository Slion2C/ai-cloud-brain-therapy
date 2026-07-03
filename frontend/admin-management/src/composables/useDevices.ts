import { ref } from 'vue'
import { get, post } from '@/api/client'
import type { DeviceCategory, Device, DeviceMaintenanceRecord, DeviceUsageRecord } from '@/types'

export function useDeviceCategories() {
  const items = ref<DeviceCategory[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/devices/categories')
      items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
    } finally { loading.value = false }
  }

  async function save(data: any) {
    return post('/api/admin/devices/category/save', data)
  }

  async function toggleStatus(data: { categoryId: number; enabled: boolean }) {
    return post('/api/admin/devices/category/status', data)
  }

  return { items, loading, fetch, save, toggleStatus }
}

export function useDevices() {
  const items = ref<Device[]>([])
  const loading = ref(false)

  async function fetch(params?: { keyword?: string; categoryId?: number; departmentId?: string; status?: string; page?: number; pageSize?: number }) {
    loading.value = true
    try {
      const query = new URLSearchParams()
      if (params?.keyword) query.set('keyword', params.keyword)
      if (params?.categoryId) query.set('categoryId', String(params.categoryId))
      if (params?.departmentId) query.set('departmentId', params.departmentId)
      if (params?.status) query.set('status', params.status)
      if (params?.page) query.set('page', String(params.page))
      if (params?.pageSize) query.set('pageSize', String(params.pageSize))
      const qs = query.toString()
      const res = await get<any>('/api/admin/devices' + (qs ? '?' + qs : ''))
      items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
    } finally { loading.value = false }
  }

  async function save(data: any) {
    return post('/api/admin/devices/save', data)
  }

  async function changeStatus(data: { deviceId: number; status: string }) {
    return post('/api/admin/devices/status', data)
  }

  return { items, loading, fetch, save, changeStatus }
}

export function useDeviceMaintenance() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/devices/maintenance/list')
    items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
  }

  async function save(data: any) {
    return post('/api/admin/devices/maintenance/save', data)
  }

  return { items, fetch, save }
}

export function useDeviceUsage() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/devices/usage-records')
    items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
  }

  return { items, fetch }
}
