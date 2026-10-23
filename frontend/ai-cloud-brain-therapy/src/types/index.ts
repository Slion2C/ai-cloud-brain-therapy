// ===== 认证 =====

export type AiEvidenceGate = 'READY_FOR_REVIEW' | 'REVIEW_REQUIRED' | 'BLOCKED'
export interface AiEvidenceSummary {
  gate: AiEvidenceGate
  evidenceMode: 'RULE' | 'RAG' | 'VISION' | 'MIXED' | 'NONE' | string
  claimCount: number
  supportedClaimCount: number | null
  validSourceCount: number
  conflict: boolean
  reasonCodes: string[]
  traceId: string
}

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
  newlyRegistered?: boolean
  profileCompletionRequired?: boolean
}

export interface PatientAccountSecurity {
  username: string
  phone: string
  passwordLoginEnabled: boolean
  usernameConfigurable: boolean
  phoneBindingRequired: boolean
  phoneEditable: boolean
}

export interface PatientAccountCredentialsRequest {
  username?: string
  phone?: string
  password: string
  captchaToken: string
  captchaCode: string
}

export interface PatientRegisterRequest {
  username: string
  password: string
  name: string
  phone: string
  age?: number
  gender?: string
  allergyHistory?: string
  pastHistory?: string
  currentMedication?: string
  privacyConsent: boolean
  sensitiveDataConsent: boolean
  captchaToken: string
  captchaCode: string
}

// ===== 患者资料 =====

export interface PatientInfo {
  id?: number
  patientId?: number
  username: string
  name: string
  gender?: string | null
  age?: number | null
  phone: string
  allergyHistory?: string | null
  pastHistory?: string | null
  currentMedication?: string | null
  updatedAt?: string | null
  /** Absent on legacy accounts, which are treated as complete. */
  profileCompleted?: boolean
}

export interface PatientInfoUpdate {
  name?: string
  gender?: string
  age?: number
  phone?: string
  allergyHistory?: string
  pastHistory?: string
  currentMedication?: string
  captchaToken?: string
  captchaCode?: string
  privacyConsent?: boolean
  sensitiveDataConsent?: boolean
}

// ===== 实训案例患者授权 =====

export type TrainingConsentScope = 'TEXT' | 'MEDIA' | 'AI_PROCESSING'
export type TrainingConsentStatus = 'PENDING' | 'CONSENTED' | 'DECLINED' | 'EXPIRED' | 'WITHDRAWN' | 'SUPERSEDED'

export interface TrainingConsentSummary {
  id: number
  caseId: number
  caseCode: string | null
  title: string | null
  caseType: string | null
  scopes: TrainingConsentScope[]
  grantedScopes: TrainingConsentScope[]
  status: TrainingConsentStatus
  caseRevision: number
  termsVersion: string
  requestedAt: string
  expiresAt: string
  decidedAt: string | null
  decisionReason: string | null
}

export interface TrainingConsentDetail extends TrainingConsentSummary {
  /** The service historically called this requestedScopes; accept both shapes during rollout. */
  requestedScopes?: TrainingConsentScope[]
  previewText: string
  mediaCount: number
  termsText?: string
  withdrawalText?: string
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
  metricKey?: string
  measuredAt?: string
  valueNumeric?: number | null
  valueText?: string | null
  referenceRange?: { low?: number | null; high?: number | null; text?: string | null } | null
  source?: string | null
  recordedBy?: string | null
}

// ===== AI 分诊 =====

/** SSE 流式事件 */
export interface SseEvent {
  event: 'start' | 'delta' | 'final' | 'error' | 'done'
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
  /** Knowledge the conclusion was built on, with its medical review state. */
  references?: KnowledgeRef[]
  evidenceSummary?: AiEvidenceSummary | null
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
  confirmed?: boolean
  status?: string
  doctorConfirmed?: boolean
}

export interface TriageResult {
  triageId: number
  chiefComplaint: string
  recommendedDepartment: string
  recommendedDoctor: string
  riskLevel: string
  basis: string
  attention: string
  evidence?: string | null
  emergency?: boolean
  safetyMessage?: string | null
  generatedAt?: string | null
  modelUsed?: boolean
  doctorConfirmed?: boolean
  status?: string
  evidenceSummary?: AiEvidenceSummary | null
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
  queueCount?: number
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
  patientName?: string
  doctorTitle?: string
  symptomDescription?: string
  queueAheadCount?: number | null
  estimatedWaitMinutes?: number | null
  estimatedStartTime?: string | null
  feeAmount?: number | null
  paymentMethod?: string
  createdAt?: string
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
  paymentStatus?: string | null
  checkInAt?: string | null
  visitReminder?: string | null
  cancelDeadline?: string | null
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
  registrationId: number | null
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
  notes?: string | null
  startAt?: string | null
  endAt?: string | null
  reminderEnabled?: boolean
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
  resultId?: number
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
  reportStatus?: 'DRAFT' | 'PUBLISHED' | 'REVISED' | string
  reportVersion?: number
  publishedAt?: string | null
  reviewedAt?: string | null
  reviewedBy?: string | null
  criticalFlag?: boolean
  criticalMessage?: string | null
  attachments?: ReportAttachment[]
  lesionViewStatus?: LesionVisualizationStatus | null
}

export type ExamResultDetail = ExamResultSummary

export interface ReportAttachment {
  id: number | string
  originalName: string
  mimeType?: string
  sizeBytes?: number
  downloadUrl?: string
  status?: string
}

export interface LabMetric {
  analyteName: string
  valueNumeric?: number | null
  valueText: string
  unit?: string | null
  referenceLow?: number | null
  referenceHigh?: number | null
  referenceText?: string | null
  abnormalFlag?: string | null
  criticalFlag?: boolean
}

export type LesionVisualizationStatus = 'READY' | 'EMPTY' | 'UNSUPPORTED' | 'UNAVAILABLE'

export interface LesionMarkerCoordinates {
  x: number
  y: number
  z: number
}

export interface LesionMarker {
  lesionId: string
  organ: string
  side: string
  positionLabel: string
  coordinates: LesionMarkerCoordinates
  measurementText?: string | null
  description?: string | null
  doctorNote?: string | null
  source: 'DOCTOR_CONFIRMED' | string
  status: 'CONFIRMED' | string
}

export interface LesionVisualization {
  status: LesionVisualizationStatus
  modelKey?: string | null
  coordinateSystem?: string | null
  lesions: LesionMarker[]
  message?: string | null
}

export interface LabResultSummary {
  resultId?: number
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
  reportStatus?: 'DRAFT' | 'PUBLISHED' | 'REVISED' | string
  reportVersion?: number
  publishedAt?: string | null
  reviewedAt?: string | null
  reviewedBy?: string | null
  criticalFlag?: boolean
  criticalMessage?: string | null
  metrics?: LabMetric[]
  attachments?: ReportAttachment[]
}

export type LabResultDetail = LabResultSummary

// ===== 健康建议 =====

/** Knowledge an AI answer was built on; reviewStatus comes from the knowledge ledger. */
export interface KnowledgeRef {
  kind: 'DOCUMENT' | 'TRIAGE_RULE' | 'DISEASE_RULE' | 'INDICATOR_RULE' | 'CODE_RULE'
  id: number | null; title: string; source: string | null; version: string | null
  reviewStatus: 'REVIEWED' | 'UNREVIEWED' | 'EXPIRED'
}

export interface HealthAdvice {
  dietAdvice: string
  exerciseAdvice: string
  lifestyleAdvice: string
  followUpReminder: string
  modelUsed: boolean
  mockUsed: boolean
  references?: KnowledgeRef[]
}

// ===== AI 健康副驾 =====

/** 将 AI 建议拆成患者今天可以完成的最小行动单元。 */
export interface CompanionAction {
  id: string
  title: string
  description: string
  duration: string
  type: 'observe' | 'act' | 'care'
}

export interface CompanionEvidence {
  label: string
  value: string
  source: string
}

export interface CompanionPlan {
  greeting: string
  summary: string
  focus: string
  confidence: number
  generatedAt: string
  actions: CompanionAction[]
  signals: string[]
  questions: string[]
  evidence: CompanionEvidence[]
  safetyNote: string
  modelUsed: boolean
  mockUsed: boolean
}

export interface CompanionPlanRequest {
  feeling?: string
  focus?: string
  completedActionIds?: string[]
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
  priority?: 'NORMAL' | 'HIGH' | 'CRITICAL' | string
  targetType?: string | null
  targetId?: string | number | null
  targetPath?: string | null
  requiresAck?: boolean
  expiresAt?: string | null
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
