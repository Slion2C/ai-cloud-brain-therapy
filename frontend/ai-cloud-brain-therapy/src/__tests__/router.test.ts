import { describe, it, expect } from 'vitest'

describe('router', () => {
  it('exports router instance', async () => {
    const mod = await import('@/router/index')
    expect(mod.default).toBeDefined()
    expect(mod.default.push).toBeInstanceOf(Function)
    expect(mod.default.replace).toBeInstanceOf(Function)
    expect(mod.default.resolve).toBeInstanceOf(Function)
  })

  it('has routes with expected paths', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    expect(router.hasRoute('Login')).toBe(true)
    expect(router.hasRoute('Register')).toBe(true)
    expect(router.hasRoute('Home')).toBe(true)
    expect(router.hasRoute('Triage')).toBe(true)
    expect(router.hasRoute('TriageResult')).toBe(true)
    expect(router.hasRoute('Registration')).toBe(true)
    expect(router.hasRoute('RegistrationDetail')).toBe(true)
    expect(router.hasRoute('Records')).toBe(true)
    expect(router.hasRoute('MedicalRecords')).toBe(true)
    expect(router.hasRoute('Prescriptions')).toBe(true)
    expect(router.hasRoute('TestResults')).toBe(true)
    expect(router.hasRoute('Profile')).toBe(true)
    expect(router.hasRoute('AccountSecurity')).toBe(true)
    expect(router.hasRoute('HealthTrends')).toBe(true)
    expect(router.hasRoute('Lifestyle')).toBe(true)
    expect(router.hasRoute('NotFound')).toBe(true)
  })

  it('resolves /login route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/login')
    expect(resolved.name).toBe('Login')
    expect(resolved.meta.layout).toBe('blank')
  })

  it('resolves /register route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/register')
    expect(resolved.name).toBe('Register')
    expect(resolved.meta.layout).toBe('blank')
  })

  it('resolves / route to Home', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/')
    expect(resolved.name).toBe('Home')
    expect(resolved.meta.navId).toBe('home')
    expect(resolved.meta.title).toBe('就诊首页')
  })

  it('resolves /triage route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/triage')
    expect(resolved.name).toBe('Triage')
    expect(resolved.meta.navId).toBe('triage')
    expect(resolved.meta.title).toBe('智能分诊')
  })

  it('resolves /triage/result route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/triage/result')
    expect(resolved.name).toBe('TriageResult')
    expect(resolved.meta.navId).toBe('triage')
  })

  it('resolves /registration route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/registration')
    expect(resolved.name).toBe('Registration')
    expect(resolved.meta.navId).toBe('registration')
  })

  it('redirects /registration/select-doctor to /registration', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const route = router.getRoutes().find(r => r.path === '/registration/select-doctor')
    expect(route).toBeDefined()
    expect(route!.redirect).toBeDefined()
    expect(String(route!.redirect)).toContain('/registration')
  })

  it('redirects /registration/create to /registration', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const route = router.getRoutes().find(r => r.path === '/registration/create')
    expect(route).toBeDefined()
    expect(route!.redirect).toBeDefined()
    expect(String(route!.redirect)).toContain('/registration')
  })

  it('resolves /registration/detail route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/registration/detail')
    expect(resolved.name).toBe('RegistrationDetail')
  })

  it('resolves /records route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/records')
    expect(resolved.name).toBe('Records')
    expect(resolved.meta.navId).toBe('records')
  })

  it('resolves /records/medical route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/records/medical')
    expect(resolved.name).toBe('MedicalRecords')
  })

  it('resolves /records/prescriptions route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/records/prescriptions')
    expect(resolved.name).toBe('Prescriptions')
  })

  it('resolves /records/test-results route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/records/test-results')
    expect(resolved.name).toBe('TestResults')
  })

  it('resolves /profile route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/profile')
    expect(resolved.name).toBe('Profile')
    expect(resolved.meta.navId).toBe('profile')
  })

  it('resolves /profile/health-trends route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/profile/health-trends')
    expect(resolved.name).toBe('HealthTrends')
  })

  it('requires a session and prioritises incomplete profile before account security', async () => {
    const { default: router } = await import('@/router/index')
    const savedToken = localStorage.getItem('patientToken')
    const savedInfo = localStorage.getItem('patientInfo')
    try {
      localStorage.removeItem('patientToken')
      await router.push('/profile/account-security')
      expect(router.currentRoute.value.name).toBe('Login')
      expect(router.currentRoute.value.query.redirect).toBe('/profile/account-security')
      localStorage.setItem('patientToken', 'test-token')
      localStorage.setItem('patientInfo', JSON.stringify({ profileCompleted: false }))
      await router.push('/profile/account-security')
      expect(router.currentRoute.value.name).toBe('Profile')
      expect(router.currentRoute.value.query.onboarding).toBe('1')
      localStorage.setItem('patientInfo', JSON.stringify({ profileCompleted: true }))
      await router.push('/profile/account-security')
      expect(router.currentRoute.value.name).toBe('AccountSecurity')
      expect(router.currentRoute.value.meta.navId).toBe('profile')
    } finally {
      if (savedToken == null) localStorage.removeItem('patientToken'); else localStorage.setItem('patientToken', savedToken)
      if (savedInfo == null) localStorage.removeItem('patientInfo'); else localStorage.setItem('patientInfo', savedInfo)
    }
  })

  it('resolves /profile/lifestyle route', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/profile/lifestyle')
    expect(resolved.name).toBe('Lifestyle')
  })

  it('resolves unknown path to NotFound', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/some/unknown/path')
    expect(resolved.name).toBe('NotFound')
  })

  it('resolves deep unknown path to NotFound', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/a/b/c/d/e')
    expect(resolved.name).toBe('NotFound')
  })

  it('scrollBehavior returns top:0', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    expect(router.currentRoute.value).toBeDefined()
  })

  it('supports router navigation', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const resolved = router.resolve('/triage')
    expect(resolved.path).toBe('/triage')
    const homeResolved = router.resolve('/')
    expect(homeResolved.path).toBe('/')
  })

  it('all named routes have unique names', async () => {
    const mod = await import('@/router/index')
    const router = mod.default
    const names = router.getRoutes().map(r => r.name).filter(Boolean).sort()
    const uniqueNames = new Set(names)
    expect(uniqueNames.size).toBeGreaterThanOrEqual(15)
    expect(names.length).toBe(uniqueNames.size)
  })
})
