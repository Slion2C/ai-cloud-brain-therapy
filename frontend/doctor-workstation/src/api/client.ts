import { config } from '@/config'
import { getMockHandler } from './mockHandlers'
import type {
  DoctorLoginRequest, DoctorLoginResponse,
  DoctorScheduleItem,
  WorkbenchResponse,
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
  PharmacyInventoryItem,
  PharmacyInventoryUpdateRequest, PharmacyInventoryUpdateResponse,
  PharmacyTransaction,
  FunctionCallRequest, FunctionCallResponse,
  NotificationListResponse, MarkNotificationReadResponse, AsrConfigResponse,
  ExamAttachmentItem, ExamAttachmentPresignRequest, ExamAttachmentPresignResponse,
} from '@/types'

const API_BASE_URL = config.apiBaseUrl
const CURRENT_PATIENT_KEY = 'doctorCurrentPatient'

export async function examArchiveRequest<T>(route: string, body?: unknown): Promise<T> {
  if (config.useMock) throw new Error('患者影像档案需要连接真实后端，不提供模拟患者或AI结果')
  return apiRequest<T>(`/api/exam-order/exam-doctor/archive/${route}`, body === undefined ? {} : { method: 'POST', body: JSON.stringify(body) })
}

// Uses the authenticated API wrapper. Mock mode deliberately cannot fabricate examination findings.
export async function examAiRequest<T>(orderId: number, route: string, body?: unknown): Promise<T> {
  if (config.useMock) throw new Error('模拟模式不提供检查AI识别，请连接后端或手工填写报告')
  return apiRequest<T>(`/api/exam-order/exam-doctor/ai/${orderId}/${route}`, body === undefined
    ? {} : { method: 'POST', body: JSON.stringify(body) })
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
  localStorage.setItem('doctorToken', payload.token)
  localStorage.setItem('doctorInfo', JSON.stringify(payload.doctor))
  localStorage.setItem('doctorRoleId', payload.doctor.roleId)
}

export function clearDoctorSession(): void {
  for (const key of Object.keys(sessionStorage)) {
    if (key.startsWith('exam-record-draft:')) sessionStorage.removeItem(key)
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
    'Content-Type': 'application/json',
    ...(options.headers as Record<string, string> || {}),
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

  // 后端可能返回 HTTP 401 或 HTTP 200 + body.code === 401（如 token 过期）
  if (response.status === 401 || body?.code === 401) {
    clearDoctorSession()
    if (window.location.pathname !== '/login') window.location.href = '/login'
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
  return apiRequest<TodayStatistics>('/api/doctor/today-statistics')
}

// ===== 排班 =====

export function fetchDoctorTodaySchedule(): Promise<DoctorScheduleItem[]> {
  return apiRequest<DoctorScheduleItem[]>('/api/doctor/my-schedule')
}

export function fetchDoctorPatientQueue(): Promise<QueuePatient[]> {
  return apiRequest<QueuePatient[]>('/api/registration/doctor/list')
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

export function saveMedicalRecord(payload: SaveMedicalRecordRequest): Promise<SaveMedicalRecordResponse> {
  return apiRequest<SaveMedicalRecordResponse>('/api/medical-record/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchDoctorMedicalRecords(patientId: number | string): Promise<MedicalRecordItem[]> {
  return apiRequest<MedicalRecordItem[]>(`/api/medical-record/doctor/list?patientId=${encodeURIComponent(patientId)}`)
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

// ===== 门诊确认 =====

export function completeDoctorVisit(registrationId: number | string): Promise<CompleteVisitResponse> {
  return apiRequest<CompleteVisitResponse>('/api/registration/doctor/complete', {
    method: 'POST',
    body: JSON.stringify({ registrationId }),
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

export function startExamOrder(orderId: number | string): Promise<ExamDoctorStartResponse> {
  return apiRequest<ExamDoctorStartResponse>('/api/exam-order/exam-doctor/start', {
    method: 'POST',
    body: JSON.stringify({ orderId }),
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
  return apiRequest<LabDoctorOrder[]>(`/api/lab-order/lab-doctor/list${suffix}`)
}

export function fetchLabDoctorOrderDetail(orderId: number | string): Promise<LabDoctorOrderDetail> {
  return apiRequest<LabDoctorOrderDetail>(`/api/lab-order/lab-doctor/detail/${encodeURIComponent(orderId)}`)
}

export function startLabOrder(orderId: number | string): Promise<LabDoctorStartResponse> {
  return apiRequest<LabDoctorStartResponse>('/api/lab-order/lab-doctor/start', {
    method: 'POST',
    body: JSON.stringify({ orderId }),
  })
}

export function completeLabOrder(payload: LabDoctorCompleteRequest): Promise<LabDoctorCompleteResponse> {
  return apiRequest<LabDoctorCompleteResponse>('/api/lab-order/lab-doctor/complete', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function interpretLabResult(payload: LabAiInterpretRequest): Promise<LabAiInterpretResponse> {
  return apiRequest<LabAiInterpretResponse>('/api/lab-order/lab-doctor/ai-interpret', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

// ===== 药房 =====

export function fetchPharmacyDispenseList(params?: { outpatientNo?: string; prescriptionNo?: string; patientName?: string }): Promise<PharmacyDispensePrescription[]> {
  const query = new URLSearchParams()
  if (params?.outpatientNo) query.set('outpatientNo', params.outpatientNo)
  if (params?.prescriptionNo) query.set('prescriptionNo', params.prescriptionNo)
  if (params?.patientName) query.set('patientName', params.patientName)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<PharmacyDispensePrescription[]>(`/api/pharmacy/dispense/list${suffix}`)
}

export function confirmPharmacyDispense(payload: PharmacyConfirmRequest): Promise<PharmacyConfirmResponse> {
  return apiRequest<PharmacyConfirmResponse>('/api/pharmacy/dispense/confirm', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyReturnList(params?: { outpatientNo?: string; prescriptionNo?: string; patientName?: string }): Promise<PharmacyReturnPrescription[]> {
  const query = new URLSearchParams()
  if (params?.outpatientNo) query.set('outpatientNo', params.outpatientNo)
  if (params?.prescriptionNo) query.set('prescriptionNo', params.prescriptionNo)
  if (params?.patientName) query.set('patientName', params.patientName)
  const suffix = query.toString() ? `?${query}` : ''
  return apiRequest<PharmacyReturnPrescription[]>(`/api/pharmacy/return/list${suffix}`)
}

export function confirmPharmacyReturn(payload: PharmacyConfirmRequest): Promise<PharmacyConfirmResponse> {
  return apiRequest<PharmacyConfirmResponse>('/api/pharmacy/return/confirm', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyInventory(): Promise<PharmacyInventoryItem[]> {
  return apiRequest<PharmacyInventoryItem[]>('/api/pharmacy/inventory/list')
}

export function updatePharmacyInventory(payload: PharmacyInventoryUpdateRequest): Promise<PharmacyInventoryUpdateResponse> {
  return apiRequest<PharmacyInventoryUpdateResponse>('/api/pharmacy/inventory/update', {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function fetchPharmacyTransactions(transactionType?: string): Promise<PharmacyTransaction[]> {
  const query = transactionType && transactionType !== 'ALL' ? `?transactionType=${encodeURIComponent(transactionType)}` : ''
  return apiRequest<PharmacyTransaction[]>(`/api/pharmacy/transaction/list${query}`)
}

// ===== 通知 =====

export function fetchNotifications(): Promise<NotificationListResponse> {
  return apiRequest<NotificationListResponse>('/api/notifications')
}

export function fetchAsrConfig(): Promise<AsrConfigResponse> {
  return apiRequest<AsrConfigResponse>('/api/admin/asr-config')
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
