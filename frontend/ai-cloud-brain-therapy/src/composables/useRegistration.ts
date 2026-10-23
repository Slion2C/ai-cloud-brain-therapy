import type { Department, Doctor, QueueEstimate, RegistrationInfo, RegistrationDetail, Schedule } from '@/types'
import { apiRequest, getJson, postJson } from '@/api/client'

type RegistrationPayload = RegistrationInfo & RegistrationDetail & { timeSlot?: string; statusLabel?: string; floor?: string; room?: string }
export function normalizeRegistration(data: RegistrationPayload): RegistrationPayload {
  return { ...data, visitTime: data.visitTime || data.timeSlot || '', statusText: data.statusText || data.statusLabel || data.status,
    clinicRoom: data.clinicRoom || [data.floor, data.room].filter(Boolean).join(' · ') }
}

export function useRegistration() {
  async function getDepartmentList(): Promise<Department[]> {
    const list: Array<Department & { departmentId?: number }> = await getJson('/api/department/list')
    return list.map(item => ({ ...item, id: item.id ?? item.departmentId! }))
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
    return normalizeRegistration(await postJson('/api/registration/create', data))
  }

  async function getRegistrationDetail(id: string | number): Promise<RegistrationDetail> {
    return normalizeRegistration(await getJson(`/api/registration/detail/${id}`))
  }

  async function getRegistrationList(): Promise<RegistrationInfo[]> {
    const list: RegistrationPayload[] = await getJson('/api/registration/list')
    return list.map(normalizeRegistration)
  }

  async function cancelRegistration(registrationId: string | number) {
    return postJson('/api/registration/cancel', { registrationId })
  }

  async function checkInRegistration(registrationId: string | number) {
    return postJson(`/api/registration/${encodeURIComponent(registrationId)}/check-in`)
  }

  async function rescheduleRegistration(registrationId: string | number, data: { visitDate: string; timeSlot: string; scheduleId?: number; slotId?: number }) {
    return apiRequest(`/api/registration/${encodeURIComponent(registrationId)}/reschedule`, { method: 'PUT', body: JSON.stringify(data) })
  }

  async function getRegistrationQueue(registrationId: string | number): Promise<RegistrationDetail> {
    return normalizeRegistration(await getJson(`/api/registration/${encodeURIComponent(registrationId)}/queue`))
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
    checkInRegistration, rescheduleRegistration,
    getRegistrationQueue,
  }
}
