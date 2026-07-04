<template>
  <div class="login-page">
    <div class="login-container">
      <div class="login-split">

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

            <h1 class="brand-title">智慧诊疗，<br/>温暖相伴</h1>
            <p class="brand-desc">AI 智慧诊疗 · 从分诊到复诊一站相伴</p>

            <div class="brand-features">
              <div
                v-for="(item, i) in features"
                :key="i"
                class="feature-item"
                :style="{ animationDelay: `${0.15 * (i + 1)}s` }"
              >
                <div class="feature-icon" v-html="item.icon"></div>
                <div>
                  <div class="feature-title">{{ item.title }}</div>
                  <div class="feature-desc">{{ item.desc }}</div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- Right: Login Form -->
        <div class="form-side">
          <div class="form-card">
            <div class="form-header">
              <h2>患者登录</h2>
              <p>登录后可使用智能分诊、在线挂号等服务</p>
            </div>

            <el-alert v-if="errorMsg" type="error" :title="errorMsg" show-icon closable class="mb-md" />

            <!-- Tab: 手机号登录 / 账号密码 -->
            <el-tabs v-model="tab" class="login-tabs">
              <el-tab-pane label="手机号登录" name="phone">
                <el-form class="login-form">
                  <div class="form-field">
                    <label>手机号</label>
                    <div class="input-wrapper">
                      <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                        <rect x="3" y="1" width="14" height="18" rx="3"/><path d="M10 14.5v.01"/>
                      </svg>
                      <el-input v-model="phone" placeholder="请输入手机号" maxlength="11" :disabled="loading" />
                    </div>
                  </div>
                  <div class="form-field">
                    <label>验证码</label>
                    <div class="input-wrapper input-row">
                      <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                        <rect x="3" y="3" width="14" height="14" rx="2"/><path d="M10 7v3.5l2 1"/>
                      </svg>
                      <el-input v-model="code" placeholder="验证码" maxlength="6" :disabled="loading" />
                      <button
                        type="button"
                        class="captcha-btn"
                        :disabled="codeCountdown > 0 || loading"
                        @click="sendVerificationCode"
                      >
                        {{ codeCountdown > 0 ? `${codeCountdown}s` : '获取验证码' }}
                      </button>
                    </div>
                  </div>
                  <button type="button" class="login-btn" :disabled="loading" @click="handleLogin">
                    <span v-if="loading" class="spinner"></span>
                    <span v-else class="btn-shine"></span>
                    {{ loading ? '登录中...' : '登 录' }}
                  </button>
                </el-form>
              </el-tab-pane>

              <el-tab-pane label="账号密码" name="account">
                <el-form class="login-form">
                  <div class="form-field">
                    <label>账号</label>
                    <div class="input-wrapper">
                      <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                        <circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>
                      </svg>
                      <el-input v-model="username" placeholder="就诊卡号或身份证号" :disabled="loading" />
                    </div>
                  </div>
                  <div class="form-field">
                    <label>密码</label>
                    <div class="input-wrapper">
                      <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                        <rect x="3" y="8" width="14" height="10" rx="2"/><path d="M6 8V5a4 4 0 0 1 8 0v3"/>
                      </svg>
                      <el-input
                        v-model="password"
                        placeholder="请输入密码"
                        :disabled="loading"
                        show-password
                      />
                    </div>
                  </div>
                  <div class="form-options">
                    <label class="remember-me">
                      <input type="checkbox" v-model="remember" />
                      <span>记住登录</span>
                    </label>
                    <router-link to="/" class="forgot-link">忘记密码？</router-link>
                  </div>
                  <button type="button" class="login-btn" :disabled="loading" @click="handleLogin">
                    <span v-if="loading" class="spinner"></span>
                    <span v-else class="btn-shine"></span>
                    {{ loading ? '登录中...' : '登 录' }}
                  </button>
                </el-form>
              </el-tab-pane>
            </el-tabs>

            <div class="form-footer">
              还没有账号？<router-link to="/register">立即注册</router-link>
            </div>

            <p class="demo-hint">演示账号：patient001 / 123456</p>
          </div>
        </div>

      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
// @ts-nocheck
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useAuth } from '@/composables/useAuth'

const REMEMBER_KEY = 'patient_login_remember'

function getDeviceId(): string {
  const key = 'patientDeviceId'
  let id = localStorage.getItem(key)
  if (!id) {
    id = crypto.randomUUID?.() || `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
    localStorage.setItem(key, id)
  }
  return id
}

const { sendCaptcha, login } = useAuth()

const router = useRouter()
const route = useRoute()
const tab = ref('account')
const phone = ref('')
const code = ref('')
const username = ref('')
const password = ref('')
const remember = ref(false)
const codeCountdown = ref(0)
const errorMsg = ref('')
const loading = ref(false)
const captchaToken = ref('')
let codeTimer = null

const features = [
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="10" r="8"/><path d="M10 6v8M6 10h8"/></svg>',
    title: 'AI 智能分诊',
    desc: '90 秒精准推荐科室',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14M8 4v12M3 12h14"/></svg>',
    title: '在线挂号',
    desc: '3 步完成，到院就诊',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M4 4h16v16H4z"/><path d="M8 4v16M16 4v16M4 8h16M4 16h16"/></svg>',
    title: '电子病历',
    desc: '全流程数字化，云端存档',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M10 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M9 12l2 2 4-4"/></svg>',
    title: '诊后关怀',
    desc: '用药提醒、复诊推送',
  },
]

async function sendVerificationCode() {
  if (!/^1\d{10}$/.test(phone.value)) {
    errorMsg.value = '请输入正确的手机号'
    return
  }
  errorMsg.value = ''
  try {
    captchaToken.value = await sendCaptcha(phone.value)
    code.value = '123456'
  } catch (error) {
    errorMsg.value = error.message || '验证码发送失败'
    return
  }
  codeCountdown.value = 60
  codeTimer = setInterval(() => {
    codeCountdown.value--
    if (codeCountdown.value <= 0) {
      clearInterval(codeTimer)
    }
  }, 1000)
}

async function ensureCaptchaToken() {
  if (captchaToken.value) return captchaToken.value
  captchaToken.value = await sendCaptcha(phone.value || '13812345678')
  return captchaToken.value
}

async function handleLogin() {
  errorMsg.value = ''
  loading.value = true
  try {
    const loginUsername = tab.value === 'account' ? username.value.trim() : phone.value.trim()
    const loginPassword = password.value.trim() || '123456'
    if (!loginUsername) {
      throw new Error(tab.value === 'account' ? '请输入账号' : '请输入手机号')
    }
    if (!loginPassword) {
      throw new Error('请输入密码')
    }
    const token = await ensureCaptchaToken()
    await login({
      username: loginUsername,
      password: loginPassword,
      captchaCode: code.value.trim() || '123456',
      captchaToken: token,
      deviceId: getDeviceId(),
      rememberPassword: remember.value,
    })
    if (remember.value) {
      localStorage.setItem(REMEMBER_KEY, JSON.stringify({ username: loginUsername, password: loginPassword }))
    } else {
      localStorage.removeItem(REMEMBER_KEY)
    }
    const redirect = (route.query.redirect as string) || '/'
    router.push(redirect)
  } catch (error) {
    errorMsg.value = error.message || '登录失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  const saved = localStorage.getItem(REMEMBER_KEY)
  if (saved) {
    try {
      const { username: u, password: p } = JSON.parse(saved)
      username.value = u || ''
      password.value = p || ''
      remember.value = true
    } catch { /* ignore */ }
  }
})
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg);
  padding: 20px;
}

.login-container {
  width: 100%;
  max-width: 1060px;
}

.login-split {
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

.brand-content {
  position: relative;
  z-index: 1;
  color: #fff;
}

.brand-logo {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 48px;
  opacity: 0.95;
}

.brand-logo svg {
  width: 28px;
  height: 28px;
  opacity: 0.9;
}

.brand-title {
  font-size: 32px;
  font-weight: 600;
  line-height: 1.35;
  margin-bottom: 14px;
  letter-spacing: 0.02em;
}

.brand-desc {
  font-size: 14px;
  opacity: 0.7;
  line-height: 1.6;
  margin-bottom: 44px;
}

.brand-features {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.feature-item {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  opacity: 0;
  animation: fadeInUp 0.5s var(--ease-out) forwards;
}

@keyframes fadeInUp {
  from { opacity: 0; transform: translateY(12px); }
  to   { opacity: 1; transform: translateY(0); }
}

.feature-icon {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.12);
  backdrop-filter: blur(4px);
  color: #fff;
}

.feature-icon svg {
  width: 18px;
  height: 18px;
}

.feature-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 2px;
}

.feature-desc {
  font-size: 12px;
  opacity: 0.65;
}

/* ═══ Form Side ═══ */

.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 36px;
  background: var(--surface);
}

.form-card {
  width: 100%;
  max-width: 380px;
}

.form-header {
  text-align: center;
  margin-bottom: 28px;
}

.form-header h2 {
  font-size: 24px;
  font-weight: 700;
  color: var(--fg);
  margin-bottom: 6px;
}

.form-header p {
  font-size: 14px;
  color: var(--muted);
}

/* ═══ Tabs ═══ */

.login-tabs :deep(.el-tabs__header) {
  margin-bottom: 24px;
}

.login-tabs :deep(.el-tabs__item) {
  font-size: 14px;
  font-weight: 500;
  color: var(--muted);
  height: 40px;
  line-height: 40px;
  padding: 0 4px;
  transition: color 0.2s;
}

.login-tabs :deep(.el-tabs__item.is-active) {
  color: var(--accent);
  font-weight: 600;
}

.login-tabs :deep(.el-tabs__active-bar) {
  background: var(--accent);
  height: 2.5px;
  border-radius: 2px;
}

.login-tabs :deep(.el-tabs__nav-wrap::after) {
  background: var(--border);
  height: 1px;
}

/* ═══ Form Fields ═══ */

.login-form {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.form-field label {
  display: block;
  font-size: 13px;
  font-weight: 500;
  color: var(--fg);
  margin-bottom: 6px;
}

.input-wrapper {
  position: relative;
}

.input-icon {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  width: 18px;
  height: 18px;
  color: var(--muted);
  pointer-events: none;
  z-index: 1;
}

.input-wrapper :deep(.el-input__wrapper) {
  padding-left: 38px;
  border-radius: var(--radius);
  border: 1.5px solid var(--border);
  background: var(--surface);
  box-shadow: none !important;
  transition: border-color 0.2s, box-shadow 0.2s;
}

.input-wrapper :deep(.el-input__wrapper):hover {
  border-color: var(--accent);
}

.input-wrapper :deep(.el-input__wrapper.is-focus) {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft) !important;
}

.input-wrapper :deep(.el-input__inner) {
  font-size: 14px;
  height: 44px;
}

.input-row {
  display: flex;
  gap: 10px;
}

.input-row :deep(.el-input__wrapper) {
  flex: 1;
}

.captcha-btn {
  flex-shrink: 0;
  padding: 0 16px;
  height: 44px;
  border: 1.5px solid var(--accent);
  border-radius: var(--radius);
  background: transparent;
  color: var(--accent);
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.2s;
}

.captcha-btn:hover:not(:disabled) {
  background: var(--accent-soft);
}

.captcha-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

/* ═══ Options ═══ */

.form-options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.remember-me {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--muted);
  cursor: pointer;
}

.remember-me input[type="checkbox"] {
  width: 15px;
  height: 15px;
  accent-color: var(--accent);
}

.forgot-link {
  color: var(--accent);
  text-decoration: none;
}

.forgot-link:hover {
  text-decoration: underline;
}

/* ═══ Login Button ═══ */

.login-btn {
  position: relative;
  width: 100%;
  height: 46px;
  border: none;
  border-radius: var(--radius);
  background: linear-gradient(135deg, oklch(50% 0.13 160) 0%, oklch(45% 0.11 170) 100%);
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.15s, box-shadow 0.2s;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.login-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 6px 20px oklch(50% 0.13 160 / 0.3);
}

.login-btn:active:not(:disabled) {
  transform: translateY(0);
}

.login-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* Shimmer shine effect */
.btn-shine {
  position: absolute;
  top: 0;
  left: -100%;
  width: 100%;
  height: 100%;
  background: linear-gradient(90deg, transparent, rgba(255,255,255,0.2), transparent);
  transition: left 0.6s;
}

.login-btn:hover .btn-shine {
  left: 100%;
}

.spinner {
  width: 18px;
  height: 18px;
  border: 2px solid rgba(255,255,255,0.3);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.7s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

/* ═══ Footer ═══ */

.form-footer {
  text-align: center;
  margin-top: 24px;
  font-size: 13px;
  color: var(--muted);
}

.form-footer a {
  color: var(--accent);
  font-weight: 500;
  text-decoration: none;
}

.form-footer a:hover {
  text-decoration: underline;
}

.demo-hint {
  text-align: center;
  margin-top: 16px;
  font-size: 12px;
  color: var(--muted);
  opacity: 0.6;
}

/* ═══ Error ═══ */

.mb-md {
  margin-bottom: 16px;
}

/* ═══ Responsive ═══ */

@media (max-width: 860px) {
  .login-split {
    grid-template-columns: 1fr;
    min-height: auto;
  }

  .brand-side {
    padding: 32px 28px;
    min-height: 280px;
  }

  .brand-logo {
    margin-bottom: 28px;
  }

  .brand-title {
    font-size: 26px;
  }

  .brand-desc {
    margin-bottom: 28px;
  }

  .brand-features {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 14px;
  }

  .form-side {
    padding: 32px 24px;
  }
}

@media (max-width: 480px) {
  .login-page {
    padding: 12px;
  }

  .brand-side {
    padding: 24px 20px;
    min-height: 220px;
  }

  .brand-title {
    font-size: 22px;
  }

  .brand-features {
    grid-template-columns: 1fr;
  }

  .form-side {
    padding: 24px 16px;
  }

  .input-row {
    flex-direction: column;
  }

  .captcha-btn {
    width: 100%;
  }
}
</style>
