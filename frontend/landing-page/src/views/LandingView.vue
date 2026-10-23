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
const patientCaptchaPhone = ref('')
const captchaSending = ref(false)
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
  if (captchaSending.value) throw new Error('验证码正在发送，请稍候')
  captchaSending.value = true
  try {
    const result = await patientAuth.requestCaptcha(candidate)
    patientCaptchaToken.value = result.captchaToken || ''
    patientCaptchaPhone.value = candidate
    if (!patientCaptchaToken.value) throw new Error('验证码服务未返回有效凭证')
    return result
  } finally {
    captchaSending.value = false
  }
}

async function submitPatient(form) {
  const username = String(form.mode === 'captcha' ? form.phone : form.username || '').trim()
  if (!username) throw new Error(form.mode === 'captcha' ? '请输入手机号' : '请输入账号')
  if (!form.password && form.mode === 'password') throw new Error('请输入密码')
  const captchaPhone = form.mode === 'captcha' ? String(form.phone || '').trim() : ''
  const captchaCode = form.mode === 'captcha' ? String(form.captchaCode || '').trim() : ''
  if (form.mode === 'captcha' && !/^1\d{10}$/.test(captchaPhone)) throw new Error('请输入11位手机号')
  if (form.mode === 'captcha' && !/^\d{6}$/.test(captchaCode)) throw new Error('请输入6位验证码')
  if (form.mode === 'captcha'
      && (!patientCaptchaToken.value || patientCaptchaPhone.value !== captchaPhone)) {
    throw new Error('请先为当前手机号获取验证码')
  }
  if (form.mode === 'captcha' && !form.privacyConsent) throw new Error('请先阅读并同意隐私说明')
  const result = await patientAuth.loginPatient({
    username,
    loginMode: form.mode === 'captcha' ? 'PHONE_CODE' : 'PASSWORD',
    password: form.mode === 'password' ? form.password : '',
    captchaCode,
    captchaToken: form.mode === 'captcha' ? patientCaptchaToken.value : '',
    deviceId: getDeviceId(),
    rememberPassword: Boolean(form.rememberPassword),
    privacyConsent: form.mode === 'captcha' ? form.privacyConsent === true : undefined,
  })
  const completionRequired = result.profileCompletionRequired === true || result.patient?.profileCompleted === false
  navigateTo('patient', completionRequired ? '/profile?onboarding=1' : undefined)
}

async function submitDoctor(form) {
  await doctorAuth.loginDoctor(String(form.username || '').trim(), String(form.password || ''))
  navigateTo('doctor')
}

function continueAs(role) {
  navigateTo(role)
}

function navigateTo(role, overrideRedirect) {
  const auth = role === 'patient' ? patientAuth : doctorAuth
  const target = addLocalSessionHandoff(auth.continueUrl(role, overrideRedirect || requestedRedirect), role)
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
