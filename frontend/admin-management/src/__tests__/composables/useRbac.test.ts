import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useRbacRoles', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useRbacRoles } = await import('@/composables/useRbac')
    const r = useRbacRoles()
    expect(r.items.value).toEqual([])
    expect(r.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/rbac/roles and sets items from res.data', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useRbacRoles } = await import('@/composables/useRbac')
    const mockData = [{ roleId: 1, roleName: '管理员' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const r = useRbacRoles()
    await r.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/rbac/roles')
    expect(r.items.value).toEqual(mockData)
    expect(r.loading.value).toBe(false)
  })

  it('fetch() falls back to res.items when res.data is not an array', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useRbacRoles } = await import('@/composables/useRbac')
    const mockItems = [{ roleId: 2, roleName: '医生' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const r = useRbacRoles()
    await r.fetch()
    expect(r.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when no data/items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useRbacRoles } = await import('@/composables/useRbac')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const r = useRbacRoles()
    await r.fetch()
    expect(r.items.value).toEqual([])
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useRbacRoles } = await import('@/composables/useRbac')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const r = useRbacRoles()
    await expect(r.fetch()).rejects.toThrow('Error')
    expect(r.loading.value).toBe(false)
  })

  it('save() calls POST /api/admin/rbac/role/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useRbacRoles } = await import('@/composables/useRbac')
    const payload = { roleName: '新角色' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const r = useRbacRoles()
    await r.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/rbac/role/save', payload)
  })

  it('toggleStatus() calls POST /api/admin/rbac/role/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useRbacRoles } = await import('@/composables/useRbac')
    const payload = { roleId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const r = useRbacRoles()
    await r.toggleStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/rbac/role/status', payload)
  })
})

describe('useRbacMenus', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useRbacMenus } = await import('@/composables/useRbac')
    const m = useRbacMenus()
    expect(m.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/rbac/menus and sets items from res.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useRbacMenus } = await import('@/composables/useRbac')
    const mockItems = [{ menuId: 1, menuName: '首页' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const m = useRbacMenus()
    await m.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/rbac/menus')
    expect(m.items.value).toEqual(mockItems)
  })

  it('save() calls POST /api/admin/rbac/menu/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useRbacMenus } = await import('@/composables/useRbac')
    const payload = { menuName: '新菜单' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const m = useRbacMenus()
    await m.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/rbac/menu/save', payload)
  })
})

describe('useRbacPermissions', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useRbacPermissions } = await import('@/composables/useRbac')
    const p = useRbacPermissions()
    expect(p.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/rbac/permissions and sets items from res.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useRbacPermissions } = await import('@/composables/useRbac')
    const mockItems = [{ permissionId: 1, permissionCode: 'user:list' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const p = useRbacPermissions()
    await p.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/rbac/permissions')
    expect(p.items.value).toEqual(mockItems)
  })

  it('save() calls POST /api/admin/rbac/permission/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useRbacPermissions } = await import('@/composables/useRbac')
    const payload = { permissionCode: 'new:perm' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const p = useRbacPermissions()
    await p.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/rbac/permission/save', payload)
  })
})
