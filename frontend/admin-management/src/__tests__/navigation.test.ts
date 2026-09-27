import { describe, expect, it } from 'vitest'
import { adminDomains, findDomain, findTab, tabsForRoute } from '@/config/navigation'

describe('admin navigation work domains', () => {
  it('exposes exactly five work domains', () => {
    expect(adminDomains.map(domain => domain.id)).toEqual(['workbench', 'people', 'clinical', 'devices', 'governance'])
  })

  it('maps legacy routes to their current work domain and tab', () => {
    expect(findDomain('/device-maintenance')).toBe('devices')
    expect(findTab('/device-maintenance')?.id).toBe('device-maintenance')
    expect(findDomain('/statistics/visits')).toBe('workbench')
    expect(findDomain('/ai-logs')).toBe('governance')
    expect(tabsForRoute('/ai-logs').map(tab => tab.id)).toContain('ai-logs')
    expect(tabsForRoute('/ai/tasks').map(tab => tab.id)).toContain('ai-tasks')
  })

  it('keeps nested legacy paths active in the matching tab', () => {
    expect(findTab('/rbac/roles/edit/1')?.id).toBe('rbac')
    expect(findTab('/ai/monitoring/details')?.id).toBe('ai-monitoring')
  })
})
