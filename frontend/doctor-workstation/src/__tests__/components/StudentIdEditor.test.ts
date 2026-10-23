import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const api = vi.hoisted(() => ({ fetchStudentProfile: vi.fn(), updateStudentProfile: vi.fn() }))
vi.mock('@/composables/useTraining', () => api)

import StudentIdEditor from '@/components/training/StudentIdEditor.vue'
import { DOCTOR_INFO_EVENT, getDoctorInfo } from '@/api/client'

describe('StudentIdEditor', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.setItem('doctorInfo', JSON.stringify({ username: 'S05', name: 'S05', roleId: 'student' }))
    api.fetchStudentProfile.mockResolvedValue({ username: 'S05', displayName: 'S05' })
  })

  it('shows the login number as fixed and saves a new display ID into the session', async () => {
    const w = mount(StudentIdEditor)
    await flushPromises()
    expect(w.find('.current').text()).toContain('登录账号 S05（不可修改）')
    const input = w.find('#student-id-input')
    expect(w.find('label[for=student-id-input]').exists()).toBe(true)
    expect(w.find('.save').attributes('disabled')).toBeDefined()   // nothing changed yet

    const heard = vi.fn()
    window.addEventListener(DOCTOR_INFO_EVENT, heard)
    api.updateStudentProfile.mockResolvedValue({ username: 'S05', displayName: '小白_2026' })
    await input.setValue(' 小白_2026 ')
    await w.find('form').trigger('submit')
    await flushPromises()
    window.removeEventListener(DOCTOR_INFO_EVENT, heard)

    expect(api.updateStudentProfile).toHaveBeenCalledWith('小白_2026')
    expect(w.find('#student-id-status').text()).toContain('已保存')
    expect(w.find('.current strong').text()).toBe('小白_2026')
    expect(getDoctorInfo()).toMatchObject({ username: 'S05', name: '小白_2026' })
    expect(heard).toHaveBeenCalledTimes(1)
  })

  it('rejects a bad format locally and shows server errors', async () => {
    const w = mount(StudentIdEditor)
    await flushPromises()
    await w.find('#student-id-input').setValue('a b')
    await w.find('form').trigger('submit')
    expect(api.updateStudentProfile).not.toHaveBeenCalled()
    expect(w.find('#student-id-status').text()).toContain('2 到 16 位')
    expect(w.find('#student-id-input').attributes('aria-invalid')).toBe('true')

    api.updateStudentProfile.mockRejectedValue(new Error('该学生ID已被使用，请换一个'))
    await w.find('#student-id-input').setValue('S06')
    await w.find('form').trigger('submit')
    await flushPromises()
    expect(w.find('#student-id-status').text()).toBe('该学生ID已被使用，请换一个')
    expect(getDoctorInfo()?.name).toBe('S05')
  })
})
