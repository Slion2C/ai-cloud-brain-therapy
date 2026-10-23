/** Keep post-login navigation inside this patient app. */
export function safePatientRedirect(value: unknown, fallback = '/'): string {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//') || /[\\\u0000-\u001f]/.test(value)) return fallback
  const path = value.split(/[?#]/, 1)[0]
  if (['/login', '/register', '/privacy', '/profile'].includes(path)) return fallback
  return value
}

export function patientProfileCompletionRequired(): boolean {
  try {
    return JSON.parse(localStorage.getItem('patientInfo') || 'null')?.profileCompleted === false
  } catch {
    return false
  }
}
