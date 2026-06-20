// 医生工作站角色定义
export interface RoleDefinition {
  id: RoleId
  label: string
}

export type RoleId = 'doctor' | 'exam' | 'lab' | 'pharmacy'

// 患者基础信息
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

// AI 提取结果
export interface AiExtractResult {
  chiefComplaint: string
  presentHistory: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
}

// 对话消息
export interface Message {
  sender: 'patient' | 'doctor' | 'system'
  text: string
  timestamp?: string
}

// 病历字段
export interface MedicalRecordFields {
  chiefComplaint: string
  presentHistory: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
}

// 病历记录
export interface MedicalRecord {
  id: string
  patientId: number
  patientName: string
  queNo: string
  doctorId: number
  doctorName: string
  createdAt: string
  status: string
  fields: MedicalRecordFields
}

// 创建病历的请求负载
export interface CreateMedicalRecordPayload {
  patientId: number
  fields: Partial<MedicalRecordFields>
}

// ===== mockData 数据模型 =====

// 检查项目
export interface ExamItem {
  id: string
  name: string
  dept: string
  group: string
}

export interface ExamCategory {
  [category: string]: ExamItem[]
}

// 检验项目
export interface LabItem {
  id: string
  name: string
  dept: string
}

export interface LabCategory {
  [category: string]: LabItem[]
}

// 检查/检验订单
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

// 处方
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

// 库存
export interface InventoryItem {
  id: string
  name: string
  stock: number
  unit: string
  price: number
  supplier: string
}

// 交易记录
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
