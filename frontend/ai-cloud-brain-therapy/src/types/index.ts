// ===== 认证 =====

export interface CaptchaSendResponse {
  captchaToken: string
  expiresInSeconds: number
  mockCode: string
}

export interface CaptchaVerifyResponse {
  verified: boolean
}

export interface LoginResponse {
  token: string
  patient: PatientInfo
}

// ===== 患者资料 =====

export interface PatientInfo {
  id: number
  username: string
  name: string
  gender: string
  age: number
  phone: string
  allergyHistory: string
  pastHistory: string
  currentMedication: string
}

export interface PatientInfoUpdate {
  name?: string
  gender?: string
  age?: number
  phone?: string
  allergyHistory?: string
  pastHistory?: string
  currentMedication?: string
}

// ===== 首页 =====

export interface HomeSummary {
  patientName: string
  pendingRegistrationCount: number
  latestRegistration: {
    registrationId: number
    departmentName: string
    doctorName: string
    queueNo: string
    status: string
    statusText: string
  } | null
  latestMedicalRecord: {
    recordId: number
    diagnosis: string
    visitTime: string
  } | null
  latestPrescription: {
    prescriptionId: number
    prescriptionNo: string
    status: string
  } | null
}

// ===== 健康趋势 =====

export interface HealthTrendItem {
  date: string
  metricName: string
  metricValue: string
  unit: string
  status: 'NORMAL' | 'ABNORMAL' | string
}

// ===== AI 分诊 =====

/** SSE 流式事件 */
export interface SseEvent {
  event: 'start' | 'delta' | 'final' | 'error'
  data: string
}

export interface TriageMessage {
  id: number
  type: 'user' | 'ai'
  content: string
  extras?: Record<string, any>
}

export interface ConsultChatRequest {
  sessionId: string
  message: string
  answers?: Array<{ question: string; answer: string }>
}

export interface ConsultChatResponse {
  reply: string
  sessionId?: string
  /** 本轮是否完成分诊；false 表示对话还在进行 */
  completed?: boolean
  draftTriageId?: number
  recommendedDepartment?: string
  recommendedDoctor?: string
  /** 医生 ID，方便后续挂号等操作。当前部分后端未返回，可用 recommendedDoctor 从 /api/doctor/list 匹配 */
  doctorId?: number
  riskLevel?: string
  evidence?: string
  modelUsed?: boolean
  mockUsed?: boolean
  ragHit?: boolean
}

export interface TriageConsultRequest {
  draftTriageId: number
}

export interface TriageConsultResponse {
  triageId: number
  patientId: number
  departmentName: string
  doctorName: string
  riskLevel: string
  chiefComplaint: string
  confirmed: boolean
}

export interface TriageResult {
  triageId: number
  chiefComplaint: string
  recommendedDepartment: string
  recommendedDoctor: string
  riskLevel: string
  basis: string
  attention: string
}

// ===== 挂号 =====

export interface Department {
  id: number
  name: string
  description: string
  enabled: boolean
}

export interface Doctor {
  doctorId: number
  name: string
  departmentId: number
  departmentName: string
  title: string
  specialty: string
  available: boolean
  queueCount: number
  estimatedWaitMinutes: number
  timeSlots: string[]
}

export interface Slot {
  slotId: number
  timeSlot: string
  slotStartTime: string
  slotEndTime: string
  maxVisitCount: number
  leftVisitCount: number
  enabled: boolean
}

export interface Schedule {
  scheduleId: number
  doctorId: number
  doctorName: string
  departmentId: number
  departmentName: string
  title: string
  specialty: string
  scheduleDate: string
  timeSlot: string
  shiftType: string
  startTime: string
  endTime: string
  totalQuota: number
  leftQuota: number
  maxVisitCount: number
  leftVisitCount: number
  status: string
  slots: Slot[]
}

export interface QueueEstimate {
  doctorId: number
  queueAheadCount: number
  estimatedWaitMinutes: number
  estimatedStartTime: string
}

export interface CreateRegistrationRequest {
  doctorId: number
  departmentId: number
  visitDate: string
  timeSlot: string
  scheduleId?: number
  slotId?: number
  symptomDescription?: string
  paymentMethod: string
  triageId?: number
}

export interface RegistrationInfo {
  registrationId: number
  registrationNo: string
  patientId: number
  patientName: string
  doctorId: number
  doctorName: string
  departmentName: string
  queueNo: string
  status: string
  statusText: string
  visitDate: string
  visitTime: string
}

export interface RegistrationDetail {
  registrationId: number
  registrationNo: string
  departmentName: string
  doctorName: string
  queueNo: string
  status: string
  statusText: string
  visitDate: string
  visitTime: string
  clinicRoom: string
}

export interface CancelRegistrationResponse {
  registrationId: number
  status: string
  statusText: string
}

// ===== 病历 =====

export interface MedicalRecordSummary {
  recordId: number
  registrationId: number
  chiefComplaint: string
  diagnosis: string
  doctorName: string
  departmentName: string
  visitTime: string
  aiGenerated: boolean
  doctorConfirmed: boolean
}

export interface MedicalRecordDetail {
  recordId: number
  registrationId: number
  chiefComplaint: string
  presentIllness: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
  treatmentAdvice: string
  doctorName: string
  departmentName: string
  aiGenerated: boolean
  doctorConfirmed: boolean
}

// ===== 处方 =====

export interface PrescriptionItem {
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
}

export interface PrescriptionSummary {
  prescriptionId: number
  prescriptionNo: string
  registrationId: number
  diagnosis: string
  status: string
  statusText: string
  doctorName: string
  createdAt: string
  items: PrescriptionItem[]
}

export interface PrescriptionDetail {
  prescriptionId: number
  prescriptionNo: string
  diagnosis: string
  status: string
  statusText: string
  items: PrescriptionItem[]
}

// ===== 检查/检验结果（对齐后端 inspection-service DTO）=====

export interface ExamResultSummary {
  examId: number
  examNo: string
  examItem: string
  examType: string
  examTime: string
  summary: string
  abnormalFlags: string
  doctorInterpretation: string
  aiInterpretation: string
  source: string
  sourceLabel: string
  departmentName: string
  doctorName: string
  createdAt: string
}

export type ExamResultDetail = ExamResultSummary

export interface LabResultSummary {
  labId: number
  labNo: string
  labItemName: string
  sampleType: string
  labTime: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation: string
  aiInterpretation: string
  source: string
  sourceLabel: string
  departmentName: string
  doctorName: string
  createdAt: string
}

export type LabResultDetail = LabResultSummary

// ===== 健康建议 =====

export interface HealthAdvice {
  dietAdvice: string
  exerciseAdvice: string
  lifestyleAdvice: string
  followUpReminder: string
  modelUsed: boolean
  mockUsed: boolean
}

// ===== 通知 =====

export interface NotificationItem {
  id: number
  eventId: string
  messageType: string
  title: string
  content: string
  /** 前端格式布尔值 */
  read?: boolean
  /** 后端原生字段：状态（DELIVERED/READ/ACKED 等） */
  status?: string
  /** 后端原生字段：已读时间，非空=已读 */
  readAt?: string | null
  deliveryStatus: string
  createdAt: string
}

export interface NotificationListResponse {
  unreadCount: number
  items?: NotificationItem[]
  /** 后端实际使用 messages 字段名 */
  messages?: NotificationItem[]
}

export interface MarkNotificationReadResponse {
  id: number
  read: boolean
  unreadCount: number
}

// ===== 旧类型（兼容保留） =====

// 分诊步骤（暂保留，后续迁移后移除）
export interface TriageStep {
  id: string
  label: string
  question: string
  suggestions?: string[]
  freeform?: boolean
  painSelector?: boolean
}

// 医生卡片（暂保留）
export interface DoctorCard {
  name: string
  title: string
  dept: string
  tags: string[]
  rating: number
  years?: number
  available?: number
}

// 科室分类（暂保留）
export interface DeptCategory {
  name: string
  depts: DeptItem[]
}

export interface DeptItem {
  name: string
  sub: string
  count: number
}

// 挂号选择（暂保留）
export interface DoctorSelection {
  name: string
  time: string
}

// 路由元信息
export interface RouteMeta {
  layout?: 'blank'
  navId?: string
  title?: string
}
