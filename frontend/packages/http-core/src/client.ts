export interface ApiClientOptions {
  baseUrl?: string | (() => string)
  fetchImpl?: typeof fetch
  getToken?: () => string | null | undefined
  timeoutMs?: number
  headers?: Record<string, string> | (() => Record<string, string>)
  retryDelaysMs?: readonly number[]
  retryableStatuses?: readonly number[]
  retryNetworkErrors?: boolean
  unauthorizedStatus?: number
  onUnauthorized?: () => void
}

export interface ApiRequestOptions {
  method?: string
  headers?: Record<string, string>
  body?: BodyInit | null
  timeoutMs?: number
  signal?: AbortSignal
  skipAuth?: boolean
  skipRetry?: boolean
}

export interface ApiClient {
  request(path: string, options?: ApiRequestOptions): Promise<Response>
  get(path: string, options?: ApiRequestOptions): Promise<Response>
  post(path: string, options?: ApiRequestOptions): Promise<Response>
  put(path: string, options?: ApiRequestOptions): Promise<Response>
  del(path: string, options?: ApiRequestOptions): Promise<Response>
}

const DEFAULT_RETRY_DELAYS = [200, 400, 800] as const
const DEFAULT_RETRYABLE_STATUSES = [502, 503, 504] as const
const DEFAULT_TIMEOUT_MS = 30000

function resolveBaseUrl(baseUrl: ApiClientOptions['baseUrl']): string {
  if (typeof baseUrl === 'function') return baseUrl()
  return baseUrl || ''
}

function waitForRetry(delayMs: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, delayMs))
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError'
}

function createTimeoutController(timeoutMs: number, externalSignal?: AbortSignal): {
  signal: AbortSignal
  cleanup: () => void
  didTimeout: () => boolean
} {
  const controller = new AbortController()
  let timedOut = false
  const timer = timeoutMs > 0
    ? setTimeout(() => {
        timedOut = true
        controller.abort()
      }, timeoutMs)
    : null

  const onExternalAbort = () => controller.abort(externalSignal?.reason)
  if (externalSignal) {
    if (externalSignal.aborted) controller.abort(externalSignal.reason)
    else externalSignal.addEventListener('abort', onExternalAbort, { once: true })
  }

  return {
    signal: controller.signal,
    didTimeout: () => timedOut,
    cleanup: () => {
      if (timer) clearTimeout(timer)
      externalSignal?.removeEventListener('abort', onExternalAbort)
    },
  }
}

export function createApiClient(options: ApiClientOptions = {}): ApiClient {
  const retryDelays = options.retryDelaysMs ?? DEFAULT_RETRY_DELAYS
  const retryableStatuses = new Set(options.retryableStatuses ?? DEFAULT_RETRYABLE_STATUSES)
  const retryNetworkErrors = options.retryNetworkErrors ?? true

  async function executeRequest(path: string, requestOptions: ApiRequestOptions = {}): Promise<Response> {
    const method = (requestOptions.method || 'GET').toUpperCase()
    const headers: Record<string, string> = {
      ...(typeof options.headers === 'function' ? options.headers() : options.headers),
      ...(requestOptions.headers || {}),
    }
    if (!requestOptions.skipAuth) {
      const token = options.getToken?.()
      if (token && !headers.Authorization && !headers.authorization) {
        headers.Authorization = `Bearer ${token}`
      }
    }

    const url = /^https?:\/\//i.test(path) ? path : `${resolveBaseUrl(options.baseUrl)}${path}`
    const timeoutMs = requestOptions.timeoutMs ?? options.timeoutMs ?? DEFAULT_TIMEOUT_MS
    const canRetry = method === 'GET' && !requestOptions.skipRetry
    const maxAttempts = canRetry ? retryDelays.length + 1 : 1

    for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
      const timeout = createTimeoutController(timeoutMs, requestOptions.signal)
      try {
        const fetchImpl = options.fetchImpl ?? globalThis.fetch
        const response = await fetchImpl(url, {
          method,
          headers,
          body: requestOptions.body,
          signal: timeout.signal,
        })

        if (response.status === options.unauthorizedStatus && options.onUnauthorized) {
          options.onUnauthorized()
        }

        const shouldRetryStatus = canRetry
          && retryableStatuses.has(response.status)
          && attempt < retryDelays.length
        if (shouldRetryStatus) {
          await waitForRetry(retryDelays[attempt])
          continue
        }
        return response
      } catch (error) {
        if (requestOptions.signal?.aborted || isAbortError(error) || !canRetry || !retryNetworkErrors) {
          if (isAbortError(error) && timeout.didTimeout()) {
            throw new DOMException('Request timed out', 'AbortError')
          }
          throw error
        }
        if (!(error instanceof TypeError) || attempt >= retryDelays.length) throw error
        await waitForRetry(retryDelays[attempt])
      } finally {
        timeout.cleanup()
      }
    }

    throw new Error('API request retry loop exhausted')
  }

  return {
    request: executeRequest,
    get: (path, requestOptions) => executeRequest(path, { ...requestOptions, method: 'GET' }),
    post: (path, requestOptions) => executeRequest(path, { ...requestOptions, method: 'POST' }),
    put: (path, requestOptions) => executeRequest(path, { ...requestOptions, method: 'PUT' }),
    del: (path, requestOptions) => executeRequest(path, { ...requestOptions, method: 'DELETE' }),
  }
}
