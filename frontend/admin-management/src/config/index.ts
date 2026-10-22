// ================================================================
// 应用配置
// ================================================================

/** 是否启用 Mock 模式，默认连接真实后端 */
export const useMock = import.meta.env.VITE_USE_MOCK === 'true'

/** API 基础地址
 *  .env 中 VITE_API_BASE_URL= 设为空字符串时，请求走 Vite proxy（/api -> backend）
 *  路径由调用方提供；未定义时使用同源请求
 */
export const apiBaseUrl = import.meta.env.VITE_API_BASE_URL !== undefined
  ? import.meta.env.VITE_API_BASE_URL
  : ''

/** 学生注册链接使用同一公网域名下的医生工作站；开发时可用环境变量覆盖。 */
export const doctorAppUrl = import.meta.env.VITE_DOCTOR_APP_URL
  || (import.meta.env.DEV ? 'http://127.0.0.1:5174/doctor' : '/doctor')

/** A copied invitation must remain usable outside the current browser page. */
export function buildStudentRegisterLink(code: string, appUrl = doctorAppUrl, origin = window.location.origin) {
  const root = `${appUrl.trim().replace(/\/+$/, '')}/student-register/${encodeURIComponent(code)}`
  const url = new URL(root, origin)
  url.searchParams.set('invite', code)
  return url.href
}

/** 请求超时时间 (ms) */
export const requestTimeout = 15000
