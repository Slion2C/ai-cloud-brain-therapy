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

/** 请求超时时间 (ms) */
export const requestTimeout = 15000
