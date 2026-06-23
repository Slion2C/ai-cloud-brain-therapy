// ====== 通用类型 ======

// 用户/患者会话
export interface PatientInfo {
  id?: number
  username?: string
  name?: string
  phone?: string
  idCard?: string
  avatar?: string
  gender?: string
  age?: number
  allergyHistory?: string
  pastHistory?: string
  currentMedication?: string
  enabled?: boolean
}

// 统一分页/列表响应
export interface ListResponse<T> {
  items: T[]
  total?: number
  page?: number
  pageSize?: number
}

// ====== Auth / 认证 ======

export interface CaptchaSendResponse {
  captchaToken: string
  expiresInSeconds: number
  mockCode?: string
}

export interface CaptchaVerifyResponse {
  verified: boolean
}

export interface LoginResponse {
  token: string
  patient: PatientInfo
}

export interface RegisterResponse {
  patientId: number
  username: string
  name: string
  enabled: boolean
}

// ====== Home / 首页 ======

export interface HomeSummary {
  patientName: string
  pendingRegistrationCount: number
  latestRegistration?: RegistrationItem
  latestMedicalRecord?: MedicalRecordItem
  latestPrescription?: {
    prescriptionId: number
    prescriptionNo: string
    status: string
  }
}

export interface HealthTrend {
  date: string
  metricName: string
  metricValue: string
  unit: string
  status: 'NORMAL' | 'ABNORMAL' | 'CRITICAL'
}

// ====== Department / 科室 ======

export interface Department {
  id: number
  name: string
  description: string
  enabled: boolean
}

// 旧格式（向后兼容）
export interface DeptCategory {
  name: string
  depts: DeptItem[]
}

export interface DeptItem {
  name: string
  sub: string
  count: number
}

// ====== Doctor / 医生 ======

/** 新格式（对齐 handoff 文档） */
export interface DoctorInfo {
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

/** 旧格式（向后兼容） */
export interface DoctorCard {
  name: string
  title: string
  dept: string
  tags: string[]
  rating: number
  years?: number
  available?: number
}

// ====== Registration / 挂号 ======

export interface RegistrationItem {
  registrationId: number
  registrationNo: string
  patientId?: number
  patientName?: string
  doctorId?: number
  doctorName: string
  departmentName: string
  queueNo?: string
  status: string
  statusText: string
  visitDate: string
  visitTime: string
}

export interface RegistrationDetail extends RegistrationItem {
  clinicRoom?: string
  doctorId?: number
  patientId?: number
}

export interface RegistrationCreatePayload {
  doctorId: number
  departmentId: number
  visitDate: string
  visitTime: string
  paymentMethod: string
  triageId?: number
}

export interface QueueEstimate {
  doctorId: number
  queueCount: number
  estimatedWaitMinutes: number
  available: boolean
}

// ====== Triage / 分诊 ======

export interface TriageStep {
  id: string
  label: string
  question: string
  suggestions?: string[]
  freeform?: boolean
  painSelector?: boolean
}

export interface TriageMessage {
  id: number
  type: 'user' | 'ai'
  content: string
  extras?: Record<string, any>
}

export interface AiConsultResponse {
  reply: string
  draftTriageId?: number
  recommendedDepartment?: string
  recommendedDoctor?: string
  riskLevel: string
  evidence?: string
  modelUsed: boolean
  mockUsed: boolean
  ragHit?: boolean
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
  attention?: string
}

// ====== Medical Record / 病历 ======

export interface MedicalRecordItem {
  recordId: number
  registrationId?: number
  chiefComplaint: string
  diagnosis: string
  doctorName: string
  departmentName: string
  visitTime: string
  aiGenerated?: boolean
  doctorConfirmed?: boolean
}

export interface MedicalRecordDetail extends MedicalRecordItem {
  presentIllness?: string
  pastHistory?: string
  physicalExam?: string
  treatmentAdvice?: string
}

// ====== Prescription / 处方 ======

export interface PrescriptionItem {
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
}

export interface Prescription {
  prescriptionId: number
  prescriptionNo: string
  registrationId?: number
  diagnosis: string
  status: string
  statusText: string
  doctorName: string
  createdAt: string
  items?: PrescriptionItem[]
}

export interface PrescriptionDetail extends Prescription {
  items: PrescriptionItem[]
}

// ====== Exam / Lab Result ======

export interface ExamResultItem {
  resultId: number
  type: 'EXAM'
  itemName: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation?: string
  aiInterpretation?: string
  createdAt: string
}

export interface ExamResultDetail {
  resultId: number
  examNo: string
  itemName: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation?: string
  aiInterpretation?: string
  createdAt: string
}

export interface LabResultItem {
  resultId: number
  type: 'LAB'
  itemName: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation?: string
  aiInterpretation?: string
  createdAt: string
}

export interface LabResultDetail {
  resultId: number
  labNo: string
  itemName: string
  sampleType?: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation?: string
  aiInterpretation?: string
  createdAt: string
}

// ====== Health Advice / 健康建议 ======

export interface HealthAdvice {
  dietAdvice: string
  exerciseAdvice: string
  lifestyleAdvice: string
  followUpReminder?: string
  modelUsed: boolean
  mockUsed: boolean
}

// ====== Notification / 通知 ======

export interface NotificationItem {
  id: number
  eventId: string
  messageType: string
  title: string
  content: string
  read: boolean
  deliveryStatus: 'PENDING' | 'DELIVERED' | 'ACKED' | 'FAILED'
  createdAt: string
}

export interface NotificationListResponse {
  unreadCount: number
  items: NotificationItem[]
}

export interface NotificationReadResponse {
  id: number
  read: boolean
  unreadCount: number
}

// ====== 挂号 / 医生选择 ======

export interface DoctorSelection {
  name: string
  time: string
  doctorId?: number
}
