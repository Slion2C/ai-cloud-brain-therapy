<template>
  <section id="access" ref="sectionRef" class="access" aria-labelledby="access-title">
    <div class="wrap">
      <div class="access-heading">
        <span class="eyebrow"><span class="eyebrow-dot" aria-hidden="true"></span>登录入口</span>
        <h2 id="access-title" class="section-title">从你的角色开始</h2>
        <p class="section-sub">患者和医疗团队使用各自的安全入口，进入相应的服务空间。</p>
      </div>

      <div class="access-grid">
        <article class="access-card" :class="{ selected: activeRole === 'patient' }" aria-labelledby="patient-title">
          <div class="card-icon patient-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="8" r="3.2"/><path d="M5.5 20c.7-3.5 2.9-5.4 6.5-5.4s5.8 1.9 6.5 5.4"/></svg>
          </div>
          <div class="card-copy">
            <p class="card-kicker">PATIENT SPACE</p>
            <h3 id="patient-title">患者入口</h3>
            <p>智能分诊、预约挂号、就诊记录和复诊提醒，集中在一个可靠的健康空间。</p>
          </div>
          <button class="card-toggle" type="button" :aria-expanded="activeRole === 'patient'" aria-controls="patient-login" @click="toggleRole('patient')">
            {{ activeRole === 'patient' ? '收起登录' : '进入患者端' }}
            <svg class="toggle-arrow" :class="{ rotated: activeRole === 'patient' }" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
          </button>

          <div v-if="activeRole === 'patient'" id="patient-login" class="login-panel" role="region" aria-labelledby="patient-title">
            <div v-if="patientLoggedIn" class="continue-panel">
              <span class="status-dot" aria-hidden="true"></span>
              <p>你已登录患者端，可以继续上次的诊疗流程。</p>
              <button class="submit-btn" type="button" @click="continueAs('patient')">继续进入患者端<span aria-hidden="true">→</span></button>
            </div>
            <form v-else class="login-form" @submit.prevent="submit('patient')">
              <div class="form-tabs" role="tablist" aria-label="患者登录方式">
                <button type="button" role="tab" :aria-selected="patientMode === 'password'" :class="{ active: patientMode === 'password' }" @click="patientMode = 'password'">账号密码</button>
                <button type="button" role="tab" :aria-selected="patientMode === 'captcha'" :class="{ active: patientMode === 'captcha' }" @click="patientMode = 'captcha'">手机号登录 / 注册</button>
              </div>

              <template v-if="patientMode === 'password'">
                <label for="patient-username">账号</label>
                <input id="patient-username" v-model.trim="patientForm.username" name="username" autocomplete="username" placeholder="演示账号：patient001" required :disabled="patientLoading" />
                <label for="patient-password">密码</label>
                <input id="patient-password" v-model="patientForm.password" name="password" autocomplete="current-password" type="password" placeholder="演示密码：123456" required :disabled="patientLoading" />
              </template>
              <template v-else>
                <label for="patient-phone">手机号</label>
                <input id="patient-phone" v-model.trim="patientForm.phone" name="phone" autocomplete="tel" inputmode="tel" maxlength="11" pattern="1\d{10}" placeholder="请输入11位手机号" required :disabled="patientLoading" />
                <div class="captcha-row">
                  <div class="captcha-field">
                    <label for="patient-captcha">验证码</label>
                    <input id="patient-captcha" v-model.trim="patientForm.captchaCode" name="captchaCode" inputmode="numeric" autocomplete="one-time-code" placeholder="6 位验证码" required :disabled="patientLoading" />
                  </div>
                  <button class="captcha-btn" type="button" :disabled="patientLoading || captchaSending || captchaCountdown > 0" @click="requestCaptcha">{{ captchaSending ? '发送中…' : captchaCountdown > 0 ? `${captchaCountdown}s 后重试` : '获取验证码' }}</button>
                </div>
              </template>

              <label v-if="patientMode === 'password'" class="remember-field"><input v-model="patientForm.rememberPassword" type="checkbox" :disabled="patientLoading" /> <span>在此设备记住登录状态</span></label>
              <label v-else class="remember-field"><input v-model="patientForm.privacyConsent" type="checkbox" :disabled="patientLoading" /> <span>我已阅读并同意<a :href="patientPrivacyHref" target="_blank" rel="noopener">《隐私说明》</a></span></label>
              <p class="form-error" aria-live="polite">{{ patientError }}</p>
              <button class="submit-btn" type="submit" :disabled="patientLoading || captchaSending">{{ patientLoading ? '登录中…' : patientMode === 'captcha' ? '登录 / 注册' : '安全登录患者端' }}<span aria-hidden="true">→</span></button>
              <p v-if="patientMode === 'captcha'" class="form-note">未注册的手机号验证成功后会自动创建患者账号，并引导您完善就诊资料。</p>
              <p v-else class="form-note">首次使用可选择“手机号登录 / 注册”，或<a :href="patientRegisterHref">注册账号密码</a>。</p>
              <p class="form-note">验证码服务异常时，可<a :href="patientFallbackHref">前往患者端登录</a>。</p>
            </form>
          </div>
        </article>

        <article class="access-card" :class="{ selected: activeRole === 'doctor' }" aria-labelledby="doctor-title">
          <div class="card-icon doctor-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M7 3v5a5 5 0 0 0 10 0V3"/><path d="M5 3h4M15 3h4M12 13v3a4 4 0 0 0 4 4h2"/><circle cx="19" cy="20" r="1.4"/></svg>
          </div>
          <div class="card-copy">
            <p class="card-kicker">CLINICAL SPACE</p>
            <h3 id="doctor-title">医生入口</h3>
            <p>接诊、检查检验、药事审核和 AI 辅助判断，在一个清晰的工作台协同完成。</p>
          </div>
          <button class="card-toggle" type="button" :aria-expanded="activeRole === 'doctor'" aria-controls="doctor-login" @click="toggleRole('doctor')">
            {{ activeRole === 'doctor' ? '收起登录' : '进入医生端' }}
            <svg class="toggle-arrow" :class="{ rotated: activeRole === 'doctor' }" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
          </button>

          <div v-if="activeRole === 'doctor'" id="doctor-login" class="login-panel" role="region" aria-labelledby="doctor-title">
            <div v-if="doctorLoggedIn" class="continue-panel">
              <span class="status-dot" aria-hidden="true"></span>
              <p>你已登录医疗工作区，可以继续处理待办事项。</p>
              <button class="submit-btn" type="button" @click="continueAs('doctor')">继续进入医生端<span aria-hidden="true">→</span></button>
            </div>
            <form v-else class="login-form" @submit.prevent="submit('doctor')">
              <label for="doctor-username">工作账号</label>
              <input id="doctor-username" v-model.trim="doctorForm.username" name="username" autocomplete="username" placeholder="演示账号：doctor001" required :disabled="doctorLoading" />
              <label for="doctor-password">密码</label>
              <input id="doctor-password" v-model="doctorForm.password" name="password" autocomplete="current-password" type="password" placeholder="演示密码：123456" required :disabled="doctorLoading" />
              <p class="form-error" aria-live="polite">{{ doctorError }}</p>
              <button class="submit-btn" type="submit" :disabled="doctorLoading">{{ doctorLoading ? '登录中…' : '安全登录医生端' }}<span aria-hidden="true">→</span></button>
              <p class="form-note">演示账号：<strong>doctor001</strong>，密码：<strong>123456</strong>。登录后将根据账号角色进入对应工作台。</p>
            </form>
          </div>
        </article>
      </div>
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'

const props = defineProps({
  auth: { type: Object, default: () => ({}) },
  patientAppUrl: { type: String, default: '' },
})

const emit = defineEmits(['patient-submit', 'doctor-submit', 'captcha-request', 'continue'])

const activeRole = ref(null)
const patientMode = ref('captcha')
const patientForm = reactive({ username: '', password: '', phone: '', captchaCode: '', rememberPassword: false, privacyConsent: false })
const doctorForm = reactive({ username: '', password: '' })
const sectionRef = ref(null)
const patientLocalError = ref('')
const doctorLocalError = ref('')

const authState = computed(() => props.auth || {})
const patientState = computed(() => authState.value.patient || {})
const doctorState = computed(() => authState.value.doctor || {})
const patientLoggedIn = computed(() => Boolean(patientState.value.loggedIn ?? patientState.value.authenticated))
const doctorLoggedIn = computed(() => Boolean(doctorState.value.loggedIn ?? doctorState.value.authenticated))
const patientLoading = computed(() => Boolean(patientState.value.loading))
const doctorLoading = computed(() => Boolean(doctorState.value.loading))
const captchaRequestPending = ref(false)
const captchaCountdown = ref(0)
let captchaTimer
const captchaSending = computed(() => captchaRequestPending.value || Boolean(patientState.value.captchaSending))

function startCaptchaCountdown() {
  clearInterval(captchaTimer)
  const deadline = Date.now() + 60000
  captchaCountdown.value = 60
  captchaTimer = setInterval(() => {
    captchaCountdown.value = Math.max(0, Math.ceil((deadline - Date.now()) / 1000))
    if (!captchaCountdown.value) clearInterval(captchaTimer)
  }, 1000)
}
const patientError = computed(() => patientLocalError.value || patientState.value.error || '')
const doctorError = computed(() => doctorLocalError.value || doctorState.value.error || '')
const patientFallbackHref = computed(() => {
  const base = props.patientAppUrl
  return base ? `${base.replace(/\/$/, '')}/login?redirect=/` : '/login?redirect=/'
})
const patientRegisterHref = computed(() => `${(props.patientAppUrl || '/patient').replace(/\/$/, '')}/register`)
const patientPrivacyHref = computed(() => `${(props.patientAppUrl || '/patient').replace(/\/$/, '')}/privacy`)

function toggleRole(role) {
  activeRole.value = activeRole.value === role ? null : role
  if (activeRole.value) {
    requestAnimationFrame(() => {
      const panel = document.getElementById(`${role}-login`)
      panel?.querySelector('input,button')?.focus()
    })
  }
}
function openRole(role) {
  if (role !== 'patient' && role !== 'doctor') return
  activeRole.value = role
  requestAnimationFrame(() => {
    document.getElementById(`${role}-login`)?.querySelector('input,button')?.focus()
  })
}
async function submit(role) {
  if (role === 'patient') patientLocalError.value = ''
  else doctorLocalError.value = ''
  const payload = role === 'patient'
    ? { mode: patientMode.value, ...patientForm }
    : { ...doctorForm }
  const action = role === 'patient' ? patientState.value.submit : doctorState.value.submit
  try {
    if (typeof action === 'function') await action(payload)
    else emit(`${role}-submit`, payload)
  } catch (cause) {
    const message = cause instanceof Error ? cause.message : '登录失败，请稍后重试'
    if (role === 'patient') patientLocalError.value = message
    else doctorLocalError.value = message
  }
}
async function requestCaptcha() {
  if (captchaSending.value || patientLoading.value || captchaCountdown.value > 0) return
  patientLocalError.value = ''
  captchaRequestPending.value = true
  const action = patientState.value.requestCaptcha
  try {
    if (typeof action === 'function') await action({ phone: patientForm.phone || patientForm.username })
    else emit('captcha-request', { phone: patientForm.phone })
    startCaptchaCountdown()
  } catch (cause) {
    patientLocalError.value = cause instanceof Error ? cause.message : '验证码发送失败，请稍后重试'
    if (cause?.status === 429 || cause?.code === 429) startCaptchaCountdown()
  } finally {
    captchaRequestPending.value = false
  }
}
async function continueAs(role) {
  const action = role === 'patient' ? patientState.value.continue : doctorState.value.continue
  try {
    if (typeof action === 'function') await action()
    else emit('continue', role)
  } catch (cause) {
    const message = cause instanceof Error ? cause.message : '暂时无法进入，请稍后重试'
    if (role === 'patient') patientLocalError.value = message
    else doctorLocalError.value = message
  }
}
function onOpenRole(event) {
  openRole(event.detail)
}
onMounted(() => window.addEventListener('landing:open-role', onOpenRole))
onUnmounted(() => {
  window.removeEventListener('landing:open-role', onOpenRole)
  clearInterval(captchaTimer)
})
</script>

<style scoped>
.access { padding: 112px 0 120px; background: var(--bg-cream); }
.access-heading { max-width: 660px; margin-bottom: 42px; }
.section-title { font-size: clamp(2rem, 4vw, 3.4rem); margin-bottom: 14px; color: var(--neutral-fg); }
.section-sub { color: var(--neutral-muted); max-width: 48ch; line-height: 1.7; }
.access-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 22px; align-items: start; }
.access-card { position: relative; overflow: hidden; background: color-mix(in oklch, var(--neutral-surface) 92%, transparent); border: 1px solid var(--neutral-border); border-radius: var(--radius-lg); padding: 30px; box-shadow: var(--shadow-sm); transition: border-color .3s var(--ease), box-shadow .3s var(--ease), transform .3s var(--ease); }
.access-card::before { content: ''; position: absolute; width: 220px; height: 220px; right: -90px; top: -110px; border-radius: 50%; background: radial-gradient(circle, oklch(70% 0.1 160 / .18), transparent 68%); pointer-events: none; }
.access-card > * { position: relative; z-index: 1; }
.access-card:hover, .access-card.selected { border-color: var(--smart-teal); box-shadow: var(--shadow-md); transform: translateY(-2px); }
.card-icon { display: grid; place-items: center; width: 48px; height: 48px; border-radius: 15px; margin-bottom: 24px; }
.card-icon svg { width: 25px; height: 25px; }
.patient-icon { color: var(--smart-teal); background: var(--smart-teal-tint); }
.doctor-icon { color: var(--coral-deep); background: oklch(54% 0.12 160 / 0.09); }
.card-kicker { color: var(--smart-teal); font-size: .72rem; font-weight: 700; letter-spacing: .15em; margin-bottom: 8px; }
.card-copy h3 { font-size: clamp(1.35rem, 2vw, 1.7rem); margin-bottom: 9px; color: var(--neutral-fg); }
.card-copy > p:last-child { color: var(--neutral-muted); line-height: 1.65; font-size: .96rem; min-height: 3.2em; }
.card-toggle { display: inline-flex; align-items: center; gap: 8px; margin-top: 27px; color: var(--smart-teal); font-weight: 700; padding: 9px 0; }
.card-toggle:hover { color: var(--smart-teal-hover); }
.toggle-arrow { width: 17px; height: 17px; transition: transform .3s var(--ease); }
.toggle-arrow.rotated { transform: rotate(180deg); }
.login-panel { border-top: 1px solid var(--neutral-border); margin-top: 25px; padding-top: 24px; }
.login-form { display: grid; gap: 10px; }
.login-form label { font-weight: 650; font-size: .85rem; color: var(--neutral-fg); }
.login-form input:not([type='checkbox']) { width: 100%; min-height: 44px; padding: 10px 13px; border: 1px solid var(--neutral-border); border-radius: var(--radius-sm); color: var(--neutral-fg); background: var(--neutral-bg); transition: border-color .2s, box-shadow .2s; }
.login-form input::placeholder { color: var(--neutral-faint); }
.login-form input:focus { border-color: var(--smart-teal); box-shadow: 0 0 0 3px var(--smart-teal-tint); outline: none; }
.form-tabs { display: inline-flex; padding: 3px; background: var(--neutral-soft); border-radius: 11px; margin-bottom: 8px; }
.form-tabs button { padding: 7px 11px; border-radius: 8px; font-size: .82rem; color: var(--neutral-muted); }
.form-tabs button.active { color: var(--neutral-fg); background: var(--neutral-surface); box-shadow: var(--shadow-sm); font-weight: 650; }
.captcha-row { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 8px; align-items: end; }
.captcha-field { display: grid; gap: 10px; }
.captcha-btn { min-height: 44px; padding: 0 13px; color: var(--smart-teal); border: 1px solid var(--neutral-border); border-radius: var(--radius-sm); white-space: nowrap; font-size: .82rem; font-weight: 650; }
.captcha-btn:disabled, .submit-btn:disabled { opacity: .56; cursor: not-allowed; }
.remember-field { display: inline-flex; align-items: center; gap: 8px; margin: 3px 0; font-size: .8rem !important; color: var(--neutral-muted) !important; font-weight: 450 !important; }
.remember-field input { accent-color: var(--smart-teal); }
.form-error { min-height: 1.35em; color: var(--danger); font-size: .8rem; }
.submit-btn { display: inline-flex; justify-content: center; align-items: center; gap: 10px; min-height: 46px; border-radius: var(--radius-pill); background: var(--smart-teal); color: #fff; font-weight: 700; padding: 10px 18px; transition: background .2s, transform .2s, box-shadow .2s; }
.submit-btn:hover:not(:disabled) { background: var(--smart-teal-hover); transform: translateY(-1px); box-shadow: var(--shadow-teal); }
.form-note { color: var(--neutral-faint); font-size: .73rem; line-height: 1.55; }
.form-note a { color: var(--smart-teal); text-decoration: underline; text-underline-offset: 2px; }
.continue-panel { display: grid; gap: 13px; color: var(--neutral-muted); font-size: .9rem; }
.status-dot { width: 10px; height: 10px; border-radius: 50%; background: var(--success); box-shadow: 0 0 0 5px oklch(54% 0.16 145 / .13); }
.continue-panel .submit-btn { width: 100%; }
@media (max-width: 700px) { .access { padding: 84px 0 88px; } .access-grid { grid-template-columns: 1fr; gap: 16px; } .access-card { padding: 24px; } }
@media (max-width: 420px) { .access-heading { margin-bottom: 30px; } .captcha-row { grid-template-columns: 1fr; } .captcha-btn { width: 100%; } }
@media (prefers-reduced-motion: reduce) { .access-card, .toggle-arrow, .submit-btn { transition: none; } }
</style>
