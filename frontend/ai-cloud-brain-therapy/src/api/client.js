const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'

export function getPatientToken() {
  return localStorage.getItem('patientToken')
}

export function savePatientSession(loginData) {
  localStorage.setItem('patientToken', loginData.token)
  localStorage.setItem('patientInfo', JSON.stringify(loginData.patient))
  window.dispatchEvent(new Event('patient-session-changed'))
}

export function clearPatientSession() {
  localStorage.removeItem('patientToken')
  localStorage.removeItem('patientInfo')
  window.dispatchEvent(new Event('patient-session-changed'))
}

export async function apiRequest(path, options = {}) {
  const headers = {
    'Content-Type': 'application/json',
    ...(options.headers || {})
  }
  const token = getPatientToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers
  })

  let payload
  try {
    payload = await response.json()
  } catch (error) {
    throw new Error('后端响应格式异常')
  }

  if (response.status === 401 || payload.code === 401) {
    clearPatientSession()
    if (window.location.pathname !== '/login') {
      window.location.href = '/login'
    }
    throw new Error(payload.message || '登录已失效，请重新登录')
  }

  if (!response.ok || payload.code !== 200) {
    throw new Error(payload.message || '请求失败')
  }

  return payload.data
}

export function postJson(path, body) {
  return apiRequest(path, {
    method: 'POST',
    body: JSON.stringify(body)
  })
}

export function getJson(path) {
  return apiRequest(path, { method: 'GET' })
}



export function fetchNotifications() {
  return apiRequest('/api/notifications')
}

export function markNotificationRead(notificationId) {
  return apiRequest(`/api/notifications/${encodeURIComponent(notificationId)}/read`, {
    method: 'POST'
  })
}
