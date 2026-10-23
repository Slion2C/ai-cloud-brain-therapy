// @vitest-environment happy-dom
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'
import NotFoundView from '@/views/NotFoundView.vue'

// ============================================================
//  Auth Views
// ============================================================

describe('LoginView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/auth/LoginView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('RegisterView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/auth/RegisterView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('NotFoundView.vue', () => {
  it('renders 404 message', () => {
    const wrapper = mount(NotFoundView)
    expect(wrapper.text()).toContain('404')
    expect(wrapper.text()).toContain('页面未找到')
  })

  it('has router-link to home page', () => {
    const wrapper = mount(NotFoundView, {
      global: {
        stubs: { 'router-link': RouterLinkStub }
      }
    })
    const link = wrapper.findComponent(RouterLinkStub)
    expect(link.exists()).toBe(true)
    expect(link.props('to')).toBe('/')
  })
})

// ============================================================
//  Home View
// ============================================================

describe('HomeView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/home/HomeView.vue')
    expect(mod.default).toBeDefined()
  })
})

// ============================================================
//  Triage Views
// ============================================================

describe('TriageView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/triage/TriageView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('TriageResultView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/triage/TriageResultView.vue')
    expect(mod.default).toBeDefined()
  })
})

// ============================================================
//  Registration Views
// ============================================================

describe('RegistrationView.vue', () => {
  beforeEach(() => {
    sessionStorage.clear()
  })

  it('can be imported', async () => {
    const mod = await import('@/views/registration/RegistrationView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('RegistrationDetailView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/registration/RegistrationDetailView.vue')
    expect(mod.default).toBeDefined()
  })
})

// ============================================================
//  Records Views
// ============================================================

describe('RecordsView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/records/RecordsView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('MedicalRecordsView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/records/MedicalRecordsView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('PrescriptionsView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/records/PrescriptionsView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('TestResultsView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/records/TestResultsView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('isChestCtExam', () => {
  it('accepts the real inspection-service category', async () => {
    const { isChestCtExam } = await import('@/utils/examResults')
    expect(isChestCtExam({ examItem: '胸部 CT', examType: '影像检查' })).toBe(true)
  })

  it('accepts the CT protocol returned by seeded and real reports', async () => {
    const { isChestCtExam } = await import('@/utils/examResults')
    expect(isChestCtExam({ examItem: '胸部CT', examType: 'CT平扫' })).toBe(true)
  })

  it('does not route non-chest exams to the lesion endpoint', async () => {
    const { isChestCtExam } = await import('@/utils/examResults')
    expect(isChestCtExam({ examItem: '头颅 CT', examType: '影像检查' })).toBe(false)
    expect(isChestCtExam({ examItem: '胸部 CT', examType: '检验' })).toBe(false)
  })
})

describe('Lesion3DView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/components/records/Lesion3DView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('RecommendationsView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/records/RecommendationsView.vue')
    expect(mod.default).toBeDefined()
  })
})

// ============================================================
//  Profile Views
// ============================================================

describe('ProfileView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/profile/ProfileView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('HealthTrendsView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/profile/HealthTrendsView.vue')
    expect(mod.default).toBeDefined()
  })
})

describe('LifestyleView.vue', () => {
  it('can be imported', async () => {
    const mod = await import('@/views/profile/LifestyleView.vue')
    expect(mod.default).toBeDefined()
  })
})
