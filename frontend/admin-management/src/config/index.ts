// ================================================================
// 应用配置
// ================================================================

/** 是否启用 Mock 模式 */
export const useMock = import.meta.env.VITE_USE_MOCK !== 'false'

/** API 基础地址
 *  .env 中 VITE_API_BASE_URL= 设为空字符串时，请求走 Vite proxy（/api -> backend）
 *  只有未定义时才 fallback 到 /api/admin
 */
export const apiBaseUrl = import.meta.env.VITE_API_BASE_URL !== undefined
  ? import.meta.env.VITE_API_BASE_URL
  : '/api/admin'

/** 请求超时时间 (ms) */
export const requestTimeout = 15000
