// 用户
export interface AdminUser {
  id: number
  name: string
  account: string
  role: string
  phone: string
  status: 'active' | 'inactive'
  createdAt: string
}

// 医生
export interface Doctor {
  id: string
  name: string
  dept: string
  title: string
  specialty: string
  status: 'active' | 'inactive'
}

// 科室
export interface Department {
  id: string
  name: string
  parent: string
  intro: string
  status: 'active' | 'inactive'
}

// 排班
export interface Schedule {
  id: string
  dept: string
  doctor: string
  date: string
  timeSlot: string
  maxCount: number
  booked?: number
  status: 'active' | 'inactive'
}

// 药品
export interface Drug {
  id: string
  name: string
  category: string
  spec: string
  manufacturer: string
  price: number
  stock: number
  status: 'active' | 'inactive'
  usage?: string
  taboo?: string
  note?: string
  unit?: string
}

// 知识库条目
export interface KnowledgeEntry {
  id: string
  title: string
  category: string
  summary: string
  updatedAt: string
  status: 'published' | 'draft'
}

// AI 日志
export interface AiLog {
  id: string
  user: string
  action: string
  model: string
  tokens: number
  duration: number
  status: 'success' | 'failed'
  createdAt: string
  module?: string
  role?: string
  summary?: string
  isMock?: boolean
  error?: string
  time?: string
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
  id: number
  name: string
  account: string
  role: string
  phone: string
  email: string
  lastLoginAt: string
  status: 'active' | 'inactive'
  createdAt: string
}

// 检查项目
export interface ExamItem {
  id: number
  name: string
  departmentId: string
  departmentName: string
  category: string
  duration: number
  price: number
  status: 'active' | 'inactive'
  createdAt: string
}

// 检验项目
export interface LabItem {
  id: number
  name: string
  departmentId: string
  departmentName: string
  category: string
  sampleType: string
  turnaroundTime: number
  price: number
  status: 'active' | 'inactive'
  createdAt: string
}

// 通知模板
export interface NotificationTemplate {
  id: number
  name: string
  type: string
  channel: string
  title: string
  content: string
  enabled: boolean
  updatedAt: string
}

// 通知审计日志
export interface NotificationAuditLog {
  id: number
  templateId: number
  templateName: string
  recipient: string
  channel: string
  status: 'sent' | 'failed' | 'pending'
  sentAt: string
  error?: string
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
  categoryId: number
  categoryName: string
  departmentId: number
  departmentName: string
  manufacturer: string
  model: string
  location: string
  status: 'ENABLED' | 'STOPPED' | 'MAINTENANCE' | 'ABNORMAL'
  purchaseDate: string
  lastMaintenanceAt: string
  usageCount: number
  maintenanceCount: number
  abnormalCount: number
  remark: string
  createdAt: string
  updatedAt: string
}

// 设备维保记录
export interface DeviceMaintenanceRecord {
  recordId: number
  deviceId: number
  deviceName: string
  type: 'MAINTENANCE' | 'REPAIR' | 'INSPECTION'
  description: string
  handler: string
  cost: number
  happenedAt: string
  createdAt: string
}

// 设备使用记录
export interface DeviceUsageRecord {
  recordId: number
  deviceId: number
  deviceName: string
  examOrderId: number
  patientName: string
  doctorName: string
  usedAt: string
  duration: number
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
  path: string
  icon: string
  sort: number
  enabled: boolean
  children?: RbacMenu[]
}

// RBAC 权限点
export interface RbacPermission {
  permissionId: number
  permissionName: string
  permissionCode: string
  module: string
  method: string
  path: string
  enabled: boolean
}

// ─── 统计概览 ───

// 统计概览
export interface StatisticsOverview {
  todayRegistrations: number
  todayConsultations: number
  todayPrescriptions: number
  todayExamOrders: number
  todayLabOrders: number
  activeDoctors: number
  availableBeds: number
  pendingReviews: number
  highRiskPrescriptions: number
}

// 医生排行
export interface DoctorRanking {
  doctorName: string
  departmentName: string
  consultationCount: number
  completionRate: number
  prescriptionCount: number
}

// 科室统计
export interface DepartmentStats {
  departmentName: string
  registrationCount: number
  consultationCount: number
  revenue: number
}

// 药房统计
export interface PharmacyStats {
  dispenseCount: number
  returnCount: number
  inventoryWarningCount: number
  nearExpireBatchCount: number
  expiredBatchCount: number
}
