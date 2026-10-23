import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useUsers', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useUsers } = await import('@/composables/useUsers')
    const u = useUsers()
    expect(u.users.value).toEqual([])
    expect(u.loading.value).toBe(false)
  })

  it('fetchUsers() calls GET /api/admin/users/patients and sets users from res.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useUsers } = await import('@/composables/useUsers')
    const mockItems = [{ patientId: 1, name: '张三' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const u = useUsers()
    await u.fetchUsers()
    expect(get).toHaveBeenCalledWith('/api/admin/users/patients')
    expect(u.users.value).toEqual(mockItems)
    expect(u.loading.value).toBe(false)
  })

  it('fetchUsers() falls back to res.data (array) when res.items is missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useUsers } = await import('@/composables/useUsers')
    const mockData = [{ patientId: 2, name: '李四' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const u = useUsers()
    await u.fetchUsers()
    expect(u.users.value).toEqual(mockData)
  })

  it('fetchUsers() sets users to [] when no data/items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useUsers } = await import('@/composables/useUsers')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const u = useUsers()
    await u.fetchUsers()
    expect(u.users.value).toEqual([])
  })

  it('fetchUsers() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useUsers } = await import('@/composables/useUsers')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const u = useUsers()
    await expect(u.fetchUsers()).rejects.toThrow('Error')
    expect(u.loading.value).toBe(false)
  })

  it('saveUser() calls POST /api/admin/patient/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useUsers } = await import('@/composables/useUsers')
    const payload = { name: '新患者' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const u = useUsers()
    await u.saveUser(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/patient/save', payload)
  })

  it('toggleUserStatus() calls POST /api/admin/patient/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useUsers } = await import('@/composables/useUsers')
    const payload = { patientId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const u = useUsers()
    await u.toggleUserStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/patient/status', payload)
  })
})

describe('useAdminAccounts', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useAdminAccounts } = await import('@/composables/useUsers')
    const a = useAdminAccounts()
    expect(a.accounts.value).toEqual([])
    expect(a.loading.value).toBe(false)
  })

  it('fetchAccounts() calls GET /api/admin/admin-accounts', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAdminAccounts } = await import('@/composables/useUsers')
    const mockItems = [{ adminId: 1, username: 'admin' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const a = useAdminAccounts()
    await a.fetchAccounts()
    expect(get).toHaveBeenCalledWith('/api/admin/admin-accounts')
    expect(a.accounts.value).toEqual(mockItems)
    expect(a.loading.value).toBe(false)
  })

  it('fetchAccounts() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useAdminAccounts } = await import('@/composables/useUsers')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const a = useAdminAccounts()
    await expect(a.fetchAccounts()).rejects.toThrow('Error')
    expect(a.loading.value).toBe(false)
  })
})

describe('useDoctorAccounts', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDoctorAccounts } = await import('@/composables/useUsers')
    const d = useDoctorAccounts()
    expect(d.doctors.value).toEqual([])
    expect(d.loading.value).toBe(false)
  })

  it('fetchDoctors() calls GET /api/admin/users/doctors', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctorAccounts } = await import('@/composables/useUsers')
    const mockItems = [{ doctorAccountId: 1, name: '王医生' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const d = useDoctorAccounts()
    await d.fetchDoctors()
    expect(get).toHaveBeenCalledWith('/api/admin/users/doctors')
    expect(d.doctors.value).toEqual(mockItems)
    expect(d.loading.value).toBe(false)
  })

  it('saveDoctor() calls POST /api/admin/doctor-account/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDoctorAccounts } = await import('@/composables/useUsers')
    const payload = { name: '新医生' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const d = useDoctorAccounts()
    await d.saveDoctor(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/doctor-account/save', payload)
  })

  it('toggleDoctorStatus() calls POST /api/admin/doctor-account/status', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useDoctorAccounts } = await import('@/composables/useUsers')
    const payload = { doctorAccountId: 1, enabled: false }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const d = useDoctorAccounts()
    await d.toggleDoctorStatus(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/doctor-account/status', payload)
  })

  it('fetchDoctors() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctorAccounts } = await import('@/composables/useUsers')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const d = useDoctorAccounts()
    await expect(d.fetchDoctors()).rejects.toThrow('Error')
    expect(d.loading.value).toBe(false)
  })
})
