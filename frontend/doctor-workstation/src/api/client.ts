// @ts-nocheck
import { config } from '@/config'
import { getMockHandler } from './mockHandlers'

const API_BASE_URL = config.apiBaseUrl
const CURRENT_PATIENT_KEY = 'doctorCurrentPatient'

export function getDoctorToken() {
  return localStorage.getItem('doctorToken') || ''
}

export function getDoctorInfo() {
  const raw = localStorage.getItem('doctorInfo')
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

export function saveDoctorSession(payload) {
  localStorage.setItem('doctorToken', payload.token)
  localStorage.setItem('doctorInfo', JSON.stringify(payload.doctor))
  localStorage.setItem('doctorRoleId', payload.doctor.roleId)
}

export function clearDoctorSession() {
  localStorage.removeItem('doctorToken')
  localStorage.removeItem('doctorInfo')
  localStorage.removeItem('doctorRoleId')
  clearCurrentPatientContext()
}

export function getCurrentPatientContext() {
  const raw = sessionStorage.getItem(CURRENT_PATIENT_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

export function saveCurrentPatientContext(patient) {
  if (!patient?.registrationId || !patient?.patientId) return
  const context = {
    registrationId: patient.registrationId,
    patientId: patient.patientId,
    patientName: patient.patientName || patient.name || '',
    registrationNo: patient.registrationNo || '',
  }
  sessionStorage.setItem(CURRENT_PATIENT_KEY, JSON.stringify(context))
  window.dispatchEvent(new CustomEvent('doctor-current-patient-changed', { detail: context }))
}

export function clearCurrentPatientContext() {
  sessionStorage.removeItem(CURRENT_PATIENT_KEY)
  window.dispatchEvent(new CustomEvent('doctor-current-patient-changed', { detail: null }))
}

export async function apiRequest(path, options = {}) {
  // Mock 拦截器
  if (config.useMock) {
    const method = (options.method || 'GET').toUpperCase()
    const handler = getMockHandler(method, path)
    if (handler) {
      const body = options.body ? JSON.parse(options.body) : undefined
      const result = await handler(body)
      return result.data
    }
    console.warn(`[Mock] 未注册处理器: ${method} ${path}，返回空数据`)
    return null
  }

  const headers = {
    'Content-Type': 'application/json',
    ...(options.headers || {}),
  }
  const token = getDoctorToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
  })
  const body = await response.json().catch(() => null)
  if (!response.ok || (body && body.code && body.code !== 200)) {
    const message = body?.message || `璇锋眰澶辫触锛?{response.status}`
    throw new Error(message)
  }
  return body?.data
}

export function doctorLogin(username, password) {
  return apiRequest('/api/doctor/login', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
    headers: {},
  })
}

export function fetchDoctorWorkbench(roleId) {
  const query = roleId ? `?roleId=${encodeURIComponent(roleId)}` : ''
  return apiRequest(`/api/doctor/workbench${query}`)
}

export function fetchDoctorPatientQueue() {
  return apiRequest('/api/registration/doctor/list')
}

export function fetchDoctorPatientDetail(registrationId) {
  return apiRequest(`/api/registration/doctor/detail/${encodeURIComponent(registrationId)}`)
}

export function completeDoctorVisit(registrationId) {
  return apiRequest('/api/registration/doctor/complete', {
    method: 'POST',
    body: JSON.stringify({ registrationId }),
  })
}

export function saveConsultation(payload) {
  return apiRequest('/api/consultation/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function generateMedicalRecord(consultationId) {
  return apiRequest('/api/medical-record/generate', {
    method: 'POST',
    body: JSON.stringify({ consultationId }),
  })
}

export function saveMedicalRecord(payload) {
  return apiRequest('/api/medical-record/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorMedicalRecords(patientId) {
  return apiRequest(`/api/medical-record/doctor/list?patientId=${encodeURIComponent(patientId)}`)
}

export function fetchDoctorMedicalRecordDetail(recordId) {
  return apiRequest(`/api/medical-record/doctor/detail/${encodeURIComponent(recordId)}`)
}

export function checkPrescription(payload) {
  return apiRequest('/api/prescription/check', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function createPrescription(payload) {
  return apiRequest('/api/prescription/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorPrescriptionDetail(prescriptionId) {
  return apiRequest(`/api/prescription/doctor/detail/${encodeURIComponent(prescriptionId)}`)
}

export function fetchExamItems() {
  return apiRequest('/api/exam-item/list')
}

export function fetchLabItems() {
  return apiRequest('/api/lab-item/list')
}

export function createExamOrder(payload) {
  return apiRequest('/api/exam-order/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function createLabOrder(payload) {
  return apiRequest('/api/lab-order/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorExamOrders(patientId) {
  const query = patientId ? `?patientId=${encodeURIComponent(patientId)}` : ''
  return apiRequest(`/api/exam-order/doctor/list${query}`)
}

export function fetchDoctorExamResults(params = {}) {
  const query = new URLSearchParams()
  if (params.patientId) query.set('patientId', params.patientId)
  if (params.registrationId) query.set('registrationId', params.registrationId)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest(`/api/exam-order/doctor/result-list${suffix}`)
}

export function fetchExamDoctorOrders(params = {}) {
  const query = new URLSearchParams()
  if (params.status) query.set('status', params.status)
  if (params.keyword) query.set('keyword', params.keyword)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest(`/api/exam-order/exam-doctor/list${suffix}`)
}

export function fetchExamDoctorOrderDetail(orderId) {
  return apiRequest(`/api/exam-order/exam-doctor/detail/${encodeURIComponent(orderId)}`)
}

export function startExamOrder(orderId) {
  return apiRequest('/api/exam-order/exam-doctor/start', {
    method: 'POST',
    body: JSON.stringify({ orderId }),
  })
}

export function completeExamOrder(payload) {
  return apiRequest('/api/exam-order/exam-doctor/complete', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function interpretExamResult(payload) {
  return apiRequest('/api/exam-order/exam-doctor/ai-interpret', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorLabOrders(patientId) {
  const query = patientId ? `?patientId=${encodeURIComponent(patientId)}` : ''
  return apiRequest(`/api/lab-order/doctor/list${query}`)
}

export function fetchDoctorLabResults(params = {}) {
  const query = new URLSearchParams()
  if (params.patientId) query.set('patientId', params.patientId)
  if (params.registrationId) query.set('registrationId', params.registrationId)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest(`/api/lab-order/doctor/result-list${suffix}`)
}

export function fetchLabDoctorOrders(params = {}) {
  const query = new URLSearchParams()
  if (params.status) query.set('status', params.status)
  if (params.keyword) query.set('keyword', params.keyword)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest(`/api/lab-order/lab-doctor/list${suffix}`)
}

export function fetchLabDoctorOrderDetail(orderId) {
  return apiRequest(`/api/lab-order/lab-doctor/detail/${encodeURIComponent(orderId)}`)
}

export function startLabOrder(orderId) {
  return apiRequest('/api/lab-order/lab-doctor/start', {
    method: 'POST',
    body: JSON.stringify({ orderId }),
  })
}

export function completeLabOrder(payload) {
  return apiRequest('/api/lab-order/lab-doctor/complete', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function interpretLabResult(payload) {
  return apiRequest('/api/lab-order/lab-doctor/ai-interpret', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyDispenseList(keyword) {
  const query = keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''
  return apiRequest(`/api/pharmacy/dispense/list${query}`)
}

export function confirmPharmacyDispense(prescriptionId) {
  return apiRequest('/api/pharmacy/dispense/confirm', {
    method: 'POST',
    body: JSON.stringify({ prescriptionId }),
  })
}

export function fetchPharmacyReturnList(keyword) {
  const query = keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''
  return apiRequest(`/api/pharmacy/return/list${query}`)
}

export function confirmPharmacyReturn(prescriptionId, reason) {
  return apiRequest('/api/pharmacy/return/confirm', {
    method: 'POST',
    body: JSON.stringify({ prescriptionId, reason }),
  })
}

export function fetchPharmacyInventory() {
  return apiRequest('/api/pharmacy/inventory/list')
}

export function updatePharmacyInventory(payload) {
  return apiRequest('/api/pharmacy/inventory/update', {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyTransactions(type) {
  const query = type && type !== 'ALL' ? `?type=${encodeURIComponent(type)}` : ''
  return apiRequest(`/api/pharmacy/transaction/list${query}`)
}

export function fetchNotifications() {
  return apiRequest('/api/notifications')
}

export function markNotificationRead(notificationId) {
  return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, {
    method: 'POST'
  })
}
