import type { Department, Doctor, QueueEstimate, RegistrationInfo, RegistrationDetail, Schedule } from '@/types'
import { getJson, postJson } from '@/api/client'

export function useRegistration() {
  async function getDepartmentList(): Promise<Department[]> {
    return getJson('/api/department/list')
  }

  async function getSchedules(departmentId: string | number, visitDate: string): Promise<Schedule[]> {
    return getJson(`/api/registration/schedules?departmentId=${departmentId}&visitDate=${encodeURIComponent(visitDate)}`)
  }

  async function getDoctorList(departmentId?: string | number): Promise<Doctor[]> {
    if (departmentId) {
      return getJson(`/api/doctor/list?departmentId=${departmentId}`)
    }
    return getJson('/api/doctor/list')
  }

  async function getQueueEstimate(doctorId: string | number, visitDate: string, timeSlot: string): Promise<QueueEstimate> {
    return getJson(`/api/registration/queue-estimate?doctorId=${doctorId}&visitDate=${encodeURIComponent(visitDate)}&timeSlot=${encodeURIComponent(timeSlot)}`)
  }

  async function createRegistration(data: Record<string, any>): Promise<RegistrationInfo> {
    return postJson('/api/registration/create', data)
  }

  async function getRegistrationDetail(id: string | number): Promise<RegistrationDetail> {
    return getJson(`/api/registration/detail/${id}`)
  }

  async function getRegistrationList(): Promise<RegistrationInfo[]> {
    return getJson('/api/registration/list')
  }

  async function cancelRegistration(registrationId: string | number) {
    return postJson('/api/registration/cancel', { registrationId })
  }

  return {
    getDepartmentList,
    getSchedules,
    getDoctorList,
    getQueueEstimate,
    createRegistration,
    getRegistrationDetail,
    getRegistrationList,
    cancelRegistration,
  }
}
