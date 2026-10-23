import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const doctorApi = vi.hoisted(() => ({
  clearDoctorSession: vi.fn(),
  DOCTOR_INFO_EVENT: 'doctor-info-changed',
  fetchDoctorProfessionalProfile: vi.fn(),
  fetchDoctorRoleStatistics: vi.fn(),
  fetchDoctorTodaySchedule: vi.fn(),
  getDoctorInfo: vi.fn(),
  updateDoctorInfo: vi.fn(),
}))
const trainingApi = vi.hoisted(() => ({
  fetchStudentProfile: vi.fn(),
  updateStudentProfile: vi.fn(),
  listTrainingCases: vi.fn(),
  fetchLeaderboard: vi.fn(),
  fetchStudyReport: vi.fn(),
}))

vi.mock('@/api/client', () => doctorApi)
vi.mock('@/composables/useTraining', () => trainingApi)
vi.mock('@/composables/useRole', () => ({ useRole: () => ({ currentRole: { value: 'student' } }) }))
vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() }),
}))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: vi.fn() } }))

import ProfileView from '@/views/ProfileView.vue'

const student = { id: 5, username: 'S05', name: 'S05', roleId: 'student', roleName: '实训学生', departmentName: '', title: '', linkedDoctorId: 0, enabled: true }

function render() {
  return mount(ProfileView, {
    global: {
      stubs: {
        RouterLink: { props: ['to'], template: '<a :href="typeof to === \'string\' ? to : to.path"><slot /></a>' },
        'el-skeleton': true,
      },
    },
  })
}

describe('ProfileView student dashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    doctorApi.getDoctorInfo.mockReturnValue(student)
    trainingApi.fetchStudentProfile.mockResolvedValue({ username: 'S05', displayName: '小白' })
    trainingApi.listTrainingCases.mockResolvedValue([
      { id: 11, title: '进行中的胸部案例', caseType: 'STAGED', attemptStatus: 'IN_PROGRESS', submittedAt: null, scoreRate: null, points: null, difficulty: 3 },
      { id: 12, title: '已完成的检验案例', caseType: 'LAB_READING', attemptStatus: 'SUBMITTED', submittedAt: '2026-09-30T10:00:00', scoreRate: 0.8, points: 48, difficulty: 2 },
    ])
    trainingApi.fetchLeaderboard.mockResolvedValue({ me: { rank: 4, points: 48, solved: 1, avgRate: 0.8 }, ranking: [], tracks: [] })
    trainingApi.fetchStudyReport.mockResolvedValue({ stats: { submitted: 1, avgRate: 0.8 }, recommendations: [], content: null })
  })

  it('renders the student identity, learning metrics and continues an in-progress case', async () => {
    const wrapper = render()
    await flushPromises()

    expect(wrapper.find('h1').text()).toBe('学生个人中心')
    expect(wrapper.find('#student-identity-title').text()).toBe('小白')
    expect(wrapper.find('.student-metrics').text()).toContain('第 4 名')
    expect(wrapper.find('.student-metrics').text()).toContain('48')
    expect(wrapper.find('.continue-content h3').text()).toBe('进行中的胸部案例')
    expect(wrapper.find('.panel-action').attributes('href')).toBe('/training/staged/11')
    expect(wrapper.findAll('.recent-row')).toHaveLength(1)
    expect(doctorApi.fetchDoctorRoleStatistics).not.toHaveBeenCalled()
    expect(doctorApi.fetchDoctorProfessionalProfile).not.toHaveBeenCalled()
    expect(doctorApi.fetchDoctorTodaySchedule).not.toHaveBeenCalled()
  })

  it('falls back to a recommended case and shows empty ranking state', async () => {
    trainingApi.listTrainingCases.mockResolvedValue([])
    trainingApi.fetchLeaderboard.mockResolvedValue({ me: { rank: null, points: 0, solved: 0, avgRate: null }, ranking: [], tracks: [] })
    trainingApi.fetchStudyReport.mockResolvedValue({
      stats: { submitted: 0, avgRate: null },
      recommendations: [{ id: 18, title: '推荐的心电图案例', caseType: 'EXAM_FINDINGS', difficulty: 4 }],
      content: null,
    })
    const wrapper = render()
    await flushPromises()

    expect(wrapper.find('.continue-content h3').text()).toBe('推荐的心电图案例')
    expect(wrapper.find('.continue-content').text()).toContain('推荐练习')
    expect(wrapper.find('.student-metrics').text()).toContain('未上榜')
    expect(wrapper.find('.panel-empty').text()).toContain('还没有完成记录')
  })

  it('keeps the page usable when a dashboard module fails', async () => {
    trainingApi.fetchLeaderboard.mockRejectedValue(new Error('排行榜暂不可用'))
    trainingApi.fetchStudyReport.mockRejectedValue(new Error('报告暂不可用'))
    const wrapper = render()
    await flushPromises()

    expect(wrapper.find('#student-identity-title').text()).toBe('小白')
    expect(wrapper.find('.student-metrics').text()).toContain('未上榜')
    expect(wrapper.find('.link-list').text()).toContain('报告数据暂不可用')
    expect(wrapper.find('.continue-content').exists()).toBe(true)
  })
})
