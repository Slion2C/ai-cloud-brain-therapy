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
      items.value = res.items ?? res ?? []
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

  async function fetch() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/devices')
      items.value = res.items ?? []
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
    items.value = res ?? []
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
    items.value = res.items ?? res ?? []
  }

  return { items, fetch }
}
