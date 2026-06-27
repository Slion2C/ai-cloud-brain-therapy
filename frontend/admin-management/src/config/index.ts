// ================================================================
// 应用配置
// ================================================================

/** 是否启用 Mock 模式 */
export const useMock = import.meta.env.VITE_USE_MOCK !== 'false'

/** API 基础地址 */
export const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api/admin'

/** 请求超时时间 (ms) */
export const requestTimeout = 15000
