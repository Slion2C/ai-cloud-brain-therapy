<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" ref="mainRef" class="main-content">
      <HeroSection />
      <AccessSection :auth="authState" :patient-app-url="config.patientAppUrl" />
      <JourneySection />
      <TrainingPreviewSection />
      <CapabilitiesSection />
      <CtaSection />
    </main>
    <TheFooter />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import TheNav from '../components/TheNav.vue'
import HeroSection from '../components/HeroSection.vue'
import AccessSection from '../components/AccessSection.vue'
import JourneySection from '../components/JourneySection.vue'
import TrainingPreviewSection from '../components/TrainingPreviewSection.vue'
import CapabilitiesSection from '../components/CapabilitiesSection.vue'
import CtaSection from '../components/CtaSection.vue'
import TheFooter from '../components/TheFooter.vue'
import { useReveal } from '../composables/useReveal'
import { config } from '../config'
import { useLandingAuth } from '../composables/useLandingAuth'
import { addLocalSessionHandoff } from '../api/client'

const mainRef = ref(null)
useReveal(mainRef)

const patientAuth = useLandingAuth()
const doctorAuth = useLandingAuth()
const patientCaptchaToken = ref('')
const captchaSending = ref(false)
// The auth service still verifies a captcha for account/password login. In
// the local mock setup it accepts this valid-format phone and the configured
// MOCK_CAPTCHA_CODE (default: 123456), so an account name is never sent to a
// phone-only endpoint.
const defaultCaptchaPhone = '13812345678'
let patientCaptchaMode = ''
const requestedRedirect = new URLSearchParams(window.location.search).get('redirect') || undefined

function getDeviceId() {
  const key = 'landingPatientDeviceId'
  let deviceId = localStorage.getItem(key)
  if (!deviceId) {
    deviceId = crypto.randomUUID?.() || `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
    localStorage.setItem(key, deviceId)
  }
  return deviceId
}

async function requestPatientCaptcha({ phone } = {}) {
  const candidate = String(phone || '').trim()
  if (!candidate) throw new Error('请输入手机号或账号后再获取验证码')
  if (!/^1\d{10}$/.test(candidate)) throw new Error('请输入11位手机号')
  captchaSending.value = true
  try {
    const result = await patientAuth.requestCaptcha(candidate)
    patientCaptchaToken.value = result.captchaToken || ''
    if (!patientCaptchaToken.value) throw new Error('验证码服务未返回有效凭证')
    return result
  } finally {
    captchaSending.value = false
  }
}

async function submitPatient(form) {
  if (patientCaptchaMode !== form.mode) {
    patientCaptchaToken.value = ''
    patientCaptchaMode = form.mode
  }
  const username = String(form.mode === 'captcha' ? form.phone : form.username || '').trim()
  if (!username) throw new Error(form.mode === 'captcha' ? '请输入手机号' : '请输入账号')
  if (!form.password && form.mode === 'password') throw new Error('请输入密码')
  const captchaPhone = form.mode === 'captcha' ? String(form.phone || '').trim() : defaultCaptchaPhone
  const captchaCode = form.mode === 'captcha' ? String(form.captchaCode || '').trim() : config.mockCaptchaCode
  if (form.mode === 'captcha' && !/^1\d{10}$/.test(captchaPhone)) throw new Error('请输入11位手机号')
  if (form.mode === 'captcha' && !captchaCode) throw new Error('请输入验证码')
  if (!patientCaptchaToken.value) await requestPatientCaptcha({ phone: captchaPhone })
  await patientAuth.loginPatient({
    username,
    password: form.password || '123456',
    captchaCode,
    captchaToken: patientCaptchaToken.value,
    deviceId: getDeviceId(),
    rememberPassword: Boolean(form.rememberPassword),
  })
  navigateTo('patient')
}

async function submitDoctor(form) {
  await doctorAuth.loginDoctor(String(form.username || '').trim(), String(form.password || ''))
  navigateTo('doctor')
}

function continueAs(role) {
  navigateTo(role)
}

function navigateTo(role) {
  const auth = role === 'patient' ? patientAuth : doctorAuth
  const target = addLocalSessionHandoff(auth.continueUrl(role, requestedRedirect), role)
  window.location.href = target
}

const authState = computed(() => ({
  patient: {
    loggedIn: patientAuth.isLoggedIn('patient'),
    loading: patientAuth.loading.value,
    error: patientAuth.error.value,
    captchaSending: captchaSending.value,
    submit: submitPatient,
    requestCaptcha: requestPatientCaptcha,
    continue: () => continueAs('patient'),
  },
  doctor: {
    loggedIn: doctorAuth.isLoggedIn('doctor'),
    loading: doctorAuth.loading.value,
    error: doctorAuth.error.value,
    submit: submitDoctor,
    continue: () => continueAs('doctor'),
  },
}))
</script>

<style scoped>
.landing-page {
  min-height: 100vh;
}

.main-content {
  padding-top: 0; /* nav 已 fixed,内容自然滚动 */
}
</style>
