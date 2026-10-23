import { ref } from 'vue'
import { get, post } from '@/api/client'

export function useRbacRoles() {
  const items = ref<any[]>([])
  const loading = ref(false)

  async function fetch() {
    loading.value = true
    try {
      const res = await get<any>('/api/admin/rbac/roles')
      items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []
    } finally { loading.value = false }
  }

  async function save(data: any) {
    return post('/api/admin/rbac/role/save', data)
  }

  async function toggleStatus(data: { roleId: number; enabled: boolean }) {
    return post('/api/admin/rbac/role/status', data)
  }

  return { items, loading, fetch, save, toggleStatus }
}

export function useRbacMenus() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/rbac/menus')
    items.value = res.items ?? []
  }

  async function save(data: any) {
    return post('/api/admin/rbac/menu/save', data)
  }

  return { items, fetch, save }
}

export function useRbacPermissions() {
  const items = ref<any[]>([])

  async function fetch() {
    const res = await get<any>('/api/admin/rbac/permissions')
    items.value = res.items ?? []
  }

  async function save(data: any) {
    return post('/api/admin/rbac/permission/save', data)
  }

  return { items, fetch, save }
}
