import { getJson, postJson } from '@/api/client'

export function useRegistration() {
  async function getDepartmentList() {
    return getJson('/api/department/list')
  }

  async function getDoctorList(deptId?: string | number) {
    const query = deptId ? `?departmentId=${deptId}` : ''
    return getJson(`/api/doctor/list${query}`)
  }

  /** @deprecated 使用 getQueueEstimateByDoctor 替代，参数为 doctorId */
  async function getQueueEstimate(departmentId: string | number) {
    return getJson(`/api/registration/queue-estimate?departmentId=${departmentId}`)
  }

  /** 排队估算（对齐 handoff 文档：参数为 doctorId） */
  async function getQueueEstimateByDoctor(doctorId: string | number, visitDate: string, timeSlot: string) {
    return getJson(`/api/registration/queue-estimate?doctorId=${doctorId}&visitDate=${visitDate}&timeSlot=${timeSlot}`)
  }

  async function getDoctorListByDept(departmentId: string | number) {
    return getJson(`/api/doctor/list?departmentId=${departmentId}`)
  }

  async function createRegistration(data: Record<string, any>) {
    return postJson('/api/registration/create', data)
  }

  async function getRegistrationDetail(id: string | number) {
    return getJson(`/api/registration/detail/${id}`)
  }

  return { getDepartmentList, getDoctorList, getDoctorListByDept, getQueueEstimate, getQueueEstimateByDoctor, createRegistration, getRegistrationDetail }
}
