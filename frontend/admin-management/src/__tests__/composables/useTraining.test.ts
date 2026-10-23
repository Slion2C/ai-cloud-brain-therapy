import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
}))

beforeEach(() => {
  vi.resetModules()
  vi.clearAllMocks()
})

describe('useTraining', () => {
  it('fetchOverview() reads GET /api/admin/training/overview', async () => {
    const { get } = await import('@/api/client')
    const { useTrainingOverview } = await import('@/composables/useTraining')
    const data = { casesByStatus: { PUBLISHED: 2 }, students: 3 }
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data })

    const o = useTrainingOverview()
    await o.fetchOverview()
    expect(get).toHaveBeenCalledWith('/api/admin/training/overview')
    expect(o.overview.value).toEqual(data)
    expect(o.loading.value).toBe(false)
  })

  it('retireCase() posts the reason to the retire endpoint', async () => {
    const { post } = await import('@/api/client')
    const { useTrainingCases } = await import('@/composables/useTraining')
    vi.mocked(post).mockResolvedValueOnce({ code: 200, data: { id: 5, status: 'RETIRED' } })

    const result = await useTrainingCases().retireCase(5, '答案键有误')
    expect(post).toHaveBeenCalledWith('/api/admin/training/cases/5/retire', { reason: '答案键有误' })
    expect(result.status).toBe('RETIRED')
  })

  it('updateInvite() uses PUT and createInvite() uses POST', async () => {
    const { post, put } = await import('@/api/client')
    const { useTrainingInvites } = await import('@/composables/useTraining')
    vi.mocked(post).mockResolvedValueOnce({ code: 200, data: { id: 1, code: 'ABC123' } })
    vi.mocked(put).mockResolvedValueOnce({ code: 200, data: { id: 1, enabled: false } })

    const inv = useTrainingInvites()
    const created = await inv.createInvite({ label: '场次', maxUses: 10, expiresAt: '2026-12-31T23:59:00' })
    expect(created.code).toBe('ABC123')
    await inv.updateInvite(1, { enabled: false })
    expect(put).toHaveBeenCalledWith('/api/admin/training/invites/1', { enabled: false })
  })

  it('student list and status go through the training endpoints, not doctor-account', async () => {
    const { get, post } = await import('@/api/client')
    const { useTrainingStudents } = await import('@/composables/useTraining')
    const items = [{ doctorAccountId: 11, username: 'S01', enabled: true }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items })
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const s = useTrainingStudents()
    await s.fetchStudents()
    expect(get).toHaveBeenCalledWith('/api/admin/training/students')
    expect(s.students.value).toEqual(items)
    await s.toggleStudentStatus(11, false)
    expect(post).toHaveBeenCalledWith('/api/admin/training/students/11/status', { enabled: false })
  })
})
