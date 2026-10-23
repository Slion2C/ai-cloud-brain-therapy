import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useDepartments', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDepartments } = await import('@/composables/useDepartments')
    const dept = useDepartments()
    expect(dept.items.value).toEqual([])
    expect(dept.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/departments and sets items from res.data', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDepartments } = await import('@/composables/useDepartments')
    const mockData = [{ departmentId: 1, name: '内科' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const dept = useDepartments()
    await dept.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/departments')
    expect(dept.items.value).toEqual(mockData)
    expect(dept.loading.value).toBe(false)
  })

  it('fetch() falls back to res.items when res.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDepartments } = await import('@/composables/useDepartments')
    const mockItems = [{ departmentId: 2, name: '外科' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const dept = useDepartments()
    await dept.fetch()
    expect(dept.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both data and items are missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDepartments } = await import('@/composables/useDepartments')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const dept = useDepartments()
    await dept.fetch()
    expect(dept.items.value).toEqual([])
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDepartments } = await import('@/composables/useDepartments')
    vi.mocked(get).mockRejectedValueOnce(new Error('Network error'))

    const dept = useDepartments()
    await expect(dept.fetch()).rejects.toThrow('Network error')
    expect(dept.loading.value).toBe(false)
  })

  it('save() calls POST /api/admin/department/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDepartments } = await import('@/composables/useDepartments')
    const payload = { name: '新科室' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200, data: { departmentId: 1 } })

    const dept = useDepartments()
    const result = await dept.save(payload as any)
    expect(post).toHaveBeenCalledWith('/api/admin/department/save', payload)
    expect(result).toEqual({ code: 200, data: { departmentId: 1 } })
  })

  it('toggleStatus() calls POST /api/admin/department/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDepartments } = await import('@/composables/useDepartments')
    const payload = { departmentId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const dept = useDepartments()
    const result = await dept.toggleStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/department/status', payload)
    expect(result).toEqual({ code: 200 })
  })
})
