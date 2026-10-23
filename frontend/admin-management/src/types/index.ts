// ─── 患者管理 ───

// 患者列表项（管理端患者管理）
export interface AdminUser {
  patientId: number
  username: string
  name: string
  phone: string
  age?: number
  gender?: string
  enabled: boolean
  lastRegistration?: string
  lastVisit?: string
  regCount?: number
}

// 患者完整档案（抽屉详情页 Tab 1）
export interface PatientDetail {
  patientId: number
  username: string
  name: string
  phone: string
  age: number
  gender: string
  allergyHistory: string
  pastHistory: string
  currentMedication: string
  enabled: boolean
  createdAt: string
  updatedAt: string
}

// 挂号记录（抽屉详情页 Tab 2）
export interface PatientRegistration {
  registrationId: number
  registrationNo: string
  departmentName: string
  doctorName: string
  visitDate: string
  timeSlot: string
  status: string
  feeAmount: number
  paymentMethod: string
  queueNo: string
  createdAt: string
}

// 病历/就诊记录（抽屉详情页 Tab 3）
export interface PatientMedicalRecord {
  recordId: number
  visitTime: string
  departmentName: string
  doctorName: string
  chiefComplaint: string
  diagnosis: string
  treatmentAdvice: string
  aiGenerated: boolean
  doctorConfirmed: boolean
}

// 患者统计数据
export interface PatientStatistics {
  totalPatients: number
  newThisMonth: number
  visitThisMonth: number
  maleCount: number
  femaleCount: number
  unknownGenderCount: number
}

// 患者检查/检验工单（抽屉详情 Tab 3）
export interface PatientExamOrder {
  orderId: number
  orderNo: string
  itemName: string
  category: string
  doctorName: string
  status: string
  result: string
  createdAt: string
}

export interface PatientLabOrder {
  orderId: number
  orderNo: string
  itemName: string
  sampleType: string
  doctorName: string
  status: string
  result: string
  createdAt: string
}

// 处方药品明细
export interface PrescriptionItem {
  itemId: number
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
  notes?: string
}

// 患者处方记录（抽屉详情 Tab 4）
export interface PatientPrescription {
  prescriptionId: number
  prescriptionNo: string
  diagnosis: string
  doctorName: string
  doctorTitle?: string
  departmentName?: string
  status: string
  statusLabel?: string
  createdAt: string
  items: PrescriptionItem[]
}

// 医生账号
export interface Doctor {
  doctorAccountId: number
  username: string
  name: string
  roleId: string
  roleName: string
  departmentName: string
  title: string
  linkedDoctorId: number
  enabled: boolean
}

// 科室
export interface Department {
  departmentId: number
  name: string
  description: string
  enabled: boolean
}

// 排班
export interface Schedule {
  scheduleId: number
  doctorId: number
  doctorName: string
  departmentName: string
  scheduleDate: string
  timeSlot: string
  totalQuota: number
  leftQuota: number
  enabled: boolean
}

// 药品
export interface Drug {
  drugId: number
  drugName: string
  specification: string
  stockQuantity: number
  warningThreshold: number
  enabled: boolean
}

// 知识库文档（RAG）
export interface KnowledgeEntry {
  id: number
  title: string
  docType: string
  scene: string
  version: string
  chunkCount: number
  enabled: boolean
  vectorStatus: string
  vectorSyncedAt: string
  errorMessage?: string
}

// AI 日志
export interface AiLog {
  id: number
  scene: string
  model: string
  modelUsed: boolean
  mockUsed: boolean
  ragUsed: boolean
  requestSummary: string
  responseSummary: string | null
  errorMessage: string | null
  durationMillis: number
  createdAt: string
}

// 系统配置
export interface SystemConfig {
  id: string
  key: string
  value: string
  description: string
  updatedAt: string
}

// 管理员账号（管理端登录账号）
export interface AdminAccount {
  adminId: number
  username: string
  name: string
  roleId: string
  roleName?: string
  enabled: boolean
}

// 检查项目（API 返回字段为 name）
export interface ExamItem {
  itemId: number
  name: string
  category: string
  price: number
  enabled: boolean
}

// 检验项目（API 返回字段为 name）
export interface LabItem {
  itemId: number
  name: string
  category?: string
  sampleType: string
  price: number
  enabled: boolean
}

// 通知模板
export interface NotificationTemplate {
  id: number
  messageType: string
  receiverType: string
  sceneName: string
  titleTemplate: string
  contentTemplate: string
  templateEnabled: boolean
  websocketEnabled: boolean
  sseEnabled: boolean
  updatedAt: string
  remark?: string
}

// 通知审计日志
export interface NotificationAuditLog {
  id: number
  eventId: string
  receiverType: string
  receiverId: number
  messageType: string
  title: string
  content: string
  read: boolean
  deliveryStatus: 'DELIVERED' | 'FAILED' | 'PENDING' | 'ACKED'
  retryCount: number
  createdAt: string
  deliveredAt?: string | null
  lastError?: string | null
}

// Prompt 模板
export interface AiPrompt {
  id: number
  name: string
  module: string
  promptText: string
  enabled: boolean
  updatedAt: string
}

// 疾病规则
export interface DiseaseRule {
  id: number
  diseaseName: string
  departmentId: string
  departmentName: string
  keywords: string
  priority: number
  enabled: boolean
  updatedAt: string
}

// 检查/检验指标规则
export interface IndicatorRule {
  id: number
  indicatorName: string
  itemType: 'exam' | 'lab'
  normalRange: string
  unit: string
  criticalLow: string
  criticalHigh: string
  enabled: boolean
  updatedAt: string
}

// ─── 设备管理 ───

// 设备分类
export interface DeviceCategory {
  categoryId: number
  categoryName: string
  categoryCode: string
  enabled: boolean
  deviceCount: number
  remark: string
}

// 设备
export interface Device {
  deviceId: number
  deviceCode: string
  deviceName: string
  groupCode?: string
  groupName?: string
  resourceKind?: 'EXAM' | 'LAB' | string
  categoryId: number
  categoryName: string
  departmentId: number
  departmentName: string
  manufacturer: string
  model: string
  location: string
  status: 'ENABLED' | 'STOPPED' | 'USING' | 'MAINTENANCE' | 'ABNORMAL'
  purchaseDate: string
  lastMaintenanceAt: string
  usageCount: number
  maintenanceCount: number
  abnormalCount: number
  remark: string
  createdAt: string
  updatedAt: string
}

export interface DeviceGroup {
  groupCode: string
  groupName: string
  resourceKind: 'EXAM' | 'LAB' | string
  requiredDeviceCount: number
  totalCount: number
  availableCount: number
  busyCount: number
  unavailableCount: number
}

// 设备维保记录
export interface DeviceMaintenanceRecord {
  maintenanceId: number
  deviceId: number
  deviceName: string
  maintenanceType: 'ROUTINE' | 'MAINTENANCE' | 'REPAIR' | 'INSPECTION'
  description: string
  result?: string | null
  operatorName: string
  maintenanceTime: string
  nextMaintenanceDate?: string
  remark?: string
  deviceStatus?: Device['status']
  createdAt?: string
}

// 设备使用记录
export interface DeviceUsageRecord {
  usageId: number
  deviceId: number
  deviceName: string
  examOrderNo: string
  examOrderId: number
  patientName: string
  doctorName: string
  resultStatus: string
  usedAt: string
  duration?: number
  source?: string
  operatorName?: string
  completedByName?: string
  completedAt?: string
}

// 设备统计
export interface DeviceStatistics {
  totalDevices: number
  usageCount: number
  maintenanceCount: number
  abnormalCount: number
  usageRate: number
}

// ─── RBAC 权限管理 ───

// ─── RBAC 角色 ───
export interface RbacRole {
  roleId: number
  roleName: string
  roleCode: string
  description?: string
  enabled: boolean
  menus: string[]
  permissions: string[]
  updatedAt: string
}

// RBAC 菜单
export interface RbacMenu {
  menuId: number
  parentId: number | null
  menuName: string
  menuCode: string
  path: string
  component: string
  icon: string
  sortOrder: number
  enabled: boolean
  children?: RbacMenu[]
}

// RBAC 权限点
export interface RbacPermission {
  permissionId: number
  permissionName: string
  permissionCode: string
  apiPattern: string
  method: string
  module?: string
  path?: string
  enabled: boolean
}

// ─── 统计概览 ───

// 统计概览
export interface StatisticsOverview {
  visitCount: number
  completedVisitCount: number
  prescriptionCount: number
  examOrderCount: number
  labOrderCount: number
  pharmacyDispenseCount: number
  deviceUsageCount: number
  highRiskCount: number
}

// 医生排行
export interface DoctorRanking {
  doctorId: number
  doctorName: string
  departmentName: string
  visitCount: number
  completedVisitCount: number
  completionRate: number
  prescriptionCount: number
  highRiskPrescriptionCount: number
}

// 科室统计
export interface DepartmentStats {
  departmentId: number
  departmentName: string
  visitCount: number
  completedVisitCount: number
  prescriptionCount: number
  examOrderCount: number
  labOrderCount: number
}

// 药房统计
export interface PharmacyStats {
  dispenseCount: number
  returnCount: number
  inventoryWarningCount: number
  nearExpireBatchCount: number
  expiredBatchCount: number
}

// 检查检验统计
export interface InspectionStats {
  examOrderCount: number
  examCompletedCount: number
  labOrderCount: number
  labCompletedCount: number
  abnormalResultCount: number
  completionRate: number
}

// 处方统计
export interface PrescriptionStats {
  prescriptionCount: number
  approvedCount: number
  rejectedCount: number
  highRiskCount: number
  topDrugs: TopDrug[]
}

export interface TopDrug {
  drugId: number
  drugName: string
  quantity: number
  unit: string
}
