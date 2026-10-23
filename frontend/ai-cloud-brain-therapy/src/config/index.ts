function envStr(key: string, fallback: string): string {
  const v = import.meta.env[key]
  return v !== undefined && v !== null ? v : fallback
}

export const config = {
  useMock: import.meta.env.VITE_USE_MOCK === 'true',
  patientClinicalV2: import.meta.env.VITE_PATIENT_CLINICAL_V2 !== 'false',
  // Production pages are served by Nginx, which proxies the /api paths.
  // Keep the browser request same-origin when no explicit API host is supplied.
  apiBaseUrl: envStr('VITE_API_BASE_URL', ''),
}

