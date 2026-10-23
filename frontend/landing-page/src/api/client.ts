import { config } from '@/config'

export type LandingRole = 'patient' | 'doctor'
export type DoctorRoleId = 'doctor' | 'exam' | 'lab' | 'pharmacy' | 'student'

export interface PatientLoginRequest {
  loginMode?: 'PASSWORD' | 'PHONE_CODE'
  username: string
  password: string
  captchaCode: string
  captchaToken: string
  deviceId: string
  rememberPassword?: boolean
  privacyConsent?: boolean
}

export interface PatientLoginResponse {
  token: string
  tokenType?: string
  expiresIn?: number
  patient?: Record<string, unknown>
  newlyRegistered?: boolean
  profileCompletionRequired?: boolean
  [key: string]: unknown
}

export interface DoctorLoginRequest {
  username: string
  password: string
}

export interface DoctorLoginResponse {
  token: string
  tokenType?: string
  expiresIn?: number
  doctor?: Record<string, unknown> & { roleId?: string }
  [key: string]: unknown
}

export interface CaptchaResponse {
  captchaToken: string
  [key: string]: unknown
}

export type LandingMockHandler = (body: unknown) => unknown | Promise<unknown>
const mockHandlers = new Map<string, LandingMockHandler>()

/** Register a deterministic handler in VITE_USE_MOCK mode (used by demos/tests). */
export function registerLandingMock(path: string, handler: LandingMockHandler): void {
  mockHandlers.set(path, handler)
}

export function clearLandingMocks(): void {
  mockHandlers.clear()
}

function endpoint(path: string): string {
  if (/^https?:\/\//i.test(path)) return path
  const normalizedPath = path.startsWith('/') ? path : `/${path}`
  return `${config.apiBaseUrl}${normalizedPath}`
}

export class LandingRequestError extends Error {
  readonly status?: number
  readonly code?: number | string
  readonly kind: 'network' | 'http' | 'business' | 'response'

  constructor(message: string, kind: LandingRequestError['kind'], status?: number, code?: number | string) {
    super(message)
    this.name = 'LandingRequestError'
    this.kind = kind
    this.status = status
    this.code = code
  }
}

function errorMessage(payload: unknown, fallback: string): string {
  if (payload && typeof payload === 'object') {
    const value = payload as Record<string, unknown>
    if (typeof value.message === 'string' && value.message.trim()) return value.message
    if (typeof value.error === 'string' && value.error.trim()) return value.error
  }
  return fallback
}

/** Request wrapper that understands the project's {code, message, data} envelope. */
export async function requestJson<T>(path: string, body?: unknown, init: RequestInit = {}): Promise<T> {
  if (config.useMock) {
    const handler = mockHandlers.get(path)
    if (!handler) throw new LandingRequestError(`未配置模拟接口：${path}`, 'network')
    const result = await handler(body)
    const payload = result && typeof result === 'object' ? result as Record<string, unknown> : { data: result }
    if ((typeof payload.code === 'number' || typeof payload.code === 'string') && payload.code !== 200 && payload.code !== '200') {
      throw new LandingRequestError(errorMessage(payload, '请求失败'), 'business', undefined, payload.code)
    }
    return (('data' in payload) ? payload.data : payload) as T
  }

  const headers = new Headers(init.headers)
  if (body !== undefined && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  let response: Response
  try {
    response = await fetch(endpoint(path), {
      ...init,
      method: init.method || (body === undefined ? 'GET' : 'POST'),
      headers,
      body: body === undefined ? init.body : JSON.stringify(body),
    })
  } catch (cause) {
    const detail = cause instanceof Error ? `：${cause.message}` : ''
    throw new LandingRequestError(`网络连接失败${detail}`, 'network')
  }

  let payload: unknown = null
  try { payload = await response.json() } catch {
    if (!response.ok) throw new LandingRequestError(`服务暂时不可用（${response.status}）`, 'http', response.status)
    throw new LandingRequestError('服务返回了无法识别的响应', 'response', response.status)
  }
  const record = payload && typeof payload === 'object' ? payload as Record<string, unknown> : {}
  const code = typeof record.code === 'number' || typeof record.code === 'string' ? record.code : undefined
  if (!response.ok) throw new LandingRequestError(errorMessage(payload, `请求失败（${response.status}）`), 'http', response.status, code)
  if (code !== undefined && code !== 200 && code !== '200') {
    throw new LandingRequestError(errorMessage(payload, '请求失败'), 'business', response.status, code)
  }
  return ('data' in record ? record.data : payload) as T
}

function ensureToken<T extends { token?: unknown }>(payload: T): T & { token: string } {
  if (typeof payload?.token !== 'string' || !payload.token.trim()) {
    throw new LandingRequestError('登录响应缺少有效令牌', 'response')
  }
  return payload as T & { token: string }
}

export function savePatientSession(payload: PatientLoginResponse): void {
  const session = ensureToken(payload)
  localStorage.setItem('patientToken', session.token)
  if (session.patient !== undefined) localStorage.setItem('patientInfo', JSON.stringify(session.patient))
  else localStorage.removeItem('patientInfo')
  window.dispatchEvent(new Event('patient-session-changed'))
}

export function saveDoctorSession(payload: DoctorLoginResponse): void {
  const session = ensureToken(payload)
  const doctor = session.doctor || {}
  const roleId = typeof doctor.roleId === 'string' ? doctor.roleId : ''
  localStorage.setItem('doctorToken', session.token)
  localStorage.setItem('doctorInfo', JSON.stringify(doctor))
  if (roleId) localStorage.setItem('doctorRoleId', roleId)
  else localStorage.removeItem('doctorRoleId')
  window.dispatchEvent(new Event('doctor-session-changed'))
}

export function clearPatientSession(): void {
  localStorage.removeItem('patientToken')
  localStorage.removeItem('patientInfo')
  window.dispatchEvent(new Event('patient-session-changed'))
}

export function clearDoctorSession(): void {
  localStorage.removeItem('doctorToken')
  localStorage.removeItem('doctorInfo')
  localStorage.removeItem('doctorRoleId')
  window.dispatchEvent(new Event('doctor-session-changed'))
}

export function getPatientToken(): string | null { return localStorage.getItem('patientToken') }
export function getDoctorToken(): string | null { return localStorage.getItem('doctorToken') }
export function getDoctorRoleId(): string | null { return localStorage.getItem('doctorRoleId') }

export function isLoggedIn(role: LandingRole): boolean {
  return Boolean(role === 'patient' ? getPatientToken() : getDoctorToken())
}

/**
 * Development-only bridge for the separately served patient/doctor apps.
 * localStorage is isolated by port, so a same-window navigation would lose
 * the session. The token stays in the URL fragment (never sent to the
 * gateway) and the destination app removes it before mounting.
 */
export function addLocalSessionHandoff(target: string, role: LandingRole): string {
  const token = role === 'patient' ? getPatientToken() : getDoctorToken()
  if (!token) return target
  let url: URL
  try { url = new URL(target, window.location.origin) } catch { return target }
  const loopback = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname)
  if (!loopback || url.origin === window.location.origin) return target
  const payload = {
    role,
    token,
    roleId: role === 'doctor' ? getDoctorRoleId() : undefined,
    hash: url.hash.replace(/^#/, ''),
  }
  url.hash = `landing_handoff=${encodeURIComponent(JSON.stringify(payload))}`
  return url.toString()
}

export async function sendCaptcha(phone: string): Promise<CaptchaResponse> {
  return requestJson<CaptchaResponse>('/api/auth/captcha/send', { phone })
}

export async function patientLogin(payload: PatientLoginRequest): Promise<PatientLoginResponse> {
  const session = await requestJson<PatientLoginResponse>('/api/patient/login', payload)
  savePatientSession(session)
  return session
}

export async function doctorLogin(request: DoctorLoginRequest): Promise<DoctorLoginResponse>
export async function doctorLogin(username: string, password: string): Promise<DoctorLoginResponse>
export async function doctorLogin(usernameOrRequest: string | DoctorLoginRequest, password?: string): Promise<DoctorLoginResponse> {
  const credentials = typeof usernameOrRequest === 'string'
    ? { username: usernameOrRequest, password: password || '' }
    : usernameOrRequest
  const session = await requestJson<DoctorLoginResponse>('/api/doctor/login', credentials)
  saveDoctorSession(session)
  return session
}

const ROLE_HOME: Record<DoctorRoleId, string> = {
  doctor: '/workbench',
  exam: '/exam-workbench',
  lab: '/lab-workbench',
  pharmacy: '/pharmacy-workbench',
  student: '/training',
}

/** Accept only an internal path; absolute and protocol-relative redirects are rejected. */
export function safeRedirect(value: unknown): string | undefined {
  if (typeof value !== 'string' || !value || !value.startsWith('/') || value.startsWith('//') || value.includes('\\') || /%2f|%5c/i.test(value)) return undefined
  try {
    const parsed = new URL(value, 'https://landing.invalid')
    if (parsed.origin !== 'https://landing.invalid') return undefined
    return `${parsed.pathname}${parsed.search}${parsed.hash}`
  } catch { return undefined }
}

function joinAppUrl(base: string, path: string): string {
  const absoluteBase = /^https?:\/\//i.test(base)
  const url = new URL(base, window.location.origin)
  const parsedPath = new URL(path, 'https://landing.invalid')
  const basePath = url.pathname.replace(/\/+$/, '')
  url.pathname = `${basePath}/${parsedPath.pathname.replace(/^\/+/, '')}`.replace(/\/+/g, '/') || '/'
  url.search = parsedPath.search
  url.hash = parsedPath.hash
  return absoluteBase ? url.toString() : `${url.pathname}${url.search}${url.hash}`
}

export function continueUrl(role: LandingRole, requestedRedirect?: string): string {
  if (role === 'patient') {
    let incomplete = false
    try { incomplete = JSON.parse(localStorage.getItem('patientInfo') || '{}').profileCompleted === false }
    catch { /* Corrupt cached profiles will be reloaded by the patient app. */ }
    return joinAppUrl(config.patientAppUrl, incomplete ? '/profile?onboarding=1' : safeRedirect(requestedRedirect) || '/')
  }
  const roleId = getDoctorRoleId() as DoctorRoleId | null
  const path = roleId === 'doctor' ? safeRedirect(requestedRedirect) || ROLE_HOME.doctor : ROLE_HOME[roleId || 'doctor']
  return joinAppUrl(config.doctorAppUrl, path)
}

export const getContinueUrl = continueUrl

// A small deterministic mock keeps the standalone portal usable when the
// gateway is not running. Tests can replace these handlers with
// registerLandingMock to exercise failures and alternate role responses.
if (config.useMock) {
  registerLandingMock('/api/auth/captcha/send', () => ({
    code: 200,
    data: { captchaToken: 'landing-mock-captcha', expiresIn: 300 },
  }))
  registerLandingMock('/api/patient/login', (body) => {
    const payload = body as Partial<PatientLoginRequest> | undefined
    if (!payload?.username || payload.password === 'error') {
      return { code: 401, message: '账号或密码错误' }
    }
    return {
      code: 200,
      data: {
        token: `landing-patient-${payload.username}`,
        patient: { username: payload.username, name: '演示患者' },
      },
    }
  })
  registerLandingMock('/api/doctor/login', (body) => {
    const payload = body as Partial<DoctorLoginRequest> | undefined
    if (!payload?.username || payload.password === 'error') {
      return { code: 401, message: '账号或密码错误' }
    }
    const roleId = ['exam', 'lab', 'pharmacy', 'student'].includes(payload.username) ? payload.username : 'doctor'
    return {
      code: 200,
      data: {
        token: `landing-doctor-${payload.username}`,
        doctor: { username: payload.username, roleId },
      },
    }
  })
}

