import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
}))

describe('useStatistics', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useStatistics } = await import('@/composables/useStatistics')
    const s = useStatistics()
    expect(s.overview.value).toBeNull()
    expect(s.loading.value).toBe(false)
  })

  it('fetchOverview() calls GET /api/admin/statistics/overview and sets overview', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useStatistics } = await import('@/composables/useStatistics')
    const mockOverview = { visitCount: 120, completedVisitCount: 96 }
    vi.mocked(get).mockResolvedValueOnce({ data: mockOverview })

    const s = useStatistics()
    await s.fetchOverview()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/overview')
    expect(s.overview.value).toEqual(mockOverview)
    expect(s.loading.value).toBe(false)
  })

  it('fetchOverview() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useStatistics } = await import('@/composables/useStatistics')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const s = useStatistics()
    await expect(s.fetchOverview()).rejects.toThrow('Error')
    expect(s.loading.value).toBe(false)
  })
})

describe('useDoctorRankings', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDoctorRankings } = await import('@/composables/useStatistics')
    const r = useDoctorRankings()
    expect(r.items.value).toEqual([])
    expect(r.loading.value).toBe(false)
  })

  it('fetch() calls GET /api/admin/statistics/doctors', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctorRankings } = await import('@/composables/useStatistics')
    const mockItems = [{ doctorId: 1, doctorName: '张医生' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const r = useDoctorRankings()
    await r.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/doctors')
    expect(r.items.value).toEqual(mockItems)
  })

  it('fetch() sets loading false on error', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDoctorRankings } = await import('@/composables/useStatistics')
    vi.mocked(get).mockRejectedValueOnce(new Error('Error'))

    const r = useDoctorRankings()
    await expect(r.fetch()).rejects.toThrow('Error')
    expect(r.loading.value).toBe(false)
  })
})

describe('useDepartmentStats', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDepartmentStats } = await import('@/composables/useStatistics')
    const d = useDepartmentStats()
    expect(d.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/statistics/departments', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDepartmentStats } = await import('@/composables/useStatistics')
    const mockItems = [{ departmentId: 1, departmentName: '内科' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const d = useDepartmentStats()
    await d.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/departments')
    expect(d.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when response has no items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDepartmentStats } = await import('@/composables/useStatistics')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const d = useDepartmentStats()
    await d.fetch()
    expect(d.items.value).toEqual([])
  })
})

describe('usePharmacyStats', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { usePharmacyStats } = await import('@/composables/useStatistics')
    const p = usePharmacyStats()
    expect(p.data.value).toBeNull()
  })

  it('fetch() calls GET /api/admin/statistics/pharmacy', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { usePharmacyStats } = await import('@/composables/useStatistics')
    const mockData = { dispenseCount: 70 }
    vi.mocked(get).mockResolvedValueOnce({ data: mockData })

    const p = usePharmacyStats()
    await p.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/pharmacy')
    expect(p.data.value).toEqual(mockData)
  })
})

describe('useInspectionStats', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useInspectionStats } = await import('@/composables/useStatistics')
    const i = useInspectionStats()
    expect(i.data.value).toBeNull()
  })

  it('fetch() calls GET /api/admin/statistics/inspection', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useInspectionStats } = await import('@/composables/useStatistics')
    const mockData = { examOrderCount: 30 }
    vi.mocked(get).mockResolvedValueOnce({ data: mockData })

    const i = useInspectionStats()
    await i.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/inspection')
    expect(i.data.value).toEqual(mockData)
  })
})

describe('usePrescriptionStats', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { usePrescriptionStats } = await import('@/composables/useStatistics')
    const p = usePrescriptionStats()
    expect(p.data.value).toBeNull()
  })

  it('fetch() calls GET /api/admin/statistics/prescriptions', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { usePrescriptionStats } = await import('@/composables/useStatistics')
    const mockData = { prescriptionCount: 80 }
    vi.mocked(get).mockResolvedValueOnce({ data: mockData })

    const p = usePrescriptionStats()
    await p.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/prescriptions')
    expect(p.data.value).toEqual(mockData)
  })
})

describe('useDeviceStats', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useDeviceStats } = await import('@/composables/useStatistics')
    const d = useDeviceStats()
    expect(d.data.value).toBeNull()
  })

  it('fetch() calls GET /api/admin/statistics/devices', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useDeviceStats } = await import('@/composables/useStatistics')
    const mockData = { totalDevices: 20 }
    vi.mocked(get).mockResolvedValueOnce({ data: mockData })

    const d = useDeviceStats()
    await d.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/statistics/devices')
    expect(d.data.value).toEqual(mockData)
  })
})
