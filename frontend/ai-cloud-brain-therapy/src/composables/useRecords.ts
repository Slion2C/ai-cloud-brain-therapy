import { getJson, postJson } from '@/api/client'

export function useRecords() {
  async function getRegistrationList() {
    return getJson('/api/registration/list')
  }

  async function cancelRegistration(registrationId: string | number) {
    return postJson('/api/registration/cancel', { registrationId })
  }

  async function getMedicalRecordList() {
    return getJson('/api/medical-record/list')
  }

  async function getMedicalRecordDetail(id: string | number) {
    return getJson(`/api/medical-record/detail/${id}`)
  }

  async function getPrescriptionList() {
    return getJson('/api/prescription/list')
  }

  async function getPrescriptionDetail(id: string | number) {
    return getJson(`/api/prescription/detail/${id}`)
  }

  async function getExamResultList() {
    return getJson('/api/exam-result/list')
  }

  async function getLabResultList() {
    return getJson('/api/lab-result/list')
  }

  async function getLabResultDetail(id: string | number) {
    return getJson(`/api/lab-result/detail/${id}`)
  }

  async function getExamResultDetail(id: string | number) {
    return getJson(`/api/exam-result/detail/${id}`)
  }

  return {
    getRegistrationList, cancelRegistration,
    getMedicalRecordList, getMedicalRecordDetail,
    getPrescriptionList, getPrescriptionDetail,
    getExamResultList, getLabResultList,
    getLabResultDetail, getExamResultDetail,
  }
}
