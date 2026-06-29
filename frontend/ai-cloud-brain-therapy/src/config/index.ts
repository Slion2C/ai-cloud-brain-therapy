function envStr(key: string, fallback: string): string {
  const v = import.meta.env[key]
  return v !== undefined && v !== null ? v : fallback
}

export const config = {
  useMock: import.meta.env.VITE_USE_MOCK === 'true',
  apiBaseUrl: envStr('VITE_API_BASE_URL', 'http://localhost:8080'),
}

