import { config } from '@/config'
import { getMockHandler } from './mockHandlers'
import type {
  DoctorLoginRequest, DoctorLoginResponse,
  DoctorProfessionalProfile,
  DoctorScheduleItem,
  WorkbenchResponse, WorkbenchStats,
  TodayStatistics,
  QueuePatient,
  PatientDetailResponse,
  SaveConsultationRequest, SaveConsultationResponse,
  GenerateMedicalRecordRequest, GenerateMedicalRecordResponse,
  AttributeSegmentsRequest, AttributeSegmentsResponse,
  SaveMedicalRecordRequest, SaveMedicalRecordResponse,
  MedicalRecordItem, MedicalRecordDetail,
  PrescriptionCheckRequest, PrescriptionCheckResponse,
  PrescriptionCreateRequest, PrescriptionCreateResponse,
  PrescriptionGenerateRequest, PrescriptionGenerateResponse,
  PrescriptionDetailResponse,
  ExamItem, LabItem,
  ExamOrderItem, LabOrderItem,
  ExamResultItem, LabResultItem,
  CompleteVisitRequest, CompleteVisitResponse,
  ExamDoctorOrder, ExamDoctorOrderDetail,
  ExamDoctorStartResponse,
  ExamAiInterpretRequest, ExamAiInterpretResponse,
  ExamDoctorCompleteRequest, ExamDoctorCompleteResponse,
  LabDoctorOrder, LabDoctorOrderDetail,
  LabDoctorStartResponse,
  LabAiInterpretRequest, LabAiInterpretResponse,
  LabDoctorCompleteRequest, LabDoctorCompleteResponse,
  PharmacyDispensePrescription,
  PharmacyReturnPrescription,
  PharmacyConfirmRequest, PharmacyConfirmResponse,
  PharmacyReviewResponse,
  PharmacyBatchListResponse, PharmacyBatchSaveRequest,
  PharmacyBatchStatusRequest, PharmacyBatchStatusResponse,
  PharmacyBatchAdjustRequest, PharmacyBatchAdjustResponse,
  PharmacyInventoryItem,
  PharmacyInventoryUpdateRequest, PharmacyInventoryUpdateResponse,
  PharmacyTransaction,
  FunctionCallRequest, FunctionCallResponse,
  NotificationListResponse, MarkNotificationReadResponse, AsrConfigResponse,
  ExamAttachmentItem, ExamAttachmentPresignRequest, ExamAttachmentPresignResponse,
} from '@/types'
import type {
  CopilotAlertAckRequest,
  CopilotDraft,
  CopilotDraftRequest,
  CopilotSegmentRequest,
  CopilotSession,
  CopilotSessionRequest,
  TranscriptSegment,
} from '@/types/consultationCopilot'

// 应用部署在子路径下（如 /doctor/），跳转登录页需带上 base
const LOGIN_PATH = `${import.meta.env.BASE_URL.replace(/\/$/, '')}/login`
function redirectToLogin(): void {
  if (window.location.pathname !== LOGIN_PATH) window.location.href = LOGIN_PATH
}

const API_BASE_URL = config.apiBaseUrl
const CURRENT_PATIENT_KEY = 'doctorCurrentPatient'

// The gateway can briefly return an upstream error while the service registry
// and registration-service are coming back after a VM/container restart. GET
// requests are safe to retry; mutating requests must surface the error once so
// a transient network issue cannot duplicate a write.
const GET_RETRY_DELAYS_MS = [200, 400, 800] as const
const RETRYABLE_GET_STATUSES = new Set([502, 503, 504])

function waitForRetry(delayMs: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, delayMs))
}

async function fetchWithGetRetry(url: string, options: RequestInit): Promise<Response> {
  const method = (options.method || 'GET').toUpperCase()
  if (method !== 'GET') return fetch(url, options)

  for (let attempt = 0; ; attempt += 1) {
    try {
      const response = await fetch(url, options)
      const canRetry = RETRYABLE_GET_STATUSES.has(response.status)
      if (!canRetry || attempt >= GET_RETRY_DELAYS_MS.length) return response
      await waitForRetry(GET_RETRY_DELAYS_MS[attempt])
    } catch (error) {
      // A refused connection during startup is reported as TypeError by the
      // browser. Abort requests are deliberate and must not be retried.
      if (error instanceof DOMException && error.name === 'AbortError') throw error
      if (!(error instanceof TypeError) || attempt >= GET_RETRY_DELAYS_MS.length) throw error
      await waitForRetry(GET_RETRY_DELAYS_MS[attempt])
    }
  }
}

export async function labRequest<T>(route:string,body?:unknown,method?:string):Promise<T>{
  if(config.useMock)throw new Error('检验工作区需要真实后端，不提供模拟检验或AI结果')
  return apiRequest<T>(`/api/lab-order/lab-doctor/${route}`,{method:method||(body===undefined?'GET':'POST'),...(body===undefined?{}:{body:body instanceof FormData?body:JSON.stringify(body)})})
}
export function bodyMarkerRequest<T>(path:string, body?:unknown, method?:string):Promise<T>{
  return apiRequest<T>(path,{method:method||(body===undefined?'GET':'POST'),...(body===undefined?{}:{body:JSON.stringify(body)})})
}
export async function labTemplateDownload(profile:string,format:'xlsx'|'csv'):Promise<Blob>{
  if(config.useMock)throw new Error('模板下载需要真实后端')
  const response=await fetch(`${API_BASE_URL}/api/lab-order/lab-doctor/import-template?profile=${encodeURIComponent(profile)}&format=${format}`,{headers:{Authorization:`Bearer ${getDoctorToken()}`}})
  if(response.status===401){clearDoctorSession();throw new Error('登录已过期，请重新登录')}
  if(!response.ok){const body=await response.json().catch(()=>null);throw new Error(body?.message||'模板下载失败')}
  return response.blob()
}

export async function examArchiveRequest<T>(route: string, body?: unknown): Promise<T> {
  if (config.useMock) throw new Error('患者影像档案需要连接真实后端，不提供模拟患者或AI结果')
  return apiRequest<T>(`/api/exam-order/exam-doctor/archive/${route}`, body === undefined ? {} : { method: 'POST', body: JSON.stringify(body) })
}

// Uses the authenticated API wrapper. Mock mode deliberately cannot fabricate examination findings.
export async function examAiRequest<T>(orderId: number, route: string, body?: unknown): Promise<T> {
  if (config.useMock) throw new Error('模拟模式不提供检查AI识别，请连接后端或手工填写报告')
  return apiRequest<T>(`/api/exam-order/exam-doctor/ai/${orderId}/${route}`, body === undefined
    ? {} : body instanceof FormData
      ? { method: 'POST', body }
      : { method: 'POST', body: JSON.stringify(body) })
}

// ===== 实训模式 =====
export function trainingRequest<T>(route: string, body?: unknown, method?: string): Promise<T> {
  return apiRequest<T>(`/api/training/${route}`, { method: method || (body === undefined ? 'GET' : 'POST'), ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
}
export async function trainingCsvDownload(): Promise<Blob> {
  if (config.useMock) return new Blob([String.fromCharCode(0xFEFF) + '场次,案例编号\r\n'], { type: 'text/csv;charset=utf-8' })
  const response = await fetch(`${API_BASE_URL}/api/training/teacher/export.csv`, { headers: { Authorization: `Bearer ${getDoctorToken()}` } })
  if (response.status === 401) { clearDoctorSession(); throw new Error('登录已过期，请重新登录') }
  if (!response.ok) { const body = await response.json().catch(() => null); throw new Error(body?.message || '导出失败') }
  return response.blob()
}
export function studentRegister(payload: { username: string; password: string; inviteCode: string }): Promise<{ username: string }> {
  return apiRequest<{ username: string }>('/api/doctor/student-register', { method: 'POST', body: JSON.stringify(payload) })
}

export function getDoctorToken(): string {
  return localStorage.getItem('doctorToken') || ''
}

export function getDoctorInfo(): Record<string, any> | null {
  const raw = localStorage.getItem('doctorInfo')
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

export function saveDoctorSession(payload: { token: string; doctor: Record<string, any> }): void {
  const doctor: Record<string, any> = {
    ...payload.doctor,
    id: payload.doctor.id ?? payload.doctor.doctorAccountId,
  }
  localStorage.setItem('doctorToken', payload.token)
  localStorage.setItem('doctorInfo', JSON.stringify(doctor))
  localStorage.setItem('doctorRoleId', doctor.roleId)
}

/** Merges into the stored account and tells the shell (top bar name) to re-read it. */
export const DOCTOR_INFO_EVENT = 'doctor-info-changed'
export function updateDoctorInfo(patch: Record<string, any>): void {
  const current = getDoctorInfo()
  if (!current) return
  localStorage.setItem('doctorInfo', JSON.stringify({ ...current, ...patch }))
  window.dispatchEvent(new Event(DOCTOR_INFO_EVENT))
}

export function clearDoctorSession(): void {
  for (const key of Object.keys(sessionStorage)) {
    if (key.startsWith('exam-record-draft:')||key.startsWith('lab-record-draft:')||key.startsWith('exam-lesion-draft:')) sessionStorage.removeItem(key)
  }
  localStorage.removeItem('doctorToken')
  localStorage.removeItem('doctorInfo')
  localStorage.removeItem('doctorRoleId')
  clearCurrentPatientContext()
}

export function getCurrentPatientContext(): Record<string, any> | null {
  const raw = sessionStorage.getItem(CURRENT_PATIENT_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

export function saveCurrentPatientContext(patient: Record<string, any>): void {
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

export function clearCurrentPatientContext(): void {
  sessionStorage.removeItem(CURRENT_PATIENT_KEY)
  window.dispatchEvent(new CustomEvent('doctor-current-patient-changed', { detail: null }))
}

async function apiRequest<T = any>(path: string, options: RequestInit = {}): Promise<T> {
  // Mock 拦截器
  if (config.useMock) {
    const method = (options.method || 'GET').toUpperCase()
    const handler = getMockHandler(method, path)
    if (handler) {
      const body = options.body ? JSON.parse(options.body as string) : undefined
      const result = await handler(body)
      return result.data as T
    }
    console.warn(`[Mock] 未注册处理器: ${method} ${path}，返回空数据`)
    return null as unknown as T
  }

  const headers: Record<string, string> = {
    ...(options.body instanceof FormData?{}:{'Content-Type': 'application/json'}),
    ...(options.headers as Record<string, string> || {}),
  }
  const token = getDoctorToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  const response = await fetchWithGetRetry(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
  })

  const body = await response.json().catch(() => null)

  // 后端可能返回 HTTP 401 或 HTTP 200 + body.code === 401（如 token 过期）
  if (response.status === 401 || body?.code === 401) {
    clearDoctorSession()
    redirectToLogin()
    throw new Error(body?.message || '登录已过期，请重新登录')
  }

  if (!response.ok || (body && body.code && body.code !== 200)) {
    const message = body?.message || `请求失败: ${response.status}`
    throw new Error(message)
  }
  return body?.data as T
}

// ===== 认证 =====

export function doctorLogin(username: string, password: string): Promise<DoctorLoginResponse> {
  return apiRequest<DoctorLoginResponse>('/api/doctor/login', {
    method: 'POST',
    body: JSON.stringify({ username, password }),
    headers: {},
  })
}

// ===== 工作台 =====

export function fetchDoctorWorkbench(roleId?: string): Promise<WorkbenchResponse> {
  const query = roleId ? `?roleId=${encodeURIComponent(roleId)}` : ''
  return apiRequest<WorkbenchResponse>(`/api/doctor/workbench${query}`)
}

export function fetchDoctorTodayStatistics(): Promise<TodayStatistics> {
  // 门诊统计只属于门诊医生。检查、检验和药房账号使用各自工作台，
  // 不应为了通用首页请求一个必然返回 403 的门诊接口。
  if (!isOutpatientDoctorSession()) {
    return Promise.resolve({ pendingCount: 0, inProgressCount: 0, completedCount: 0, highRiskCount: 0 })
  }
  return apiRequest<TodayStatistics>('/api/doctor/today-statistics')
}

export function fetchDoctorRoleStatistics(roleId: string): Promise<TodayStatistics> {
  return apiRequest<WorkbenchStats & { inProgressCount?: number }>(`/api/doctor/today-statistics?roleId=${encodeURIComponent(roleId)}`).then((stats) => ({
    pendingCount: stats?.pendingCount ?? 0,
    // Older mock responses expose this metric; the current backend DTO does not.
    inProgressCount: stats?.inProgressCount ?? 0,
    completedCount: stats?.completedCount ?? 0,
    highRiskCount: stats?.highRiskCount ?? 0,
  }))
}

export function fetchDoctorProfessionalProfile(doctorId: number | string): Promise<DoctorProfessionalProfile> {
  return apiRequest<DoctorProfessionalProfile>(`/api/doctor/${encodeURIComponent(doctorId)}`)
}

// ===== 排班 =====

export function fetchDoctorTodaySchedule(): Promise<DoctorScheduleItem[]> {
  if (!isOutpatientDoctorSession()) {
    return Promise.resolve([])
  }
  return apiRequest<DoctorScheduleItem[]>('/api/doctor/my-schedule')
}

export function fetchDoctorPatientQueue(): Promise<QueuePatient[]> {
  if (!isOutpatientDoctorSession()) {
    return Promise.resolve([])
  }
  return apiRequest<QueuePatient[]>('/api/registration/doctor/list')
}

/**
 * Patients with a visit in the recent history window.  The history page uses
 * this endpoint so the live today's queue remains scoped to today's work.
 */
export function fetchDoctorPatientHistory(days = 7): Promise<QueuePatient[]> {
  if (!isOutpatientDoctorSession()) {
    return Promise.resolve([])
  }
  const windowDays = Math.max(1, Math.min(7, Math.trunc(Number(days) || 7)))
  return apiRequest<QueuePatient[]>(`/api/registration/doctor/history?days=${windowDays}`)
}

function isOutpatientDoctorSession(): boolean {
  const doctor = getDoctorInfo()
  const roleId = doctor?.roleId || localStorage.getItem('doctorRoleId')
  return roleId === 'doctor'
}

export function fetchDoctorPatientDetail(registrationId: number | string): Promise<PatientDetailResponse> {
  return apiRequest<PatientDetailResponse>(`/api/registration/doctor/detail/${encodeURIComponent(registrationId)}`)
}

// ===== 问诊 =====

export function saveConsultation(payload: SaveConsultationRequest): Promise<SaveConsultationResponse> {
  return apiRequest<SaveConsultationResponse>('/api/consultation/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchCurrentConsultation(registrationId: number | string): Promise<any> {
  return apiRequest<any>(`/api/consultation/current?registrationId=${encodeURIComponent(registrationId)}`)
}

// ===== AI 接诊副驾 =====

export function createCopilotSession(payload: CopilotSessionRequest): Promise<CopilotSession> {
  return apiRequest<CopilotSession>('/api/doctor/copilot/sessions', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchCopilotContext(registrationId: number | string): Promise<CopilotSession['context']> {
  return apiRequest<CopilotSession['context']>(`/api/doctor/copilot/context?registrationId=${encodeURIComponent(registrationId)}`)
}

export function appendCopilotSegment(payload: CopilotSegmentRequest): Promise<TranscriptSegment> {
  return apiRequest<TranscriptSegment>('/api/doctor/copilot/sessions/' + encodeURIComponent(payload.sessionId) + '/segments', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function updateCopilotSegment(payload: CopilotSegmentRequest & { segmentId: string }): Promise<TranscriptSegment> {
  return apiRequest<TranscriptSegment>(`/api/doctor/copilot/sessions/${encodeURIComponent(payload.sessionId)}/segments/${encodeURIComponent(payload.segmentId)}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function generateCopilotDraft(payload: CopilotDraftRequest): Promise<CopilotDraft> {
  return apiRequest<CopilotDraft>('/api/doctor/copilot/sessions/' + encodeURIComponent(payload.sessionId) + '/draft', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function confirmCopilotDraft(payload: CopilotDraftRequest): Promise<CopilotDraft> {
  return apiRequest<CopilotDraft>('/api/doctor/copilot/sessions/' + encodeURIComponent(payload.sessionId) + '/draft/confirm', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function acknowledgeCopilotAlert(payload: CopilotAlertAckRequest): Promise<CopilotSession> {
  return apiRequest<CopilotSession>('/api/doctor/copilot/sessions/' + encodeURIComponent(payload.sessionId) + '/alerts/' + encodeURIComponent(payload.alertId), {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

// ===== 病历 =====

export function generateMedicalRecord(payload: GenerateMedicalRecordRequest): Promise<GenerateMedicalRecordResponse> {
  return apiRequest<GenerateMedicalRecordResponse>('/api/medical-record/generate', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function attributeSegments(payload: AttributeSegmentsRequest): Promise<AttributeSegmentsResponse> {
  return apiRequest<AttributeSegmentsResponse>('/api/medical-record/attribute', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** An ICD-10 entry from the dictionary the administrator imported from the official file. */
export interface DiagnosisCode { codeSystem: string; code: string; name: string }

export function searchDiagnosisCodes(q: string): Promise<DiagnosisCode[]> {
  return apiRequest<DiagnosisCode[]>(`/api/medical-record/doctor/diagnosis-codes?q=${encodeURIComponent(q)}`)
}

export function saveMedicalRecord(payload: SaveMedicalRecordRequest): Promise<SaveMedicalRecordResponse> {
  return apiRequest<SaveMedicalRecordResponse>('/api/medical-record/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorMedicalRecords(patientId: number | string, registrationId?: number | string): Promise<MedicalRecordItem[]> {
  const query = new URLSearchParams({ patientId: String(patientId) })
  if (registrationId !== undefined && registrationId !== null) query.set('registrationId', String(registrationId))
  return apiRequest<MedicalRecordItem[]>(`/api/medical-record/doctor/list?${query}`)
}

export function fetchDoctorMedicalRecordDetail(recordId: number | string): Promise<MedicalRecordDetail> {
  return apiRequest<MedicalRecordDetail>(`/api/medical-record/doctor/detail/${encodeURIComponent(recordId)}`)
}

// ===== 处方 =====

export function checkPrescription(payload: PrescriptionCheckRequest): Promise<PrescriptionCheckResponse> {
  return apiRequest<PrescriptionCheckResponse>('/api/prescription/check', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function createPrescription(payload: PrescriptionCreateRequest): Promise<PrescriptionCreateResponse> {
  return apiRequest<PrescriptionCreateResponse>('/api/prescription/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function generatePrescription(payload: PrescriptionGenerateRequest): Promise<PrescriptionGenerateResponse> {
  return apiRequest<PrescriptionGenerateResponse>('/api/prescription/generate', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorPrescriptionDetail(prescriptionId: number | string): Promise<PrescriptionDetailResponse> {
  return apiRequest<PrescriptionDetailResponse>(`/api/prescription/doctor/detail/${encodeURIComponent(prescriptionId)}`)
}

export function fetchDoctorPrescriptionByRegistration(registrationId: number | string): Promise<PrescriptionDetailResponse | null> {
  return apiRequest<PrescriptionDetailResponse | null>(`/api/prescription/doctor/by-registration/${encodeURIComponent(registrationId)}`)
}

// ===== 检查/检验项目 =====

export function fetchExamItems(): Promise<ExamItem[]> {
  return apiRequest<ExamItem[]>('/api/exam-item/list')
}

export function fetchLabItems(): Promise<LabItem[]> {
  return apiRequest<LabItem[]>('/api/lab-item/list')
}

// ===== 检查/检验申请 =====

export function createExamOrder(payload: {
  registrationId: number
  patientId: number
  itemIds: number[]
  clinicalDiagnosis: string
  purpose: string
  remark?: string
}): Promise<ExamOrderItem[]> {
  return apiRequest<ExamOrderItem[]>('/api/exam-order/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function createLabOrder(payload: {
  registrationId: number
  patientId: number
  itemIds: number[]
  clinicalDiagnosis: string
  purpose: string
  remark?: string
}): Promise<LabOrderItem[]> {
  return apiRequest<LabOrderItem[]>('/api/lab-order/create', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

// ===== 门诊医生：检查/检验列表和结果 =====

export function fetchDoctorExamOrders(params?: { patientId?: number | string; registrationId?: number | string }): Promise<any[]> {
  const query = new URLSearchParams()
  if (params?.patientId) query.set('patientId', String(params.patientId))
  if (params?.registrationId) query.set('registrationId', String(params.registrationId))
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<any[]>(`/api/exam-order/doctor/list${suffix}`)
}

export function fetchDoctorExamResults(params?: { patientId?: number | string; registrationId?: number | string }): Promise<ExamResultItem[]> {
  const query = new URLSearchParams()
  if (params?.patientId) query.set('patientId', String(params.patientId))
  if (params?.registrationId) query.set('registrationId', String(params.registrationId))
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<ExamResultItem[]>(`/api/exam-order/doctor/result-list${suffix}`)
}

export function fetchDoctorLabOrders(params?: { patientId?: number | string; registrationId?: number | string }): Promise<any[]> {
  const query = new URLSearchParams()
  if (params?.patientId) query.set('patientId', String(params.patientId))
  if (params?.registrationId) query.set('registrationId', String(params.registrationId))
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<any[]>(`/api/lab-order/doctor/list${suffix}`)
}

export function fetchDoctorLabResults(params?: { patientId?: number | string; registrationId?: number | string }): Promise<LabResultItem[]> {
  const query = new URLSearchParams()
  if (params?.patientId) query.set('patientId', String(params.patientId))
  if (params?.registrationId) query.set('registrationId', String(params.registrationId))
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<LabResultItem[]>(`/api/lab-order/doctor/result-list${suffix}`)
}

/** One critical lab value of the doctor's own orders; thresholds come from the lab department's rules. */
export interface LabCriticalEvent {
  id: number; labResultId: number; labOrderId: number; patientId: number; patientName: string; itemName: string
  indicatorName: string; value: string; unit: string; direction: 'LOW' | 'HIGH'; threshold: string
  status: 'OPEN' | 'ACKED'; createdAt: string; ackedAt: string | null; ackNote: string | null
}

export function fetchLabCriticalValues(status: 'OPEN' | 'ALL' = 'ALL'): Promise<LabCriticalEvent[]> {
  return apiRequest<LabCriticalEvent[]>(`/api/lab-order/doctor/critical-values?status=${status}`)
}

export function ackLabCriticalValue(id: number, note: string): Promise<LabCriticalEvent> {
  return apiRequest<LabCriticalEvent>(`/api/lab-order/doctor/critical-values/${id}/ack`, { method: 'POST', body: JSON.stringify({ note }) })
}

// ===== 门诊确认 =====

export function completeDoctorVisit(payload: CompleteVisitRequest | number | string): Promise<CompleteVisitResponse> {
  const body = typeof payload === 'object' ? payload : { registrationId: Number(payload) }
  return apiRequest<CompleteVisitResponse>('/api/registration/doctor/complete', {
    method: 'POST',
    body: JSON.stringify(body),
  })
}

// ===== Function Calling =====

export function functionCall(payload: FunctionCallRequest): Promise<FunctionCallResponse> {
  return apiRequest<FunctionCallResponse>('/api/ai/function-call', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

// ===== 检查医生 =====

export function fetchExamDoctorOrders(params?: { status?: string; keyword?: string }): Promise<ExamDoctorOrder[]> {
  const query = new URLSearchParams()
  if (params?.status) query.set('status', params.status)
  if (params?.keyword) query.set('keyword', params.keyword)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<ExamDoctorOrder[]>(`/api/exam-order/exam-doctor/list${suffix}`)
}

export function fetchExamDoctorOrderDetail(orderId: number | string): Promise<ExamDoctorOrderDetail> {
  return apiRequest<ExamDoctorOrderDetail>(`/api/exam-order/exam-doctor/detail/${encodeURIComponent(orderId)}`)
}

export function startExamOrder(orderId: number | string, deviceId?: number): Promise<ExamDoctorStartResponse> {
  return apiRequest<ExamDoctorStartResponse>('/api/exam-order/exam-doctor/start', {
    method: 'POST',
    body: JSON.stringify({ orderId, deviceId }),
  })
}

export function completeExamOrder(payload: ExamDoctorCompleteRequest): Promise<ExamDoctorCompleteResponse> {
  return apiRequest<ExamDoctorCompleteResponse>('/api/exam-order/exam-doctor/complete', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function interpretExamResult(payload: ExamAiInterpretRequest): Promise<ExamAiInterpretResponse> {
  return apiRequest<ExamAiInterpretResponse>('/api/exam-order/exam-doctor/ai-interpret', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

// ===== 检验医生 =====

export function fetchLabDoctorOrders(params?: { status?: string; keyword?: string }): Promise<LabDoctorOrder[]> {
  const query = new URLSearchParams()
  if (params?.status) query.set('status', params.status)
  if (params?.keyword) query.set('keyword', params.keyword)
  const suffix = query.toString() ? `?${query}` : ''
  return labRequest<LabDoctorOrder[]>(`list${suffix}`)
}

export function fetchLabDoctorOrderDetail(orderId: number | string): Promise<LabDoctorOrderDetail> {
  return labRequest<LabDoctorOrderDetail>(`detail/${encodeURIComponent(orderId)}`)
}

export function startLabOrder(orderId: number | string): Promise<LabDoctorStartResponse> {
  return labRequest<LabDoctorStartResponse>('start', { orderId })
}

export function completeLabOrder(payload: LabDoctorCompleteRequest): Promise<LabDoctorCompleteResponse> {
  return labRequest<LabDoctorCompleteResponse>('complete', payload)
}

export function interpretLabResult(payload: LabAiInterpretRequest): Promise<LabAiInterpretResponse> {
  return labRequest<LabAiInterpretResponse>('ai-interpret', payload)
}

// ===== 药房 =====

// 药房工作台涉及库存、批次和处方状态，始终以服务端数据库为唯一事实来源。
// 即使其他页面开启 mock，药房也不能用本地数据掩盖库存或权限错误。
function pharmacyRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
  if (config.useMock) {
    throw new Error('药房工作台需要连接真实后端，请关闭 VITE_USE_MOCK')
  }
  return apiRequest<T>(path, options)
}

export function fetchPharmacyDispenseList(params?: { keyword?: string; outpatientNo?: string; prescriptionNo?: string; patientName?: string }): Promise<PharmacyDispensePrescription[]> {
  const query = new URLSearchParams()
  const keyword = params?.keyword || params?.outpatientNo || params?.prescriptionNo || params?.patientName
  if (keyword) query.set('keyword', keyword)
  const suffix = query.toString() ? `?${query}` : ''
  return pharmacyRequest<PharmacyDispensePrescription[]>(`/api/pharmacy/dispense/list${suffix}`)
}

export function fetchPharmacyReview(prescriptionId: number | string): Promise<PharmacyReviewResponse> {
  return pharmacyRequest<PharmacyReviewResponse>(`/api/pharmacy/review/${encodeURIComponent(String(prescriptionId))}`)
}

export function confirmPharmacyDispense(payload: PharmacyConfirmRequest): Promise<PharmacyConfirmResponse> {
  return pharmacyRequest<PharmacyConfirmResponse>('/api/pharmacy/dispense/confirm', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyReturnList(params?: { keyword?: string; outpatientNo?: string; prescriptionNo?: string; patientName?: string }): Promise<PharmacyReturnPrescription[]> {
  const query = new URLSearchParams()
  const keyword = params?.keyword || params?.outpatientNo || params?.prescriptionNo || params?.patientName
  if (keyword) query.set('keyword', keyword)
  const suffix = query.toString() ? `?${query}` : ''
  return pharmacyRequest<PharmacyReturnPrescription[]>(`/api/pharmacy/return/list${suffix}`)
}

export function confirmPharmacyReturn(payload: PharmacyConfirmRequest): Promise<PharmacyConfirmResponse> {
  return pharmacyRequest<PharmacyConfirmResponse>('/api/pharmacy/return/confirm', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyInventory(): Promise<PharmacyInventoryItem[]> {
  return pharmacyRequest<PharmacyInventoryItem[]>('/api/pharmacy/inventory/list')
}

export function updatePharmacyInventory(payload: PharmacyInventoryUpdateRequest): Promise<PharmacyInventoryUpdateResponse> {
  return pharmacyRequest<PharmacyInventoryUpdateResponse>('/api/pharmacy/inventory/update', {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyTransactions(transactionType?: string): Promise<PharmacyTransaction[]> {
  const query = transactionType && transactionType !== 'ALL' ? `?type=${encodeURIComponent(transactionType)}` : ''
  return pharmacyRequest<PharmacyTransaction[]>(`/api/pharmacy/transaction/list${query}`)
}

export function fetchPharmacyInventoryBatches(params?: {
  keyword?: string
  drugId?: number
  expireStatus?: string
  enabled?: boolean
  page?: number
  pageSize?: number
}): Promise<PharmacyBatchListResponse> {
  const query = new URLSearchParams()
  if (params?.keyword) query.set('keyword', params.keyword)
  if (params?.drugId !== undefined) query.set('drugId', String(params.drugId))
  if (params?.expireStatus) query.set('expireStatus', params.expireStatus)
  if (params?.enabled !== undefined) query.set('enabled', String(params.enabled))
  if (params?.page) query.set('page', String(params.page))
  if (params?.pageSize) query.set('pageSize', String(params.pageSize))
  const suffix = query.toString() ? `?${query}` : ''
  return pharmacyRequest<PharmacyBatchListResponse>(`/api/pharmacy/inventory/batches${suffix}`)
}

export function savePharmacyInventoryBatch(payload: PharmacyBatchSaveRequest) {
  return pharmacyRequest('/api/pharmacy/inventory/batch/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function updatePharmacyBatchStatus(payload: PharmacyBatchStatusRequest): Promise<PharmacyBatchStatusResponse> {
  return pharmacyRequest<PharmacyBatchStatusResponse>('/api/pharmacy/inventory/batch/status', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function adjustPharmacyBatch(payload: PharmacyBatchAdjustRequest): Promise<PharmacyBatchAdjustResponse> {
  return pharmacyRequest<PharmacyBatchAdjustResponse>('/api/pharmacy/inventory/batch/adjust', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

// ===== 通知 =====

export function fetchNotifications(): Promise<NotificationListResponse> {
  return apiRequest<NotificationListResponse>('/api/notifications')
}

export function fetchAsrConfig(): Promise<AsrConfigResponse> {
  return apiRequest<AsrConfigResponse>('/api/doctor/copilot/asr-config')
}

export function markNotificationRead(notificationId: number | string): Promise<MarkNotificationReadResponse> {
  return apiRequest<MarkNotificationReadResponse>(`/api/notifications/${encodeURIComponent(notificationId)}/read`, {
    method: 'POST',
  })
}

// ===== 检查附件（MinIO 预签名） =====

export function presignExamAttachment(payload: ExamAttachmentPresignRequest): Promise<ExamAttachmentPresignResponse> {
  return apiRequest<ExamAttachmentPresignResponse>('/api/exam-order/attachments/presign', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function confirmExamAttachment(attachmentId: number): Promise<ExamAttachmentItem> {
  return apiRequest<ExamAttachmentItem>('/api/exam-order/attachments/confirm', {
    method: 'POST',
    body: JSON.stringify({ attachmentId }),
  })
}

export function fetchExamAttachments(params: { orderId?: number | string; patientId?: number | string }): Promise<ExamAttachmentItem[]> {
  const query = new URLSearchParams()
  if (params?.orderId != null) query.set('orderId', String(params.orderId))
  if (params?.patientId != null) query.set('patientId', String(params.patientId))
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<ExamAttachmentItem[]>(`/api/exam-order/attachments/list${suffix}`)
}

export function deleteExamAttachment(attachmentId: number | string): Promise<void> {
  return apiRequest<void>(`/api/exam-order/attachments/${encodeURIComponent(attachmentId)}`, {
    method: 'DELETE',
  })
}

export async function uploadFileToPresignedUrl(uploadUrl: string, file: File, contentType: string): Promise<void> {
  if (config.useMock) {
    await new Promise(r => setTimeout(r, 400))
    return
  }
  const response = await fetch(uploadUrl, {
    method: 'PUT',
    headers: { 'Content-Type': contentType },
    body: file,
  })
  if (!response.ok) {
    throw new Error(`附件上传失败: HTTP ${response.status}`)
  }
}

export interface ExamDeviceOption {
  deviceId: number
  deviceCode: string
  deviceName: string
  categoryName: string
  departmentName: string
  location: string
  /** The device group matched to the ordered examination. Older services omit these fields. */
  groupCode?: string
  groupName?: string
  status?: string
  available?: boolean
}

export interface ExamDeviceAvailability {
  itemName?: string
  requiredGroupCode?: string
  requiredGroupName?: string
  requiredDeviceCount?: number
  totalCount?: number
  availableCount?: number
  busyCount?: number
  unavailableCount?: number
  devices: ExamDeviceOption[]
}

export interface ExamDeviceUsage {
  deviceName: string
  doctorName: string
  operatorName: string
  usedAt: string
  completedAt: string | null
}

export function fetchExamDevices(orderId?: number): Promise<ExamDeviceOption[] | ExamDeviceAvailability> {
  if (config.useMock) return Promise.reject(new Error('设备登记需要连接真实后端'))
  if (orderId != null) {
    return apiRequest<ExamDeviceAvailability>(`/api/exam-order/exam-doctor/devices/availability?orderId=${encodeURIComponent(orderId)}`)
  }
  return apiRequest<ExamDeviceOption[]>('/api/exam-order/exam-doctor/devices')
}

export function fetchExamDeviceUsage(orderId: number): Promise<ExamDeviceUsage | null> {
  return apiRequest<ExamDeviceUsage | null>(`/api/exam-order/exam-doctor/devices/usage/${orderId}`)
}

export function bindExamDevice(orderId: number, deviceId: number): Promise<void> {
  return apiRequest<void>('/api/exam-order/exam-doctor/devices/bind', {
    method: 'POST',
    body: JSON.stringify({ orderId, deviceId }),
  })
}
