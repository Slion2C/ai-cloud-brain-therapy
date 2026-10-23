import { computed, ref } from 'vue'
import {
  continueUrl,
  doctorLogin,
  getDoctorRoleId,
  getDoctorToken,
  getPatientToken,
  isLoggedIn,
  patientLogin,
  sendCaptcha,
  type DoctorLoginResponse,
  type DoctorLoginRequest,
  type LandingRole,
  type PatientLoginRequest,
  type PatientLoginResponse,
} from '@/api/client'

export function useLandingAuth() {
  const loading = ref(false)
  const error = ref('')
  const lastRole = ref<LandingRole | null>(null)

  async function loginPatient(payload: PatientLoginRequest): Promise<PatientLoginResponse> {
    loading.value = true
    error.value = ''
    try {
      const result = await patientLogin(payload)
      lastRole.value = 'patient'
      return result
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '患者登录失败'
      throw cause
    } finally { loading.value = false }
  }

  async function loginDoctor(usernameOrRequest: string | DoctorLoginRequest, password?: string): Promise<DoctorLoginResponse> {
    loading.value = true
    error.value = ''
    try {
      const result = typeof usernameOrRequest === 'string'
        ? await doctorLogin(usernameOrRequest, password || '')
        : await doctorLogin(usernameOrRequest)
      lastRole.value = 'doctor'
      return result
    } catch (cause) {
      error.value = cause instanceof Error ? cause.message : '医生登录失败'
      throw cause
    } finally { loading.value = false }
  }

  async function requestCaptcha(phone: string) {
    error.value = ''
    try { return await sendCaptcha(phone) }
    catch (cause) {
      error.value = cause instanceof Error ? cause.message : '验证码发送失败'
      throw cause
    }
  }

  function loggedIn(role: LandingRole): boolean { return isLoggedIn(role) }
  function destination(role: LandingRole, requestedRedirect?: string): string { return continueUrl(role, requestedRedirect) }

  return {
    loading,
    error,
    lastRole: computed(() => lastRole.value),
    loginPatient,
    loginDoctor,
    requestCaptcha,
    isLoggedIn: loggedIn,
    continueUrl: destination,
    getPatientToken,
    getDoctorToken,
    getDoctorRoleId,
  }
}

