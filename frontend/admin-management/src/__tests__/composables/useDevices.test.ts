import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useDeviceCategories', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDeviceCategories } = await import('@/composables/useDevices')
    const c = useDeviceCategories()
    expect(c.items.value).toEqual([])
    expect(c.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/devices/categories', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceCategories } = await import('@/composables/useDevices')
    const mockData = [{ categoryId: 1, categoryName: '影像' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const c = useDeviceCategories()
    await c.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/devices/categories')
    expect(c.items.value).toEqual(mockData)
    expect(c.loading.value).toBe(false)
  })

  it('fetch() falls back to res.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceCategories } = await import('@/composables/useDevices')
    const mockItems = [{ categoryId: 2, categoryName: '检验' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const c = useDeviceCategories()
    await c.fetch()
    expect(c.items.value).toEqual(mockItems)
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceCategories } = await import('@/composables/useDevices')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const c = useDeviceCategories()
    await expect(c.fetch()).rejects.toThrow('Error')
    expect(c.loading.value).toBe(false)
  })

  it('save() calls POST /api/admin/devices/category/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDeviceCategories } = await import('@/composables/useDevices')
    const payload = { categoryName: '新分类' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const c = useDeviceCategories()
    await c.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/devices/category/save', payload)
  })

  it('toggleStatus() calls POST /api/admin/devices/category/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDeviceCategories } = await import('@/composables/useDevices')
    const payload = { categoryId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const c = useDeviceCategories()
    await c.toggleStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/devices/category/status', payload)
  })
})

describe('useDevices', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDevices } = await import('@/composables/useDevices')
    const d = useDevices()
    expect(d.items.value).toEqual([])
    expect(d.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/devices', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDevices } = await import('@/composables/useDevices')
    const mockItems = [{ deviceId: 1, deviceName: 'CT' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const d = useDevices()
    await d.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/devices')
    expect(d.items.value).toEqual(mockItems)
    expect(d.loading.value).toBe(false)
  })

  it('fetch() passes query params', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDevices } = await import('@/composables/useDevices')
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: [] })

    const d = useDevices()
    await d.fetch({ keyword: 'CT', categoryId: 1, departmentId: '2', status: 'ENABLED', page: 1, pageSize: 20 })
    expect(get).toHaveBeenCalledWith('/api/admin/devices?keyword=CT&categoryId=1&departmentId=2&status=ENABLED&page=1&pageSize=20')
  })

  it('fetch() includes a capability group filter', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDevices } = await import('@/composables/useDevices')
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: [] })
    const d = useDevices()
    await d.fetch({ groupCode: 'MRI', page: 1, pageSize: 200 })
    expect(get).toHaveBeenCalledWith('/api/admin/devices?groupCode=MRI&page=1&pageSize=200')
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDevices } = await import('@/composables/useDevices')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const d = useDevices()
    await expect(d.fetch()).rejects.toThrow('Error')
    expect(d.loading.value).toBe(false)
  })

  it('save() calls POST /api/admin/devices/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDevices } = await import('@/composables/useDevices')
    const payload = { deviceName: '新设备' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const d = useDevices()
    await d.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/devices/save', payload)
  })

  it('changeStatus() calls POST /api/admin/devices/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDevices } = await import('@/composables/useDevices')
    const payload = { deviceId: 1, status: 'STOPPED' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const d = useDevices()
    await d.changeStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/devices/status', payload)
  })
})

describe('useDeviceGroups', () => {
  it('loads groups and can scope them to one resource kind', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceGroups } = await import('@/composables/useDevices')
    const groups = [{ groupCode: 'LAB_CBC', groupName: '血液分析设备', resourceKind: 'LAB', requiredDeviceCount: 1, totalCount: 1, availableCount: 1, busyCount: 0, unavailableCount: 0 }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: groups })
    const state = useDeviceGroups()
    await state.fetch('LAB')
    expect(get).toHaveBeenCalledWith('/api/admin/devices/groups?kind=LAB')
    expect(state.items.value).toEqual(groups)
    expect(state.loading.value).toBe(false)
  })
})

describe('useDeviceMaintenance', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDeviceMaintenance } = await import('@/composables/useDevices')
    const m = useDeviceMaintenance()
    expect(m.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/devices/maintenance/list', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceMaintenance } = await import('@/composables/useDevices')
    const mockItems = [{ maintenanceId: 1, deviceName: 'CT' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const m = useDeviceMaintenance()
    await m.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/devices/maintenance/list')
    expect(m.items.value).toEqual(mockItems)
  })

  it('save() calls POST /api/admin/devices/maintenance/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDeviceMaintenance } = await import('@/composables/useDevices')
    const payload = { deviceId: 1, description: '维修' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const m = useDeviceMaintenance()
    await m.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/devices/maintenance/save', payload)
  })
})

describe('useDeviceUsage', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDeviceUsage } = await import('@/composables/useDevices')
    const u = useDeviceUsage()
    expect(u.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/devices/usage-records', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceUsage } = await import('@/composables/useDevices')
    const mockItems = [{ usageId: 1, deviceName: 'CT' }]
    vi.mocked(get).mockResolvedValueOnce({ data: mockItems })

    const u = useDeviceUsage()
    await u.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/devices/usage-records')
    expect(u.items.value).toEqual(mockItems)
  })
})
