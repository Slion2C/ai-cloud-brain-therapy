// ===== 角色定义 =====

export type RoleId = 'doctor' | 'exam' | 'lab' | 'pharmacy'

export interface RoleDefinition {
  id: RoleId
  label: string
}

// ===== 认证 =====

export interface DoctorLoginRequest {
  username: string
  password: string
}

export interface DoctorInfo {
  id: number
  username: string
  name: string
  roleId: string
  roleName: string
  departmentName: string
  title: string
  linkedDoctorId: number
  enabled: boolean
  phone?: string
  email?: string
  consultingRoom?: string
}

export interface DoctorLoginResponse {
  token: string
  doctor: DoctorInfo
}

// ===== 排班 =====

export interface DoctorScheduleItem {
  scheduleId: number
  scheduleDate: string
  timeSlot: string
  shiftType: string
  startTime: string
  endTime: string
  totalQuota: number
  leftQuota: number
  status: string
}

// ===== 工作台 =====

export interface WorkbenchStats {
  pendingCount: number
  completedCount: number
  highRiskCount: number
  pendingPrescriptionReviewCount: number
}

export interface WorkbenchRecentPatient {
  registrationId: number
  patientName: string
  age: number
  gender: string
  riskLevel: string
  chiefComplaint: string
  status: string
}

export interface WorkbenchResponse {
  stats: WorkbenchStats
  recentPatients: WorkbenchRecentPatient[]
  tasks: any[]
}

export interface TodayStatistics {
  pendingCount: number
  inProgressCount: number
  completedCount: number
  highRiskCount: number
}

// ===== 患者队列 =====

export interface QueuePatient {
  registrationId: number
  patientId: number
  patientName: string
  age: number
  gender: string
  chiefComplaint: string
  riskLevel: string
  queueNo: string
  status: string
  statusText: string
  triageId: number
}

// ===== 患者详情 =====

export interface PatientDetailPatient {
  patientId: number
  name: string
  age: number
  gender: string
  phone: string
  allergyHistory: string
  pastHistory: string
  currentMedication: string
}

export interface PatientDetailRegistration {
  registrationId: number
  registrationNo: string
  departmentName: string
  doctorName: string
  queueNo: string
  status: string
  statusText: string
  visitDate: string
  visitTime: string
}

export interface PatientDetailTriage {
  triageId: number
  riskLevel: string
  recommendedDepartment: string
  basis: string
}

export interface VisitActions {
  canStartConsultation: boolean
  canCreateExamOrder: boolean
  canCreateLabOrder: boolean
  canCreatePrescription: boolean
  canConfirmVisit: boolean
  readonly: boolean
  currentMedicalRecordId: number | null
  currentPrescriptionId: number | null
}

export interface PatientDetailResponse {
  patient: PatientDetailPatient
  registration: PatientDetailRegistration
  triageResult: PatientDetailTriage
  visitActions: VisitActions
  medicalRecords: MedicalRecordItem[]
  prescriptions: any[]
}

// ===== 问诊 =====

export interface SaveConsultationRequest {
  registrationId: number
  patientId: number
  chiefComplaint: string
  presentIllness: string
  pastHistory: string
  physicalExam: string
  initialDiagnosis: string
  note?: string
}

export interface SaveConsultationResponse {
  consultationId: number
  registrationId: number
  registrationStatus: string
}

// ===== 病历 =====

export interface GenerateMedicalRecordRequest {
  consultationId: number
  registrationId: number
  patientId: number
  /** 医患对话逐句转写（含时间戳），供 LLM 判定说话人并结构化成病历。可选 */
  transcriptSegments?: string
}

/** 说话人 —— 目前只区分医生/患者/未知 */
export type SpeakerRole = 'doctor' | 'patient' | null

export interface AttributeSegmentInput {
  seq: number
  text: string
}

export interface AttributeSegmentsRequest {
  segments: AttributeSegmentInput[]
}

export interface SpeakerAttribution {
  seq: number
  speaker: 'doctor' | 'patient'
  confidence?: number
}

export interface AttributeSegmentsResponse {
  attributions: SpeakerAttribution[]
  modelUsed: boolean
  mockUsed: boolean
}

export interface GenerateMedicalRecordResponse {
  consultationId: number
  chiefComplaint: string
  presentIllness: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
  treatmentAdvice: string
  modelUsed: boolean
  mockUsed: boolean
}

export interface SaveMedicalRecordRequest {
  consultationId: number
  registrationId: number
  patientId: number
  chiefComplaint: string
  presentIllness: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
  treatmentAdvice: string
  aiGenerated: boolean
}

export interface SaveMedicalRecordResponse {
  recordId: number
  registrationId: number
  patientId: number
  aiGenerated: boolean
  doctorConfirmed: boolean
  registrationStatus: string
}

export interface MedicalRecordItem {
  recordId: number
  registrationId: number
  chiefComplaint: string
  diagnosis: string
  doctorName: string
  departmentName: string
  visitTime: string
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

export interface PrescriptionDrugItem {
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
  notes?: string
}

export interface PrescriptionCheckRequest {
  registrationId: number
  patientId: number
  diagnosis: string
  items: PrescriptionDrugItem[]
}

export interface PrescriptionCheckResponse {
  riskLevel: string
  reviewResult: string
  reviewSuggestion: string
  interactions: any[]
  allergyRisks: any[]
  modelUsed: boolean
  mockUsed: boolean
  allowSubmit: boolean
}

export interface PrescriptionCreateRequest {
  registrationId: number
  patientId: number
  diagnosis: string
  riskLevel: string
  reviewResult: string
  reviewSuggestion: string
  allowSubmit: boolean
  items: PrescriptionDrugItem[]
}

export interface PrescriptionGenerateRequest {
  registrationId: number
  patientId: number
  chiefComplaint?: string
  presentIllness?: string
  initialDiagnosis?: string
}

export interface PrescriptionGeneratedItem {
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
  reason: string
}

export interface PrescriptionGenerateResponse {
  items: PrescriptionGeneratedItem[]
  reasoning: string
  modelUsed: boolean
  mockUsed: boolean
}

export interface PrescriptionCreateItem {
  itemId: number
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
}

export interface PrescriptionCreateResponse {
  prescriptionId: number
  prescriptionNo: string
  registrationId: number
  patientId: number
  diagnosis: string
  status: string
  statusText: string
  items: PrescriptionCreateItem[]
}

export interface PrescriptionDetailResponse {
  prescriptionId: number
  prescriptionNo: string
  diagnosis: string
  status: string
  statusText: string
  items: PrescriptionDrugItem[]
}

// ===== 检查/检验项目 =====

export interface ExamItem {
  itemId: number
  itemName: string
  category: string
  price: number
  enabled: boolean
}

export interface LabItem {
  itemId: number
  itemName: string
  sampleType: string
  price: number
  enabled: boolean
}

// ===== 检查/检验申请 =====

export interface OrderCreateRequest {
  registrationId: number
  patientId: number
  itemIds: number[]
  clinicalDiagnosis: string
  purpose: string
  remark?: string
}

export interface ExamOrderItem {
  orderId: number
  orderNo: string
  patientId: number
  patientName: string
  itemId: number
  itemName: string
  clinicalDiagnosis: string
  purpose: string
  status: string
  statusText: string
  createdAt: string
}

export interface LabOrderItem {
  orderId: number
  orderNo: string
  patientId: number
  patientName: string
  itemId: number
  itemName: string
  sampleType: string
  clinicalDiagnosis: string
  purpose: string
  status: string
  statusText: string
  createdAt: string
}

// ===== 检查结果 =====

export interface ExamResultItem {
  orderId: number
  orderNo: string
  patientName: string
  itemName: string
  clinicalDiagnosis: string
  status: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation: string
  aiInterpretation: string
  completedAt: string
}

export interface LabResultItem {
  orderId: number
  orderNo: string
  patientName: string
  itemName: string
  sampleType: string
  clinicalDiagnosis: string
  status: string
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation: string
  aiInterpretation: string
  completedAt: string
}

// ===== 门诊确认 =====

export interface CompleteVisitRequest {
  registrationId: number
}

export interface CompleteVisitResponse {
  registrationId: number
  status: string
  statusText: string
  completedAt: string
}

// ===== 检查医生 =====

export type ExamOrderStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED'

export interface ExamDoctorOrder {
  orderId: number
  orderNo: string
  patientId: number
  patientName: string
  itemName: string
  departmentName: string
  clinicalDiagnosis: string
  purpose: string
  status: string
  statusText: string
  createdAt: string
}

export interface ExamDoctorOrderDetail {
  examProfileCode?: string
  orderId: number
  orderNo: string
  patientName: string
  itemName: string
  departmentName: string
  applyDoctorName: string
  clinicalDiagnosis: string
  purpose: string
  remark: string
  status: string
}

export interface ExamDoctorStartResponse {
  orderId: number
  status: string
  statusText: string
}

export interface ExamAiInterpretRequest {
  orderId: number
  summary: string
  abnormalFlags: string
  doctorInterpretation: string
  attachmentIds?: number[]
  examType?: string
}

export interface ExamAiInterpretResponse {
  aiInterpretation: string
  modelUsed: boolean
  mockUsed: boolean
}

export interface ExamDoctorCompleteRequest {
  acceptedDraftId?: number
  acceptedComparisonId?: number
  comparisonVersion?: number
  orderId: number
  summary: string
  abnormalFlags: string
  doctorInterpretation: string
  aiInterpretation: string
  remark?: string
}

export interface ExamDoctorCompleteResponse {
  orderId: number
  resultId: number
  status: string
  statusText: string
}

// ===== 检验医生 =====

export interface LabDoctorOrder {
  orderId: number
  orderNo: string
  patientId: number
  patientName: string
  itemName: string
  sampleType: string
  departmentName: string
  clinicalDiagnosis: string
  purpose: string
  status: string
  statusText: string
  createdAt: string
}

export interface LabDoctorOrderDetail {
  orderId: number
  orderNo: string
  patientName: string
  itemName: string
  sampleType: string
  departmentName: string
  applyDoctorName: string
  clinicalDiagnosis: string
  purpose: string
  remark: string
  status: string
}

export interface LabDoctorStartResponse {
  orderId: number
  status: string
  statusText: string
}

export interface LabAiInterpretRequest {
  orderId: number
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation: string
}

export interface LabAiInterpretResponse {
  aiInterpretation: string
  modelUsed: boolean
  mockUsed: boolean
}

export interface LabDoctorCompleteRequest {
  orderId: number
  resultSummary: string
  abnormalFlags: string
  doctorInterpretation: string
  aiInterpretation: string
  remark?: string
}

export interface LabDoctorCompleteResponse {
  orderId: number
  resultId: number
  status: string
  statusText: string
}

// ===== 药房 =====

export interface PharmacyDispenseItem {
  drugName: string
  specification: string
  quantity: string
  stockEnough: boolean
}

export interface PharmacyDispensePrescription {
  prescriptionId: number
  prescriptionNo: string
  patientName: string
  diagnosis: string
  doctorName?: string
  status: string
  items: PharmacyDispenseItem[]
}

export interface PharmacyReturnPrescription {
  prescriptionId: number
  prescriptionNo: string
  patientName: string
  status: string
  items: any[]
}

export interface PharmacyConfirmRequest {
  prescriptionId: number
  reason?: string
}

export interface PharmacyConfirmResponse {
  prescriptionId: number
  status: string
  statusText: string
}

export interface PharmacyInventoryItem {
  inventoryId: number
  drugName: string
  specification: string
  stockQuantity: number
  warningThreshold: number
  enabled: boolean
  warning: boolean
}

export interface PharmacyInventoryUpdateRequest {
  inventoryId: number
  stockQuantity: number
  warningThreshold: number
  remark?: string
}

export interface PharmacyInventoryUpdateResponse {
  inventoryId: number
  drugName: string
  specification: string
  stockQuantity: number
  warningThreshold: number
  enabled: boolean
}

export interface PharmacyTransaction {
  transactionId: number
  transactionType: string
  prescriptionId: number
  patientName: string
  drugName: string
  specification: string
  quantity: number
  beforeStock: number
  afterStock: number
  operatorName: string
  createdAt: string
}

// ===== Function Calling =====

export interface FunctionCallRequest {
  scene: string
  prompt: string
  contextIds?: {
    patientId?: number
    registrationId?: number
  }
}

export interface FunctionCallToolCall {
  toolName: string
  arguments: Record<string, any>
  resultSummary: string
}

export interface FunctionCallResponse {
  content: string
  toolCallingMode: string
  toolCallUsed: boolean
  toolCalls: FunctionCallToolCall[]
  modelUsed: boolean
  mockUsed: boolean
  errorMessage: string
}

// ===== 通知（患者端同构） =====

export interface NotificationItem {
  id: number
  eventId: string
  messageType: string
  title: string
  content: string
  read: boolean
  deliveryStatus: string
  createdAt: string
}

export interface NotificationListResponse {
  unreadCount: number
  items: NotificationItem[]
}

export interface MarkNotificationReadResponse {
  id: number
  read: boolean
  unreadCount: number
}

export interface AsrConfigResponse {
  baseUrl: string
  model: string
  apiKey: string
}


// ===== 旧类型（兼容保留，逐步迁移后移除） =====

export interface Patient {
  id: number
  name: string
  age: number
  gender: string
  complaint: string
  risk: 'high' | 'mid' | 'low'
  queNo: string
  status: 'wait' | 'treating' | 'done'
  phone: string
  allergy: string
}

export interface AiExtractResult {
  chiefComplaint: string
  presentHistory: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
}

export interface Message {
  sender: 'patient' | 'doctor' | 'system'
  text: string
  timestamp?: string
}

export interface MedicalRecordFields {
  chiefComplaint: string
  presentHistory: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
}

export interface MedicalRecord {
  id: string
  patientId: number
  registrationId?: number
  patientName: string
  queNo: string
  doctorId: number
  doctorName: string
  createdAt: string
  status: string
  fields: MedicalRecordFields
}

export interface CreateMedicalRecordPayload {
  patientId: number
  fields: Partial<MedicalRecordFields>
}

export interface ExamItemOld {
  id: string
  name: string
  dept: string
  group: string
}

export interface ExamCategory {
  [category: string]: ExamItemOld[]
}

export interface LabItemOld {
  id: string
  name: string
  dept: string
}

export interface LabCategory {
  [category: string]: LabItemOld[]
}

export type OrderType = 'imaging' | 'functional' | 'endoscopy' | 'procedure' | 'lab'
export type OrderStatus = 'pending' | 'completed' | 'cancelled'

export interface OrderRecord {
  id: string
  patientId: number
  doctorId: string
  type: OrderType
  category: string
  status: OrderStatus
  result: string
  resultFile: string | null
  notes: string
  createdAt: string
  completedAt: string | null
}

export type PrescriptionStatus = 'approved' | 'dispensed' | 'returned'
export type PrescriptionType = 'dispense' | 'return'

export interface Prescription {
  id: number
  patientId: number
  outpatientNo: string
  patient: string
  drug: string
  doctor: string
  date: string
  status: PrescriptionStatus
  type: PrescriptionType
}

export interface InventoryItem {
  id: string
  name: string
  stock: number
  unit: string
  price: number
  supplier: string
}

export interface Transaction {
  id: string
  type: string
  drug: string
  qty: number
  patient: string
  outpatientNo: string
  operator: string
  time: string
}

// ===== 检查附件 =====
export type ExamAttachmentFileType =
  | 'ECG' | 'CT' | 'MRI' | 'ULTRASOUND' | 'XRAY' | 'PDF' | 'IMAGE' | 'OTHER'

export type ExamAttachmentStatus = 'CREATED' | 'READY' | 'DELETED'

export interface ExamAttachmentPresignRequest {
  orderId: number
  fileType?: ExamAttachmentFileType
  originalName: string
  mimeType: string
  sizeBytes: number
  description?: string
}

export interface ExamAttachmentPresignResponse {
  attachmentId: number
  uploadUrl: string
  objectKey: string
  bucketName: string
  expiryMinutes: number
  requiredContentType: string
}

export interface ExamAttachmentItem {
  id: number
  orderId: number
  patientId: number
  uploadedBy: number
  fileType: ExamAttachmentFileType
  originalName: string
  mimeType: string
  sizeBytes: number
  status: ExamAttachmentStatus
  description?: string | null
  createdAt: string
  confirmedAt?: string | null
  downloadUrl: string
}
