import { getJson, postJson } from '@/api/client'

export function useRegistration() {
  async function getDepartmentList() {
    return getJson('/api/department/list')
  }

  async function getDoctorListByDept(departmentId: string | number) {
    return getJson(`/api/doctor/list?departmentId=${departmentId}`)
  }

  async function getQueueEstimate(departmentId: string | number) {
    return getJson(`/api/registration/queue-estimate?departmentId=${departmentId}`)
  }

  async function createRegistration(data: Record<string, any>) {
    return postJson('/api/registration/create', data)
  }

  async function getRegistrationDetail(id: string | number) {
    return getJson(`/api/registration/detail/${id}`)
  }

  return { getDepartmentList, getDoctorListByDept, getQueueEstimate, createRegistration, getRegistrationDetail }
}
