import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/client', () => ({
  get: vi.fn(),
  post: vi.fn(),
}))

describe('useNotificationTemplates', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useNotificationTemplates } = await import('@/composables/useNotification')
    const t = useNotificationTemplates()
    expect(t.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/notification-templates', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useNotificationTemplates } = await import('@/composables/useNotification')
    const mockData = [{ id: 1, messageType: 'APPOINTMENT_REMINDER' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const t = useNotificationTemplates()
    await t.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/notification-templates')
    expect(t.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useNotificationTemplates } = await import('@/composables/useNotification')
    const mockItems = [{ id: 2, messageType: 'EXAM_RESULT' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const t = useNotificationTemplates()
    await t.fetch()
    expect(t.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useNotificationTemplates } = await import('@/composables/useNotification')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const t = useNotificationTemplates()
    await t.fetch()
    expect(t.items.value).toEqual([])
  })

  it('save() calls POST /api/admin/notification-templates/save', async () => {
    vi.resetModules()
    const { post } = await import('@/api/client')
    const { useNotificationTemplates } = await import('@/composables/useNotification')
    const payload = { messageType: 'NEW_TYPE', titleTemplate: '通知' }
    vi.mocked(post).mockResolvedValueOnce({ code: 200 })

    const t = useNotificationTemplates()
    await t.save(payload)
    expect(post).toHaveBeenCalledWith('/api/admin/notification-templates/save', payload)
  })
})

describe('useNotificationAudit', () => {
  it('returns initial state', async () => {
    vi.resetModules()
    const { useNotificationAudit } = await import('@/composables/useNotification')
    const a = useNotificationAudit()
    expect(a.items.value).toEqual([])
  })

  it('fetch() calls GET /api/admin/notification-audit', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useNotificationAudit } = await import('@/composables/useNotification')
    const mockData = [{ id: 1, eventId: 'NOTIFY-001', deliveryStatus: 'DELIVERED' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, data: mockData })

    const a = useNotificationAudit()
    await a.fetch()
    expect(get).toHaveBeenCalledWith('/api/admin/notification-audit')
    expect(a.items.value).toEqual(mockData)
  })

  it('fetch() falls back to r.items', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useNotificationAudit } = await import('@/composables/useNotification')
    const mockItems = [{ id: 2, eventId: 'NOTIFY-002' }]
    vi.mocked(get).mockResolvedValueOnce({ code: 200, items: mockItems })

    const a = useNotificationAudit()
    await a.fetch()
    expect(a.items.value).toEqual(mockItems)
  })

  it('fetch() sets items to [] when both missing', async () => {
    vi.resetModules()
    const { get } = await import('@/api/client')
    const { useNotificationAudit } = await import('@/composables/useNotification')
    vi.mocked(get).mockResolvedValueOnce({ code: 200 })

    const a = useNotificationAudit()
    await a.fetch()
    expect(a.items.value).toEqual([])
  })
})
