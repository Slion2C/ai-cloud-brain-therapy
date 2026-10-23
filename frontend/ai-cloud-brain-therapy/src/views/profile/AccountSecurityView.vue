<template>
  <section class="section account-security-section">
    <div class="container security-page">
      <router-link class="back-link" to="/profile">← 返回个人资料</router-link>
      <header class="security-heading">
        <div class="heading-title">
          <h1>账号与安全</h1>
          <span v-if="account" class="login-status" :class="{ enabled: account.passwordLoginEnabled }">{{ account.passwordLoginEnabled ? '密码登录已开启' : '密码登录尚未设置' }}</span>
        </div>
        <p>设置后可使用账号密码或手机号验证码登录，两种方式使用同一个患者账号和就诊记录。</p>
      </header>

      <div v-if="loading" class="portal-card portal-empty" role="status">正在加载账号信息…</div>
      <div v-else-if="loadError" class="portal-error" role="alert">
        <p>{{ loadError }}</p>
        <button type="button" class="btn btn-secondary" @click="load">重新加载</button>
      </div>
      <template v-else-if="account">
        <div v-if="savedMessage" class="portal-success" role="status">{{ savedMessage }}</div>

        <form class="portal-card security-form" novalidate @submit.prevent="save">
          <fieldset class="form-group">
            <legend><span class="step-number" aria-hidden="true">1</span> {{ account.passwordLoginEnabled ? '登录账号' : '设置登录账号' }}</legend>
            <label class="field" for="security-username">
              <span>登录账号</span>
              <input id="security-username" v-model.trim="username" type="text" autocomplete="username" autocapitalize="none" spellcheck="false" maxlength="32" placeholder="例如 patient_2026" :readonly="!account.usernameConfigurable" :disabled="saving || captchaSending" :aria-invalid="Boolean(usernameError)" aria-describedby="username-help username-status" />
              <small id="username-help">{{ account.usernameConfigurable ? '4–32 位，以字母开头，仅包含字母、数字、下划线。首次保存后账号固定。' : '账号已确定，可使用此账号配合密码登录。' }}</small>
              <small v-if="account.usernameConfigurable && username" id="username-status" class="field-status" :class="usernameError ? 'invalid' : 'valid'" role="status" aria-live="polite">{{ usernameError || '✓ 账号格式正确' }}</small>
            </label>
          </fieldset>

          <fieldset class="form-group">
            <legend><span class="step-number" aria-hidden="true">2</span> {{ account.passwordLoginEnabled ? '修改登录密码' : '设置登录密码' }}</legend>
            <div class="password-grid">
              <label class="field" for="security-password">
                <span>新密码</span>
                <input id="security-password" v-model="password" type="password" autocomplete="new-password" minlength="8" maxlength="64" required placeholder="输入 8–64 位密码" :disabled="saving || captchaSending" :aria-invalid="Boolean(password && passwordError)" aria-describedby="password-help password-status" />
                <small id="password-help">8–64 位，至少包含一个字母和一个数字，可使用符号。</small>
                <small v-if="password" id="password-status" class="field-status" :class="passwordError ? 'invalid' : 'valid'" role="status" aria-live="polite">{{ passwordError || '✓ 密码符合要求' }}</small>
              </label>
              <label class="field" for="security-password-confirm">
                <span>确认新密码</span>
                <input id="security-password-confirm" v-model="confirmPassword" type="password" autocomplete="new-password" minlength="8" maxlength="64" required placeholder="再次输入新密码" :disabled="saving || captchaSending" :aria-invalid="Boolean(confirmPassword && password !== confirmPassword)" aria-describedby="password-confirm-status" />
                <small id="password-confirm-status" class="field-status" :class="confirmPassword ? password === confirmPassword ? 'valid' : 'invalid' : ''" role="status" aria-live="polite">{{ confirmPassword ? password === confirmPassword ? '✓ 两次密码一致' : '两次输入的密码不一致，请重新确认。' : '再次输入密码后，会自动核对是否一致。' }}</small>
              </label>
            </div>
          </fieldset>

          <fieldset class="form-group phone-group">
            <legend><span class="step-number" aria-hidden="true">3</span> {{ phoneBindingRequired ? '绑定并验证手机号' : '验证绑定手机号' }}</legend>
            <div class="field">
              <label for="security-phone">{{ phoneBindingRequired ? '待绑定手机号' : '绑定手机号' }}</label>
              <div class="phone-row">
                <input id="security-phone" v-model.trim="phone" type="tel" inputmode="tel" autocomplete="tel" maxlength="11" placeholder="请输入本人 11 位手机号" :readonly="!phoneEditable" :disabled="saving || captchaSending" :aria-invalid="Boolean(phoneEditable && phone && !phoneUsable)" aria-describedby="phone-help phone-status" />
                <span v-if="!phoneEditable" class="phone-state">{{ phoneBindingRequired ? '待验证绑定' : '已绑定' }}</span>
                <router-link v-if="!phoneEditable" class="change-phone-link" to="/profile">更换手机号</router-link>
              </div>
              <small id="phone-help">{{ phoneEditable ? '该账号尚未绑定手机号。输入本人手机号，短信验证成功后会与当前患者账号绑定。' : phoneBindingRequired ? '这是当前患者资料中的手机号，短信验证后完成绑定。需要更换请前往个人资料。' : '这是当前患者账号已绑定的手机号，验证码将发送到此号码。' }}</small>
              <small v-if="phoneEditable && phone && !phoneUsable" id="phone-status" class="field-status invalid" role="status">请输入有效的 11 位手机号。</small>
            </div>
            <div class="field captcha-field">
              <label for="security-captcha">短信验证码</label>
              <div class="verification-row">
                <input id="security-captcha" v-model.trim="captchaCode" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="6" required placeholder="输入 6 位验证码" :disabled="saving || captchaSending" aria-describedby="captcha-help" />
                <button class="btn btn-secondary" type="button" :disabled="saving || captchaSending || codeCountdown > 0 || !phoneUsable" @click="sendCode">{{ captchaSending ? '发送中…' : codeCountdown > 0 ? `${codeCountdown}s 后重试` : '获取验证码' }}</button>
              </div>
              <small id="captcha-help" :class="{ 'field-status valid': sentMessage }" role="status" aria-live="polite">{{ sentMessage || (phoneUsable ? `点击“获取验证码”，短信将发送至 ${maskedPhone}。` : '填写手机号后，点击“获取验证码”。') }}</small>
            </div>
          </fieldset>

          <div v-if="formError" class="portal-error" role="alert">{{ formError }}</div>
          <div class="form-footer">
            <p>验证成功后保存，原患者账号和就诊记录继续保留。</p>
            <button class="btn btn-primary" type="submit" :disabled="saving || captchaSending || !phoneUsable">{{ saving ? '保存中…' : account.passwordLoginEnabled ? '验证并保存新密码' : '验证并设置账号密码' }}</button>
          </div>
        </form>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useAuth } from '@/composables/useAuth'
import type { PatientAccountSecurity } from '@/types'

const { getAccountSecurity, saveAccountCredentials, sendCaptcha } = useAuth()
const account = ref<PatientAccountSecurity | null>(null)
const loading = ref(true)
const loadError = ref('')
const saving = ref(false)
const captchaSending = ref(false)
const formError = ref('')
const savedMessage = ref('')
const sentMessage = ref('')
const username = ref('')
const phone = ref('')
const password = ref('')
const confirmPassword = ref('')
const captchaCode = ref('')
const captchaToken = ref('')
const captchaPhone = ref('')
const codeCountdown = ref(0)
let codeTimer: ReturnType<typeof setInterval> | undefined
let active = true
const phoneUsable = computed(() => /^1\d{10}$/.test(phone.value))
const phoneBindingRequired = computed(() => account.value?.phoneBindingRequired ?? !/^1\d{10}$/.test(account.value?.phone || ''))
const phoneEditable = computed(() => account.value?.phoneEditable ?? (phoneBindingRequired.value && !/^1\d{10}$/.test(account.value?.phone || '')))
const maskedPhone = computed(() => phone.value.replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2'))
const usernameError = computed(() => {
  if (!account.value?.usernameConfigurable || !username.value) return ''
  return /^[A-Za-z][A-Za-z0-9_]{3,31}$/.test(username.value) && !/^p_[a-f0-9]{32}$/i.test(username.value)
    ? '' : '请设置 4–32 位登录账号，以字母开头，仅包含字母、数字、下划线。'
})
const passwordError = computed(() => {
  if (password.value.length < 8 || password.value.length > 64 || !/[A-Za-z]/.test(password.value) || !/\d/.test(password.value)) return '密码需为 8–64 位，且至少包含一个字母和一个数字。'
  if (new TextEncoder().encode(password.value).length > 72) return '密码过长，请减少中文或特殊字符后重试。'
  return ''
})

function clearVerification() {
  captchaCode.value = ''
  captchaToken.value = ''
  captchaPhone.value = ''
  sentMessage.value = ''
}

function clearSecrets() {
  password.value = ''
  confirmPassword.value = ''
  clearVerification()
}

watch(phone, () => { clearVerification(); formError.value = ''; savedMessage.value = '' })

async function load() {
  if (captchaSending.value || saving.value) return
  loading.value = true
  loadError.value = ''
  clearSecrets()
  try {
    const result = await getAccountSecurity()
    if (!active) return
    account.value = result
    username.value = result.usernameConfigurable ? '' : result.username
    phone.value = result.phone || ''
  } catch (cause: any) {
    if (active) loadError.value = cause?.message || '账号信息加载失败，请稍后重试。'
  } finally {
    if (active) loading.value = false
  }
}

function startCountdown() {
  clearInterval(codeTimer)
  const deadline = Date.now() + 60000
  codeCountdown.value = 60
  codeTimer = setInterval(() => {
    codeCountdown.value = Math.max(0, Math.ceil((deadline - Date.now()) / 1000))
    if (codeCountdown.value === 0) clearInterval(codeTimer)
  }, 1000)
}

async function sendCode() {
  if (!account.value || !phoneUsable.value || captchaSending.value || saving.value || codeCountdown.value > 0) return
  formError.value = ''
  savedMessage.value = ''
  clearVerification()
  const requestedPhone = phone.value
  captchaSending.value = true
  try {
    const token = await sendCaptcha(requestedPhone)
    if (!active) return
    if (!token) throw new Error('验证码发送失败，请稍后重试。')
    startCountdown()
    if (requestedPhone !== phone.value) return
    captchaToken.value = token
    captchaPhone.value = requestedPhone
    sentMessage.value = `验证码已发送至 ${maskedPhone.value}，请查看短信。`
  } catch (cause: any) {
    if (!active) return
    formError.value = cause?.message || '验证码发送失败，请稍后重试。'
    if (cause?.status === 429 || cause?.code === 429) startCountdown()
  } finally {
    if (active) captchaSending.value = false
  }
}

function validate() {
  if (account.value?.usernameConfigurable && !username.value) return '请设置 4–32 位登录账号，以字母开头，仅包含字母、数字、下划线。'
  if (usernameError.value) return usernameError.value
  if (passwordError.value) return passwordError.value
  if (password.value !== confirmPassword.value) return '两次输入的密码不一致。'
  if (!captchaToken.value || captchaPhone.value !== phone.value || !/^\d{6}$/.test(captchaCode.value)) return '请先获取并填写当前手机号的 6 位验证码。'
  return ''
}

async function save() {
  if (!account.value || !phoneUsable.value || saving.value || captchaSending.value) return
  formError.value = ''
  savedMessage.value = ''
  const message = validate()
  if (message) { formError.value = message; return }
  saving.value = true
  try {
    const response = await saveAccountCredentials({
      ...(account.value.usernameConfigurable ? { username: username.value } : {}),
      ...(phoneBindingRequired.value ? { phone: phone.value } : {}),
      password: password.value,
      captchaToken: captchaToken.value,
      captchaCode: captchaCode.value,
    })
    if (!active) return
    account.value = { ...account.value, username: response.patient.username, phone: phone.value,
      usernameConfigurable: false, passwordLoginEnabled: true, phoneBindingRequired: false, phoneEditable: false }
    username.value = response.patient.username
    clearSecrets()
    savedMessage.value = `账号密码已保存。下次可使用账号 ${response.patient.username} 和密码登录，也可继续使用手机号验证码登录。`
  } catch (cause: any) {
    if (active) formError.value = cause?.message || '保存失败，请稍后重试。'
  } finally {
    if (active) saving.value = false
  }
}

onMounted(load)
onUnmounted(() => { active = false; clearInterval(codeTimer); clearSecrets() })
</script>

<style scoped>
.account-security-section > .container.security-page { width: 100%; max-width: 880px; margin-inline: auto; padding-inline: 24px; display: grid; gap: 20px; }
.back-link { width: fit-content; color: var(--accent); text-decoration: none; font-size: 14px; }
.back-link:focus-visible, .change-phone-link:focus-visible { outline: 3px solid var(--accent); outline-offset: 4px; }
.security-heading { display: grid; gap: 10px; }
.heading-title { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; }
.security-heading h1 { margin: 0; font-size: 28px; line-height: 1.3; }
.security-heading p { margin: 0; color: var(--muted); line-height: 1.7; font-size: 14px; }
.login-status { padding: 5px 9px; border-radius: 6px; background: #edf2f0; color: #516961; font-size: 12px; }
.login-status.enabled { background: #e8f6ef; color: #21663c; }
.security-form { display: grid; gap: 26px; padding: 26px; }
.form-group { min-width: 0; margin: 0; padding: 0; border: 0; display: grid; gap: 16px; }
.form-group + .form-group { padding-top: 23px; border-top: 1px solid var(--line, var(--border)); }
.form-group legend { float: left; width: 100%; padding: 0; margin-bottom: 16px; display: flex; align-items: center; gap: 9px; font-size: 17px; font-weight: 700; }
.form-group legend + * { clear: both; }
.step-number { width: 25px; height: 25px; display: inline-grid; place-items: center; flex-shrink: 0; border-radius: 50%; color: var(--accent); background: var(--accent-soft, #e8f6ef); font-size: 13px; }
.password-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); align-items: start; gap: 20px; }
.field { min-width: 0; display: grid; align-content: start; gap: 8px; font-size: 14px; font-weight: 600; }
.field small { color: var(--muted); font-size: 12px; font-weight: 400; line-height: 1.6; }
.field input { box-sizing: border-box; width: 100%; height: 46px; min-width: 0; border: 1px solid var(--line-strong, #d7ded9); border-radius: 8px; background: var(--surface, #fff); color: var(--fg); padding: 11px 12px; outline: none; font: inherit; font-weight: 400; }
.field input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px color-mix(in srgb, var(--accent) 15%, transparent); }
.field input[readonly] { background: var(--bg, #f5f7f6); color: var(--fg); }
.field input[aria-invalid="true"] { border-color: #bd3434; }
.field .field-status.valid { color: #21663c; }
.field .field-status.invalid { color: #ac3030; }
.phone-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.phone-row input { max-width: 290px; flex: 1 1 210px; }
.phone-state { color: var(--muted); font-size: 12px; font-weight: 400; }
.change-phone-link { color: var(--accent); font-size: 12px; font-weight: 400; text-underline-offset: 3px; }
.captcha-field { max-width: 430px; }
.verification-row { display: flex; gap: 10px; align-items: stretch; }
.verification-row input { flex: 1; }
.verification-row button { flex-shrink: 0; min-height: 46px; }
.verification-row button:disabled { opacity: .55; cursor: not-allowed; }
.form-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding-top: 22px; border-top: 1px solid var(--line, var(--border)); }
.form-footer p { margin: 0; color: var(--muted); font-size: 12px; line-height: 1.7; }
.form-footer button { flex-shrink: 0; min-height: 46px; }
.portal-success { border: 1px solid #b8dfc7; background: #effaf3; color: #21663c; border-radius: 8px; padding: 12px 14px; font-size: 14px; overflow-wrap: anywhere; }
@media (max-width: 700px) {
  .account-security-section > .container.security-page { padding-inline: 16px; gap: 17px; }
  .security-heading h1 { font-size: 24px; }
  .heading-title { gap: 10px; }
  .security-form { padding: 20px 18px; gap: 22px; }
  .password-grid { grid-template-columns: 1fr; gap: 18px; }
  .form-footer { display: grid; gap: 14px; }
  .form-footer button { width: 100%; }
  .security-form input { font-size: 16px; }
  .phone-row input { flex-basis: 100%; max-width: none; }
  .verification-row button { padding-left: 12px; padding-right: 12px; }
}
</style>
