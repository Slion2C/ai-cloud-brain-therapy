import { describe, expect, it } from 'vitest'
import { adminDomains, findDomain, findTab, tabsForRoute } from '@/config/navigation'

describe('admin navigation work domains', () => {
  it('exposes six work domains with teaching after the workbench', () => {
    expect(adminDomains.map(domain => domain.id)).toEqual(['workbench', 'teaching', 'people', 'clinical', 'devices', 'governance'])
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

describe('teaching domain', () => {
  it('holds overview, cases, invites and students', () => {
    expect(tabsForRoute('/teaching').map(tab => tab.to)).toEqual(['/teaching', '/teaching/cases', '/teaching/invites', '/teaching/students'])
    expect(findDomain('/teaching')).toBe('teaching')
    expect(findDomain('/teaching/students')).toBe('teaching')
    expect(findTab('/teaching/students')?.id).toBe('teaching-students')
    expect(findTab('/teaching')?.id).toBe('teaching-overview')
  })

  it('no longer lists students under people', () => {
    expect(adminDomains.find(domain => domain.id === 'people')?.tabs.map(tab => tab.id)).not.toContain('students')
  })
})
