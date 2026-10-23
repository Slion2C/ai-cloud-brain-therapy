import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import router from '@/router'
import { resolveLoginRedirect, resolveRoleGuardRedirect } from '@/router/roleRouting'

describe('role route guard', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(async () => {
    localStorage.clear()
    await router.push('/login')
  })

  it('does not carry an outpatient redirect into an exam or lab login', () => {
    expect(resolveLoginRedirect('exam', '/patient-list')).toBe('/exam-workbench')
    expect(resolveLoginRedirect('lab', '/patient-list')).toBe('/lab-workbench')
    expect(resolveLoginRedirect('student', '/patient-list')).toBe('/training')
  })

  it('keeps students out of clinical routes', () => {
    expect(resolveRoleGuardRedirect('student', ['doctor'])).toBe('/training')
    expect(resolveRoleGuardRedirect('student', ['student'])).toBeUndefined()
  })

  it('keeps a doctor deep link after login', () => {
    expect(resolveLoginRedirect('doctor', '/patient-list')).toBe('/patient-list')
    expect(resolveLoginRedirect('doctor', '')).toBe('/workbench')
  })

  it('redirects role-protected routes to the matching workbench', () => {
    expect(resolveRoleGuardRedirect('exam', ['doctor'])).toBe('/exam-workbench')
    expect(resolveRoleGuardRedirect('lab', ['doctor'])).toBe('/lab-workbench')
    expect(resolveRoleGuardRedirect('pharmacy', ['doctor'])).toBe('/pharmacy-workbench')
    expect(resolveRoleGuardRedirect('doctor', ['doctor'])).toBeUndefined()
  })
})
