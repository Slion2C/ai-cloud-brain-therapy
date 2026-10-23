/** Runtime configuration for the public landing application.
 *
 * Empty `VITE_API_BASE_URL` deliberately means same-origin. The dev proxy
 * and the production gateway both expose the `/api` prefix, so request paths
 * remain `/api/...` and are never assembled in components.
 */

export function normalizeBaseUrl(value: unknown, fallback = ''): string {
  const raw = typeof value === 'string' ? value.trim() : ''
  const candidate = raw || fallback
  if (!candidate) return ''
  return candidate.replace(/\/+$/, '')
}

export function normalizeAppUrl(value: unknown, fallback: string): string {
  const raw = typeof value === 'string' ? value.trim() : ''
  const candidate = raw || fallback
  // App URLs are controlled deployment configuration. Keep the path (for
  // example /doctor/) but remove duplicate trailing separators.
  return candidate.replace(/\/+$/, '') || '/'
}

export const config = {
  // Keep these as direct import.meta.env accesses so Vite replaces custom
  // variables in production builds. Dynamic property access is not statically
  // analyzable and silently falls back to localhost in the generated bundle.
  apiBaseUrl: normalizeBaseUrl(import.meta.env.VITE_API_BASE_URL, ''),
  // Production is served as one origin. Development overrides these values
  // in .env.development so local standalone apps keep their own ports.
  patientAppUrl: normalizeAppUrl(import.meta.env.VITE_PATIENT_APP_URL, '/patient'),
  doctorAppUrl: normalizeAppUrl(import.meta.env.VITE_DOCTOR_APP_URL, '/doctor'),
  mockCaptchaCode: import.meta.env.VITE_MOCK_CAPTCHA_CODE || '123456',
  useMock: import.meta.env.VITE_USE_MOCK === 'true',
} as const

export type LandingConfig = typeof config
