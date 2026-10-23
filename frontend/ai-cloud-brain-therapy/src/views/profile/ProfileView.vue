<template>
  <section class="section">
    <div class="container portal-stack">
      <div class="page-head profile-head">
        <div>
          <h1 class="h1">{{ onboarding ? '完善患者信息' : '个人资料' }}</h1>
          <p class="lead">{{ onboarding ? '手机号已验证。填写姓名并确认信息使用说明后，即可开始就诊服务。' : '维护就诊时使用的基本信息和健康资料。' }}</p>
        </div>
        <span v-if="patient?.updatedAt" class="updated-at">最近更新：{{ formatDate(patient.updatedAt) }}</span>
      </div>

      <div v-if="loading" class="portal-card portal-empty" role="status">正在加载个人资料...</div>
      <div v-else-if="error" class="portal-error" role="alert">
        个人资料加载失败
        <button class="btn btn-secondary" type="button" @click="load">重试</button>
      </div>

      <template v-else-if="patient">
        <div v-if="savedMessage" class="portal-success" role="status">{{ savedMessage }}</div>
        <div v-if="saveError" class="portal-error" role="alert">{{ saveError }}</div>

        <article class="portal-card account-card">
          <div class="portal-row">
            <div class="portal-avatar" aria-hidden="true">{{ patient.name?.[0] || '我' }}</div>
            <div>
              <h2>{{ patient.name || '未填写姓名' }}</h2>
              <p class="portal-muted">{{ onboarding ? '已验证手机号 · ' + patient.phone : generatedUsername ? '手机号登录 · 已绑定' : '患者账号 · ' + patient.username }}</p>
            </div>
          </div>
          <div class="account-meta">
            <span>此手机号已绑定患者账号，后续可直接用验证码登录</span>
            <span>资料保存后会同步到后续就诊记录</span>
          </div>
          <router-link v-if="!onboarding" class="account-security-link" to="/profile/account-security">
            <div><strong>{{ generatedUsername ? '设置账号密码' : '账号与安全' }}</strong><span>设置登录账号和密码，管理密码登录</span></div>
            <span aria-hidden="true">→</span>
          </router-link>
          <p v-else class="portal-muted">完善患者信息后，可在“个人资料 → 账号与安全”中设置账号和密码。</p>
        </article>

        <form class="portal-card profile-form" novalidate @submit.prevent="save">
          <div class="card-heading">
            <div>
              <h2>基本信息</h2>
              <p class="portal-muted">带 <strong class="required-mark">*</strong> 的字段为必填项。</p>
            </div>
          </div>
          <div class="form-grid">
            <label class="field">
              <span>姓名 <strong class="required-mark">*</strong></span>
              <input v-model.trim="form.name" type="text" maxlength="32" autocomplete="name" required placeholder="请输入真实姓名" :disabled="saving" />
              <small>用于报告、预约和就诊记录展示。</small>
            </label>
            <label class="field">
              <span>手机号 <strong class="required-mark">*</strong></span>
              <input v-model.trim="form.phone" type="tel" inputmode="numeric" maxlength="11" autocomplete="tel" required placeholder="请输入 11 位手机号" :readonly="onboarding" :disabled="saving || captchaSending" />
              <small>{{ onboarding ? '已通过短信验证，完善资料时无需再次验证。' : '用于登录和就诊提醒，更换手机号需要验证新号码。' }}</small>
            </label>
            <div v-if="!onboarding && phoneChanged" class="field field-wide phone-verification">
              <label for="profile-phone-code">新手机号验证码 <strong class="required-mark">*</strong></label>
              <div class="verification-row">
                <input id="profile-phone-code" v-model.trim="captchaCode" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="请输入6位验证码" :disabled="saving" />
                <button class="btn btn-secondary" type="button" :disabled="saving || captchaSending || codeCountdown > 0" @click="sendPhoneCode">{{ captchaSending ? '发送中…' : codeCountdown > 0 ? `${codeCountdown}s 后重试` : '获取验证码' }}</button>
              </div>
              <small>验证码仅用于确认新手机号属于您，保存成功后才会更换绑定。</small>
            </div>
            <label class="field">
              <span>年龄 <em>选填</em></span>
              <input v-model.number="form.age" type="number" min="0" max="120" inputmode="numeric" placeholder="例如 35" />
            </label>
            <label class="field">
              <span>性别 <em>选填</em></span>
              <select v-model="form.gender">
                <option value="">未提供</option>
                <option value="男">男</option>
                <option value="女">女</option>
                <option value="未知">不便说明</option>
              </select>
            </label>
          </div>

          <div class="card-heading health-heading">
            <div>
              <h2>健康资料</h2>
              <p class="portal-muted">以下内容均为选填；没有相关情况时可填写“无”，有变化请及时更新。</p>
            </div>
          </div>
          <div class="health-grid">
            <label class="field">
              <span>过敏史 <em>选填</em></span>
              <textarea v-model.trim="form.allergyHistory" maxlength="500" rows="3" placeholder="例如：青霉素过敏；无相关情况请填写“无”" />
            </label>
            <label class="field">
              <span>既往病史 <em>选填</em></span>
              <textarea v-model.trim="form.pastHistory" maxlength="500" rows="3" placeholder="例如：高血压、手术史；无相关情况请填写“无”" />
            </label>
            <label class="field field-wide">
              <span>当前用药 <em>选填</em></span>
              <textarea v-model.trim="form.currentMedication" maxlength="500" rows="3" placeholder="请填写药品名称、剂量和频次；没有用药请填写“无”" />
            </label>
          </div>

          <div v-if="onboarding" class="profile-consents">
            <label><input v-model="privacyConsent" type="checkbox" :disabled="saving" /><span>我已阅读并同意<router-link to="/privacy" target="_blank">《隐私与个人信息处理说明》</router-link>。</span></label>
            <label><input v-model="sensitiveDataConsent" type="checkbox" :disabled="saving" /><span>我单独同意为分诊、挂号和医生诊疗处理我填写的健康资料等敏感个人信息。<router-link to="/privacy" target="_blank">查看处理范围</router-link></span></label>
          </div>

          <div class="form-footer">
            <p class="portal-muted">健康资料仅用于医护人员了解您的就诊情况，不替代医生问诊。</p>
            <div class="form-actions">
              <button v-if="onboarding" class="btn btn-secondary" type="button" :disabled="saving" @click="leaveOnboarding">退出登录</button>
              <button v-else class="btn btn-secondary" type="button" :disabled="saving" @click="resetForm">取消修改</button>
              <button class="btn btn-primary" type="submit" :disabled="saving || captchaSending">{{ saving ? '保存中...' : onboarding ? '保存并开始就诊' : '保存资料' }}</button>
            </div>
          </div>
        </form>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '@/composables/useAuth'
import { useAppStore } from '@/stores/useAppStore'
import type { PatientInfo, PatientInfoUpdate } from '@/types'
import { safePatientRedirect } from '@/utils/patientNavigation'

const { getPatientInfo, updatePatientInfo, sendCaptcha, logout } = useAuth()
const router = useRouter()
const route = useRoute()
const store = useAppStore()
const patient = ref<PatientInfo | null>(null)
const loading = ref(false)
const saving = ref(false)
const error = ref(false)
const saveError = ref('')
const savedMessage = ref('')
const privacyConsent = ref(false)
const sensitiveDataConsent = ref(false)
const captchaCode = ref('')
const captchaToken = ref('')
const captchaPhone = ref('')
const captchaSending = ref(false)
const codeCountdown = ref(0)
let codeTimer: ReturnType<typeof setInterval> | undefined
const onboarding = computed(() => patient.value ? patient.value.profileCompleted === false : route.query.onboarding === '1' || store.currentUser?.profileCompleted === false)
const generatedUsername = computed(() => /^p_[a-f0-9]{32}$/i.test(patient.value?.username || ''))

const form = reactive<PatientInfoUpdate>({
  name: '', phone: '', age: undefined, gender: '',
  allergyHistory: '', pastHistory: '', currentMedication: '',
})
const phoneChanged = computed(() => !!patient.value && (form.phone || '').trim() !== patient.value.phone)

watch(() => form.phone, (value) => {
  if ((value || '').trim() !== captchaPhone.value) {
    captchaToken.value = ''
    captchaCode.value = ''
    codeCountdown.value = 0
    clearInterval(codeTimer)
  }
})

function fillForm(value: PatientInfo) {
  form.name = value.name || ''
  form.phone = value.phone || ''
  form.age = value.age ?? undefined
  form.gender = value.gender || ''
  form.allergyHistory = value.allergyHistory || ''
  form.pastHistory = value.pastHistory || ''
  form.currentMedication = value.currentMedication || ''
}

function resetForm() {
  if (patient.value) fillForm(patient.value)
  saveError.value = ''
  savedMessage.value = ''
  captchaToken.value = ''
  captchaCode.value = ''
}

function validate(): string | null {
  if (!form.name?.trim()) return '请填写姓名。'
  if (!/^1\d{10}$/.test(form.phone?.trim() || '')) return '请填写正确的 11 位手机号。'
  if (form.age != null && (form.age < 0 || form.age > 120)) return '年龄应在 0 到 120 岁之间。'
  if (onboarding.value && !privacyConsent.value) return '请先阅读并同意隐私与个人信息处理说明。'
  if (onboarding.value && !sensitiveDataConsent.value) return '请单独同意敏感个人信息处理。'
  if (!onboarding.value && phoneChanged.value && (!captchaToken.value || captchaPhone.value !== form.phone || !/^\d{6}$/.test(captchaCode.value))) return '请先获取并填写新手机号的6位验证码。'
  return null
}

function startCodeCountdown() {
  clearInterval(codeTimer)
  const deadline = Date.now() + 60000
  codeCountdown.value = 60
  codeTimer = setInterval(() => {
    codeCountdown.value = Math.max(0, Math.ceil((deadline - Date.now()) / 1000))
    if (codeCountdown.value <= 0) clearInterval(codeTimer)
  }, 1000)
}

async function sendPhoneCode() {
  if (onboarding.value || !phoneChanged.value || captchaSending.value || codeCountdown.value > 0 || saving.value) return
  const candidate = form.phone?.trim() || ''
  if (!/^1\d{10}$/.test(candidate)) { saveError.value = '请填写正确的 11 位手机号。'; return }
  saveError.value = ''
  captchaSending.value = true
  try {
    const token = await sendCaptcha(candidate)
    if (!token) throw new Error('验证码服务未返回有效凭证')
    if (form.phone?.trim() === candidate) {
      captchaToken.value = token
      captchaPhone.value = candidate
    }
    startCodeCountdown()
  } catch (cause: any) {
    saveError.value = cause?.message || '验证码发送失败，请稍后重试。'
    if (cause?.status === 429 || cause?.code === 429) startCodeCountdown()
  } finally {
    captchaSending.value = false
  }
}

function leaveOnboarding() {
  logout()
  router.push('/login')
}

async function load() {
  loading.value = true
  error.value = false
  try {
    patient.value = await getPatientInfo()
    fillForm(patient.value)
    store.setUser(patient.value)
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}

async function save() {
  if (saving.value || captchaSending.value) return
  saveError.value = ''
  savedMessage.value = ''
  const validationError = validate()
  if (validationError) { saveError.value = validationError; return }
  saving.value = true
  try {
    const completingProfile = onboarding.value
    const updated = await updatePatientInfo({ ...form,
      ...(completingProfile ? { privacyConsent: privacyConsent.value, sensitiveDataConsent: sensitiveDataConsent.value } : {}),
      ...(!completingProfile && phoneChanged.value ? { captchaToken: captchaToken.value, captchaCode: captchaCode.value } : {}),
    })
    patient.value = updated
    fillForm(updated)
    store.setUser(updated)
    savedMessage.value = '个人资料已保存。'
    captchaToken.value = ''
    captchaCode.value = ''
    if (completingProfile) {
      if (updated.profileCompleted !== true) throw new Error('患者信息尚未完成，请确认必填信息后重试。')
      router.push(safePatientRedirect(route.query.redirect))
    }
  } catch (cause: any) {
    saveError.value = cause?.message || '保存失败，请稍后重试。'
  } finally {
    saving.value = false
  }
}

function formatDate(value: string) {
  return new Date(value).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
}

onMounted(load)
onUnmounted(() => clearInterval(codeTimer))
</script>

<style scoped>
.profile-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.updated-at { color: var(--muted); font-size: 13px; white-space: nowrap; }
.account-card { display: grid; gap: 18px; }
.account-meta { display: flex; flex-wrap: wrap; gap: 8px 22px; color: var(--muted); font-size: 13px; padding-top: 14px; border-top: 1px solid var(--line); }
.account-meta span::before { content: '•'; color: var(--accent); margin-right: 7px; }
.account-security-link { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding: 14px 16px; color: var(--fg); background: var(--bg, #f5f7f6); border: 1px solid var(--line); border-radius: 10px; text-decoration: none; }
.account-security-link div { display: grid; gap: 4px; }
.account-security-link strong { font-size: 15px; }
.account-security-link div span { color: var(--muted); font-size: 13px; }
.account-security-link > span { color: var(--accent); font-size: 22px; }
.account-security-link:focus-visible { outline: 3px solid var(--accent); outline-offset: 3px; }
.profile-form { display: grid; gap: 28px; }
.card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.card-heading h2 { font-size: 19px; margin-bottom: 3px; }
.required-mark { color: #c2413b; font-style: normal; }
.form-grid, .health-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px 24px; }
.field { display: grid; gap: 7px; color: var(--fg); font-size: 14px; font-weight: 600; }
.field > span em { color: var(--muted); font-size: 12px; font-style: normal; font-weight: 400; margin-left: 7px; }
.field small { color: var(--muted); font-size: 12px; font-weight: 400; }
.field input, .field select, .field textarea { width: 100%; border: 1px solid var(--line-strong, #d7ded9); border-radius: 8px; background: var(--surface, #fff); color: var(--fg); padding: 10px 12px; outline: none; transition: border-color .2s, box-shadow .2s; font-weight: 400; }
.field textarea { resize: vertical; min-height: 86px; line-height: 1.55; }
.field input:focus, .field select:focus, .field textarea:focus { border-color: var(--accent); box-shadow: 0 0 0 3px color-mix(in srgb, var(--accent) 15%, transparent); }
.field-wide { grid-column: 1 / -1; }
.health-heading { padding-top: 4px; border-top: 1px solid var(--line); }
.form-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding-top: 4px; border-top: 1px solid var(--line); }
.form-footer p { font-size: 12px; }
.form-actions { display: flex; gap: 10px; flex-shrink: 0; }
.portal-success { border: 1px solid #b8dfc7; background: #effaf3; color: #21663c; border-radius: 8px; padding: 12px 14px; font-size: 14px; }
.field input[readonly] { background: var(--bg, #f5f7f6); color: var(--muted); }
.verification-row { display: flex; align-items: stretch; gap: 10px; }
.verification-row input { min-width: 0; flex: 1; }
.verification-row button { flex-shrink: 0; }
.profile-consents { display: grid; gap: 12px; border-top: 1px solid var(--line); padding-top: 18px; font-size: 13px; line-height: 1.7; }
.profile-consents label { display: flex; gap: 10px; align-items: flex-start; }
.profile-consents input { flex: 0 0 auto; width: 16px; height: 16px; margin-top: 4px; accent-color: var(--accent); }
.profile-consents a { color: var(--accent); }
@media (max-width: 700px) {
  .profile-head { display: block; }
  .updated-at { display: block; margin-top: 8px; }
  .form-grid, .health-grid { grid-template-columns: 1fr; }
  .field-wide { grid-column: auto; }
  .form-footer { display: block; }
  .form-actions { margin-top: 16px; justify-content: flex-end; }
}
</style>
