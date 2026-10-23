<template>
  <div class="register-page">
    <div class="register-container">
      <div class="register-split">

        <!-- Left: Brand Showcase -->
        <div class="brand-side">
          <div class="brand-bg"></div>
          <div class="brand-content">
            <div class="brand-logo">
              <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <circle cx="14" cy="14" r="12"/><path d="M14 8v12M8 14h12"/>
              </svg>
              <span>智慧云脑诊疗</span>
            </div>

            <h1 class="brand-title">创建您的<br/>健康档案</h1>
            <p class="brand-desc">注册后即可使用智能分诊、在线挂号等服务</p>

            <div class="brand-features">
              <div class="feature-item">
                <div class="feature-icon">
                  <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="10" r="8"/><path d="M10 6v8M6 10h8"/></svg>
                </div>
                <div>
                  <div class="feature-title">AI 智能分诊</div>
                  <div class="feature-desc">90 秒精准推荐科室</div>
                </div>
              </div>
              <div class="feature-item">
                <div class="feature-icon">
                  <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14M8 4v12M3 12h14"/></svg>
                </div>
                <div>
                  <div class="feature-title">在线挂号</div>
                  <div class="feature-desc">3 步完成，到院就诊</div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- Right: Registration Form -->
        <div class="form-side">
          <div class="form-card">
            <div class="form-header">
              <h2>患者注册</h2>
              <p>第 {{ step + 1 }} 步：{{ steps[step] }}</p>
            </div>

            <!-- Step Progress Bar -->
            <div class="step-bar">
              <div
                v-for="(s, i) in steps"
                :key="i"
                class="step-item"
                :class="{ active: step === i, done: step > i }"
              >
                <div class="step-bar-connector" v-if="i > 0" :class="{ done: step >= i }"></div>
                <div class="step-badge">
                  <svg v-if="step > i" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2.5">
                    <path d="M4 8l3 3 5-6"/>
                  </svg>
                  <span v-else>{{ i + 1 }}</span>
                </div>
                <div class="step-bar-label">{{ s }}</div>
              </div>
            </div>

            <div v-if="errorMsg" class="error-msg">⚠ {{ errorMsg }}</div>

            <!-- Step 1: Account Info -->
            <div v-show="step === 0" class="register-form">
              <div class="form-field">
                <label>用户名 <span class="req">*</span></label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>
                  </svg>
                  <input v-model="username" type="text" class="form-input" placeholder="请设置登录用户名" maxlength="20" />
                </div>
              </div>
              <div class="form-field">
                <label>手机号 <span class="req">*</span></label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <rect x="3" y="1" width="14" height="18" rx="3"/><path d="M10 14.5v.01"/>
                  </svg>
                  <input v-model="phone" type="tel" class="form-input" placeholder="请输入手机号" maxlength="11" :disabled="loading || captchaSending" />
                </div>
              </div>
              <div class="form-field">
                <label for="register-sms-code">短信验证码 <span class="req">*</span></label>
                <div class="sms-row">
                  <input id="register-sms-code" v-model.trim="captchaCode" type="text" class="form-input sms-input" inputmode="numeric" autocomplete="one-time-code" placeholder="请输入6位验证码" maxlength="6" :disabled="loading" />
                  <button type="button" class="captcha-btn" :disabled="loading || captchaSending || codeCountdown > 0" @click="sendVerificationCode">{{ captchaSending ? '发送中…' : codeCountdown > 0 ? `${codeCountdown}s 后重试` : '获取验证码' }}</button>
                </div>
                <p class="sms-hint">验证手机号归属后绑定患者账号，后续也可使用验证码登录。</p>
              </div>
              <div class="form-field">
                <label>密码 <span class="req">*</span></label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <rect x="3" y="8" width="14" height="10" rx="2"/><path d="M6 8V5a4 4 0 0 1 8 0v3"/>
                  </svg>
                  <input v-model="password" :type="showPwd ? 'text' : 'password'" class="form-input" placeholder="请设置登录密码" />
                  <button type="button" class="pwd-toggle" @click="showPwd = !showPwd" tabindex="-1">
                    <svg v-if="showPwd" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16">
                      <path d="M2 10s3-6 8-6 8 6 8 6-3 6-8 6-8-6-8-6z"/><circle cx="10" cy="10" r="2.5"/>
                    </svg>
                    <svg v-else viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16">
                      <path d="M2 10s3-6 8-6 8 6 8 6-3 6-8 6-8-6-8-6z"/><circle cx="10" cy="10" r="2.5"/><path d="M4 4l12 12"/>
                    </svg>
                  </button>
                </div>
              </div>
            </div>

            <!-- Step 2: Personal Info -->
            <div v-show="step === 1" class="register-form">
              <div class="form-field">
                <label>姓名 <span class="req">*</span></label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>
                  </svg>
                  <input v-model="name" type="text" class="form-input" placeholder="请输入真实姓名" />
                </div>
              </div>
              <div class="form-row">
                <div class="form-field flex-1">
                  <label>性别</label>
                  <div class="input-wrapper">
                    <select v-model="gender" class="form-input form-select">
                      <option value="男">男</option>
                      <option value="女">女</option>
                    </select>
                  </div>
                </div>
                <div class="form-field flex-1">
                  <label>年龄</label>
                  <div class="input-wrapper">
                    <input v-model.number="age" type="number" class="form-input" placeholder="年龄" min="0" max="150" />
                  </div>
                </div>
              </div>
            </div>

            <!-- Step 3: Medical History -->
            <div v-show="step === 2" class="register-form">
              <div class="form-field">
                <label>过敏史 <span class="opt">选填</span></label>
                <div class="input-wrapper">
                  <textarea v-model="allergyHistory" class="form-input form-textarea" placeholder="如：青霉素过敏、花粉过敏等" rows="2"></textarea>
                </div>
              </div>
              <div class="form-field">
                <label>既往史 <span class="opt">选填</span></label>
                <div class="input-wrapper">
                  <textarea v-model="pastHistory" class="form-input form-textarea" placeholder="如：高血压（2023 年确诊）、无糖尿病史" rows="2"></textarea>
                </div>
              </div>
              <div class="form-field">
                <label>当前用药 <span class="opt">选填</span></label>
                <div class="input-wrapper">
                  <textarea v-model="currentMedication" class="form-input form-textarea" placeholder="如：硝苯地平 30mg 每日一次" rows="2"></textarea>
                </div>
              </div>
            </div>

            <!-- Navigation -->
            <div class="form-nav">
              <button
                v-if="step > 0"
                type="button"
                class="nav-btn nav-prev"
                :disabled="loading || captchaSending"
                @click="step--"
              >上一步</button>
              <div class="nav-spacer" v-if="step === 0"></div>
              <button
                v-if="step < steps.length - 1"
                type="button"
                class="nav-btn nav-next"
                :disabled="loading || captchaSending"
                @click="nextStep"
              >下一步</button>
              <button
                v-else
                type="button"
                class="login-btn"
                :disabled="loading || captchaSending || registered"
                @click="handleRegister"
              >
                <span v-if="loading" class="spinner"></span>
                <span v-else-if="registered" class="btn-check">
                  <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M4 8l3 3 5-6"/></svg>
                </span>
                <span v-else class="btn-shine"></span>
                {{ loading ? '注册中...' : registered ? '注册成功' : '完成注册' }}
              </button>
            </div>

            <label class="privacy-consent">
              <input v-model="privacyConsent" type="checkbox" :disabled="loading" />
              <span>我已阅读并同意 <router-link to="/privacy" target="_blank">《隐私与敏感个人信息处理说明》</router-link>。</span>
            </label>
            <label class="privacy-consent">
              <input v-model="sensitiveDataConsent" type="checkbox" :disabled="loading" />
              <span>我单独同意平台为就诊、检查检验、处方和经授权的内部教学实训处理我的敏感个人信息。</span>
            </label>

            <div class="form-footer">
              已有账号？<router-link to="/login">立即登录</router-link>
            </div>
          </div>
        </div>

      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useAuth } from '@/composables/useAuth'
import { ElMessage } from 'element-plus'
import type { PatientRegisterRequest } from '@/types'

const { register, sendCaptcha } = useAuth()

const router = useRouter()
const step = ref(0)
const showPwd = ref(false)
const username = ref('')
const phone = ref('')
const password = ref('')
const name = ref('')
const gender = ref('男')
const age = ref(22)
const allergyHistory = ref('')
const pastHistory = ref('')
const currentMedication = ref('')
const errorMsg = ref('')
const loading = ref(false)
const registered = ref(false)
const privacyConsent = ref(false)
const sensitiveDataConsent = ref(false)
const captchaToken = ref('')
const captchaCode = ref('')
const captchaPhone = ref('')
const captchaSending = ref(false)
const codeCountdown = ref(0)
let codeTimer: ReturnType<typeof setInterval> | undefined

const steps = ['账号信息', '个人信息', '病史信息']

watch(phone, (value) => {
  if (value.trim() !== captchaPhone.value) {
    captchaToken.value = ''
    captchaCode.value = ''
    codeCountdown.value = 0
    clearInterval(codeTimer)
  }
})

function startCodeCountdown() {
  clearInterval(codeTimer)
  const deadline = Date.now() + 60000
  codeCountdown.value = 60
  codeTimer = setInterval(() => {
    codeCountdown.value = Math.max(0, Math.ceil((deadline - Date.now()) / 1000))
    if (codeCountdown.value <= 0) clearInterval(codeTimer)
  }, 1000)
}

async function sendVerificationCode() {
  if (loading.value || captchaSending.value || codeCountdown.value > 0) return
  const candidate = phone.value.trim()
  if (!/^1\d{10}$/.test(candidate)) { errorMsg.value = '请输入正确的手机号'; return }
  errorMsg.value = ''
  captchaSending.value = true
  try {
    const token = await sendCaptcha(candidate)
    if (!token) throw new Error('验证码服务未返回有效凭证')
    if (phone.value.trim() === candidate) {
      captchaToken.value = token
      captchaPhone.value = candidate
    }
    startCodeCountdown()
  } catch (error: any) {
    errorMsg.value = error?.message || '验证码发送失败，请稍后重试'
    if (error?.status === 429 || error?.code === 429) startCodeCountdown()
  } finally {
    captchaSending.value = false
  }
}

function validatePhoneVerification(): string | null {
  if (!captchaToken.value || captchaPhone.value !== phone.value.trim()) return '请先为当前手机号获取验证码'
  if (!/^\d{6}$/.test(captchaCode.value.trim())) return '请输入6位短信验证码'
  return null
}

function nextStep() {
  if (loading.value || captchaSending.value) return
  errorMsg.value = ''
  if (step.value === 0) {
    if (!username.value.trim()) { errorMsg.value = '请输入用户名'; return }
    if (!phone.value.trim() || !/^1\d{10}$/.test(phone.value)) { errorMsg.value = '请输入正确的手机号'; return }
    if (!password.value.trim() || password.value.length < 6) { errorMsg.value = '密码至少 6 位'; return }
    const verificationError = validatePhoneVerification()
    if (verificationError) { errorMsg.value = verificationError; return }
  }
  if (step.value === 1) {
    if (!name.value.trim()) { errorMsg.value = '请输入姓名'; return }
  }
  step.value++
}

async function handleRegister() {
  if (loading.value || captchaSending.value || registered.value) return
  errorMsg.value = ''
  const verificationError = validatePhoneVerification()
  if (verificationError) { errorMsg.value = verificationError; step.value = 0; return }
  if (!privacyConsent.value) { errorMsg.value = '请先阅读并同意隐私与敏感个人信息处理说明'; return }
  if (!sensitiveDataConsent.value) { errorMsg.value = '请单独同意敏感个人信息处理'; return }
  loading.value = true
  try {
    const request: PatientRegisterRequest = {
      username: username.value.trim(),
      password: password.value.trim(),
      name: name.value.trim(),
      phone: phone.value.trim(),
      gender: gender.value,
      age: age.value,
      allergyHistory: allergyHistory.value.trim() || '无',
      pastHistory: pastHistory.value.trim() || '无',
      currentMedication: currentMedication.value.trim() || '无',
      privacyConsent: true,
      sensitiveDataConsent: true,
      captchaToken: captchaToken.value,
      captchaCode: captchaCode.value.trim(),
    }
    await register(request)
    // 注册成功后提示并跳转
    registered.value = true
    ElMessage.success('注册成功，请登录')
    await new Promise(r => setTimeout(r, 1200))
    router.push('/login')
  } catch (error: any) {
    errorMsg.value = error.message || '注册失败'
  } finally {
    loading.value = false
  }
}
onUnmounted(() => clearInterval(codeTimer))
</script>

<style scoped>
.register-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg);
  padding: 20px;
}

.register-container { width: 100%; max-width: 1060px; }
.sms-row { display: flex; align-items: stretch; gap: 10px; }
.sms-row .sms-input { min-width: 0; padding-left: 12px; flex: 1; }
.captcha-btn { flex-shrink: 0; border: 1px solid var(--accent); border-radius: var(--radius); padding: 0 12px; background: transparent; color: var(--accent); font-size: 12px; cursor: pointer; white-space: nowrap; }
.captcha-btn:disabled { opacity: .5; cursor: not-allowed; }
.sms-hint { color: var(--muted); font-size: 12px; line-height: 1.6; margin-top: 7px; }

.register-split {
  display: grid;
  grid-template-columns: 1fr 1fr;
  border-radius: var(--radius-xl);
  overflow: hidden;
  min-height: 680px;
  box-shadow: var(--shadow-lg);
  background: var(--surface);
}

/* ═══ Brand Side ═══ */

.brand-side {
  position: relative;
  display: flex;
  align-items: center;
  padding: 44px 40px;
  overflow: hidden;
}

.brand-bg {
  position: absolute;
  inset: 0;
  background: linear-gradient(135deg, oklch(42% 0.10 160) 0%, oklch(35% 0.08 165) 50%, oklch(28% 0.06 170) 100%);
  z-index: 0;
}

.brand-bg::before {
  content: '';
  position: absolute;
  inset: 0;
  background: radial-gradient(ellipse at 20% 30%, oklch(54% 0.12 160 / 0.15) 0%, transparent 60%),
              radial-gradient(ellipse at 80% 70%, oklch(60% 0.10 180 / 0.08) 0%, transparent 50%);
}

.brand-content { position: relative; z-index: 1; color: #fff; }

.brand-logo {
  display: flex; align-items: center; gap: 10px;
  font-size: 18px; font-weight: 700; margin-bottom: 36px; opacity: 0.95;
}
.brand-logo svg { width: 28px; height: 28px; opacity: 0.9; }

.brand-title {
  font-size: 32px; font-weight: 600; line-height: 1.35;
  margin-bottom: 10px; letter-spacing: 0.02em;
}

.brand-desc {
  font-size: 14px; opacity: 0.7; line-height: 1.6; margin-bottom: 36px;
}

/* ═══ Features ═══ */

.brand-features { display: flex; flex-direction: column; gap: 16px; }

.feature-item {
  display: flex; align-items: flex-start; gap: 14px;
}

.feature-icon {
  flex-shrink: 0; width: 36px; height: 36px;
  display: flex; align-items: center; justify-content: center;
  border-radius: 10px; background: rgba(255,255,255,0.12);
  backdrop-filter: blur(4px); color: #fff;
}
.feature-icon svg { width: 18px; height: 18px; }
.feature-title { font-size: 14px; font-weight: 600; margin-bottom: 2px; }
.feature-desc { font-size: 12px; opacity: 0.65; }

/* ═══ Form Side ═══ */

.form-side {
  display: flex; align-items: center; justify-content: center;
  padding: 40px 36px; background: var(--surface);
}

.form-card { width: 100%; max-width: 420px; }

.form-header { text-align: center; margin-bottom: 8px; }
.form-header h2 { font-size: 24px; font-weight: 700; color: var(--fg); margin-bottom: 4px; }
.form-header p { font-size: 13px; color: var(--muted); }

/* ═══ Step Progress Bar ═══ */

.step-bar {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  margin: 20px 0 28px;
  padding: 0 4px;
}

.step-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  position: relative;
  flex: 1;
}

.step-bar-connector {
  position: absolute;
  top: 14px;
  right: 50%;
  width: 100%;
  height: 2.5px;
  background: var(--border);
  z-index: 0;
  border-radius: 2px;
  transition: background 0.4s;
}

.step-bar-connector.done {
  background: var(--accent);
}

.step-badge {
  position: relative;
  z-index: 1;
  width: 30px; height: 30px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 600;
  border: 2.5px solid var(--border);
  background: var(--surface);
  color: var(--muted);
  transition: all 0.35s var(--ease-out);
}

.step-item.active .step-badge {
  border-color: var(--accent);
  background: var(--accent);
  color: #fff;
  box-shadow: 0 0 0 4px var(--accent-soft);
}

.step-item.done .step-badge {
  border-color: var(--accent);
  background: var(--accent);
  color: #fff;
}

.step-badge svg { width: 14px; height: 14px; stroke: #fff; }

.step-bar-label {
  margin-top: 8px;
  font-size: 11px;
  color: var(--muted);
  white-space: nowrap;
  transition: color 0.3s;
}

.step-item.active .step-bar-label {
  color: var(--accent);
  font-weight: 600;
}

.step-item.done .step-bar-label {
  color: var(--fg);
}

/* ═══ Form Fields ═══ */

.register-form { display: flex; flex-direction: column; gap: 18px; }

.form-field label {
  display: block; font-size: 13px; font-weight: 500;
  color: var(--fg); margin-bottom: 6px;
}

.req { color: var(--danger); margin-left: 2px; }
.opt { color: var(--muted); font-weight: 400; font-size: 12px; margin-left: 4px; }

.input-wrapper { position: relative; }

.input-icon {
  position: absolute; left: 12px; top: 50%; transform: translateY(-50%);
  width: 18px; height: 18px; color: var(--muted); pointer-events: none; z-index: 1;
}

.form-input {
  width: 100%; height: 44px; padding: 0 36px 0 38px;
  border: 1.5px solid var(--border); border-radius: var(--radius);
  background: var(--surface); font-size: 14px; color: var(--fg);
  outline: none; transition: border-color 0.2s, box-shadow 0.2s;
  box-sizing: border-box;
}

.form-input:hover { border-color: var(--accent); }
.form-input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}
.form-input::placeholder { color: var(--muted); opacity: 0.6; }

/* Edge adds its own password reveal button; the form already provides one. */
.form-input[type='password']::-ms-reveal,
.form-input[type='password']::-ms-clear {
  display: none;
}

.form-select {
  appearance: none;
  background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 12 12' fill='none' stroke='%23666' stroke-width='1.5'%3E%3Cpath d='M3 5l3 3 3-3'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 12px center;
  padding-right: 32px;
  cursor: pointer;
}

.form-textarea {
  height: auto;
  padding: 10px 14px;
  resize: vertical;
  min-height: 60px;
  font-family: inherit;
}

.form-row {
  display: flex;
  gap: 12px;
}

.flex-1 { flex: 1; }

.pwd-toggle {
  position: absolute; right: 8px; top: 50%; transform: translateY(-50%);
  background: none; border: none; cursor: pointer;
  color: var(--muted); padding: 6px; display: flex;
}
.pwd-toggle:hover { color: var(--fg); }

/* ═══ Navigation ═══ */

.form-nav {
  display: flex;
  gap: 10px;
  margin-top: 24px;
}

.nav-spacer { flex: 1; }

.nav-btn {
  flex: 1;
  height: 44px;
  border-radius: var(--radius);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}

.nav-prev {
  border: 1.5px solid var(--border);
  background: var(--surface);
  color: var(--fg);
}

.nav-prev:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.nav-next {
  border: none;
  background: linear-gradient(135deg, oklch(50% 0.13 160) 0%, oklch(45% 0.11 170) 100%);
  color: #fff;
}

.nav-next:hover {
  box-shadow: 0 4px 14px oklch(50% 0.13 160 / 0.3);
}

/* ═══ Submit Button ═══ */

.login-btn {
  flex: 1;
  position: relative; height: 44px;
  border: none; border-radius: var(--radius);
  background: linear-gradient(135deg, oklch(50% 0.13 160) 0%, oklch(45% 0.11 170) 100%);
  color: #fff; font-size: 14px; font-weight: 600; cursor: pointer;
  overflow: hidden;
  display: flex; align-items: center; justify-content: center; gap: 8px;
  transition: transform 0.15s, box-shadow 0.2s;
}

.login-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 6px 20px oklch(50% 0.13 160 / 0.3);
}

.login-btn:active:not(:disabled) { transform: translateY(0); }
.login-btn:disabled { opacity: 0.6; cursor: not-allowed; }

.btn-shine {
  position: absolute; top: 0; left: -100%; width: 100%; height: 100%;
  background: linear-gradient(90deg, transparent, rgba(255,255,255,0.2), transparent);
  transition: left 0.6s;
}
.login-btn:hover .btn-shine { left: 100%; }

.spinner {
  width: 16px; height: 16px;
  border: 2px solid rgba(255,255,255,0.3); border-top-color: #fff;
  border-radius: 50%; animation: spin 0.7s linear infinite;
}

.btn-check { display: flex; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ═══ Footer ═══ */

.error-msg {
  background: var(--danger-soft); color: var(--danger);
  padding: 10px 14px; border-radius: var(--radius); font-size: 13px;
  margin-bottom: 16px;
}

.form-footer {
  text-align: center; margin-top: 20px;
  font-size: 13px; color: var(--muted);
}
.form-footer a { color: var(--accent); font-weight: 500; text-decoration: none; }
.form-footer a:hover { text-decoration: underline; }

.privacy-consent {
  display: flex; align-items: flex-start; gap: 8px; margin-top: 14px;
  color: var(--muted); font-size: 12px; line-height: 1.55; cursor: pointer;
}
.privacy-consent input { flex: 0 0 auto; margin-top: 3px; accent-color: var(--accent); }
.privacy-consent a { color: var(--accent); text-decoration: underline; }

/* ═══ Responsive ═══ */

@media (max-width: 860px) {
  .register-split { grid-template-columns: 1fr; min-height: auto; }
  .brand-side { padding: 32px 28px; }
  .brand-logo { margin-bottom: 24px; }
  .brand-title { font-size: 26px; }
  .brand-desc { margin-bottom: 24px; }
  .step-indicator { justify-content: center; }
  .brand-features { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
  .form-side { padding: 32px 24px; }
}

@media (max-width: 480px) {
  .register-page { padding: 12px; }
  .brand-side { padding: 24px 20px; }
  .brand-title { font-size: 22px; }
  .brand-features { grid-template-columns: 1fr; }
  .form-side { padding: 24px 16px; }
  .form-row { flex-direction: column; gap: 0; }
}
</style>
