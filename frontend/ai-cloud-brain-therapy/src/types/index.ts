// 用户/患者会话
export interface PatientInfo {
  id?: number
  name?: string
  phone?: string
  idCard?: string
  avatar?: string
}

// 分诊步骤
export interface TriageStep {
  id: string
  label: string
  question: string
  suggestions?: string[]
  freeform?: boolean
  painSelector?: boolean
}

// 医生卡片
export interface DoctorCard {
  name: string
  title: string
  dept: string
  tags: string[]
  rating: number
  years?: number
  available?: number
}

// 科室分类
export interface DeptCategory {
  name: string
  depts: DeptItem[]
}

export interface DeptItem {
  name: string
  sub: string
  count: number
}

// 消息
export interface TriageMessage {
  id: number
  type: 'user' | 'ai'
  content: string
  extras?: Record<string, any>
}

// 挂号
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
