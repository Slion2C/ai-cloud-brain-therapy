export type LandingRole = 'patient' | 'doctor'
export type DoctorRoleId = 'doctor' | 'exam' | 'lab' | 'pharmacy' | 'student'

export interface ApiEnvelope<T = unknown> {
  code?: number | string
  message?: string
  msg?: string
  data?: T
  total?: number
  items?: T[]
  [key: string]: unknown
}

export interface SessionHandoffPayload {
  role?: unknown
  token?: unknown
  roleId?: unknown
  hash?: unknown
  patient?: unknown
  [key: string]: unknown
}

export interface NotificationEvent {
  type: string
  id?: string | number
  [key: string]: unknown
}

export class ApiRequestError extends Error {
  readonly status?: number
  readonly code?: number | string
  readonly kind: 'network' | 'http' | 'business' | 'response' | 'protocol'

  constructor(message: string, kind: ApiRequestError['kind'], status?: number, code?: number | string) {
    super(message)
    this.name = 'ApiRequestError'
    this.kind = kind
    this.status = status
    this.code = code
  }
}
