<template>
  <div class="login-page">
    <div class="login-card fade-in">
      <router-link to="/" class="logo" aria-label="智慧云脑诊疗首页">
        <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <circle cx="14" cy="14" r="12"/><path d="M14 8v12M8 14h12"/>
        </svg>
        智慧云脑诊疗
      </router-link>
      <h1>患者登录</h1>
      <p class="sub">登录后即可使用智能分诊、在线挂号等服务</p>

      <el-alert v-if="errorMsg" type="error" :title="errorMsg" show-icon closable class="mb-md" />

      <el-tabs v-model="tab" class="mb-md">
        <el-tab-pane label="手机号登录" name="phone">
          <el-form>
            <el-form-item label="手机号">
              <el-input v-model="phone" placeholder="请输入手机号" maxlength="11" />
            </el-form-item>
            <el-form-item label="验证码">
              <el-row :gutter="8">
                <el-col :span="14">
                  <el-input v-model="code" placeholder="请输入验证码" maxlength="6" />
                </el-col>
                <el-col :span="10">
                  <el-button :disabled="codeCountdown > 0 || loading" @click="sendVerificationCode" style="width:100%">
                    {{ codeCountdown > 0 ? `${codeCountdown}s` : '获取验证码' }}
                  </el-button>
                </el-col>
              </el-row>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="loading" @click="handleLogin" style="width:100%">登录</el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="账号密码" name="account">
          <el-form>
            <el-form-item label="账号">
              <el-input v-model="username" placeholder="就诊卡号或身份证号" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input v-model="password" type="password" placeholder="请输入密码" show-password />
            </el-form-item>
            <el-form-item>
              <el-checkbox v-model="rememberPassword">记住密码</el-checkbox>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="loading" @click="handleLogin" style="width:100%">登录</el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <div class="login-footer">
        还没有账号？<router-link to="/register">立即注册</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { apiRequest, postJson, savePatientSession } from '@/api/client.js'

const router = useRouter()
const tab = ref('account')
const phone = ref('13812345678')
const code = ref('123456')
const username = ref('patient001')
const password = ref('123456')
const codeCountdown = ref(0)
const errorMsg = ref('')
const loading = ref(false)
const captchaToken = ref('')
const rememberPassword = ref(false)
let codeTimer = null

function switchTab(t) {
  tab.value = t
  errorMsg.value = ''
}

async function sendVerificationCode() {
  if (!/^1\d{10}$/.test(phone.value)) {
    errorMsg.value = '请输入正确的手机号'
    return
  }
  errorMsg.value = ''
  try {
    const response = await postJson('/api/auth/captcha/send', { phone: phone.value })
    captchaToken.value = response.captchaToken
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
  const response = await postJson('/api/auth/captcha/send', { phone: phone.value || '13812345678' })
  captchaToken.value = response.captchaToken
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
    const loginData = await postJson('/api/patient/login', {
      username: loginUsername,
      password: loginPassword,
      captchaCode: code.value.trim() || '123456',
      captchaToken: token,
      rememberPassword: rememberPassword.value,
      deviceId: getDeviceId()
    })
    savePatientSession(loginData)
    router.push('/')
  } catch (error) {
    errorMsg.value = error.message || '登录失败'
  } finally {
    loading.value = false
  }
}

function createDeviceId() {
  const deviceId = `web-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`
  localStorage.setItem('patientDeviceId', deviceId)
  return deviceId
}

function getDeviceId() {
  return localStorage.getItem('patientDeviceId') || createDeviceId()
}

async function loadRememberedPassword() {
  try {
    const data = await apiRequest(`/api/patient/remember-password?deviceId=${encodeURIComponent(getDeviceId())}`, {
      method: 'GET'
    })
    if (data?.remembered) {
      tab.value = 'account'
      username.value = data.username || username.value
      password.value = data.password || ''
      rememberPassword.value = true
    }
  } catch (error) {
    // 记住密码失败不阻断正常登录。
  }
}

onMounted(loadRememberedPassword)
</script>

<style scoped>
.login-page { display: grid; place-items: center; min-height: 100vh; background: var(--bg); }
.login-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 40px 36px; width: 100%; max-width: 420px; box-shadow: var(--shadow-sm); }
.logo { display: flex; align-items: center; justify-content: center; gap: 10px; font-size: 20px; font-weight: 700; color: var(--fg); margin-bottom: 32px; }
.logo svg { width: 28px; height: 28px; color: var(--accent); }
.login-card h1 { font-size: 22px; font-weight: 700; text-align: center; margin-bottom: 6px; }
.login-card .sub { text-align: center; color: var(--muted); font-size: 14px; margin-bottom: 28px; }
.field { margin-bottom: var(--gap-md); }
.field label { display: block; font-size: 13px; color: var(--muted); margin-bottom: 4px; font-weight: 500; }
.field input { width: 100%; padding: 11px 14px; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); font-size: 14px; outline: none; transition: border-color 0.15s; }
.field input:focus { border-color: var(--accent); }
.field .input-row { display: flex; gap: 8px; }
.field .input-row input { flex: 1; }
.field .input-row .btn-code { padding: 10px 14px; border: 1px solid var(--accent); border-radius: var(--radius); color: var(--accent); font-size: 13px; white-space: nowrap; background: transparent; cursor: pointer; }
.field .input-row .btn-code:hover { background: var(--accent-soft); }
.field .input-row .btn-code:disabled { opacity: 0.4; cursor: not-allowed; }
.tab-bar { display: flex; margin-bottom: 24px; border-bottom: 1px solid var(--border); }
.tab-bar .tab { padding: 10px 0; flex: 1; text-align: center; font-size: 14px; color: var(--muted); cursor: pointer; border-bottom: 2px solid transparent; transition: all 0.15s; }
.tab-bar .tab.active { color: var(--accent); border-bottom-color: var(--accent); font-weight: 600; }
.btn-login { width: 100%; padding: 12px; background: var(--accent); color: white; border: none; border-radius: var(--radius); font-size: 15px; font-weight: 500; cursor: pointer; margin-top: 8px; }
.btn-login:hover:not(:disabled) { background: color-mix(in oklch, var(--accent) 88%, black); }
.btn-login:disabled { opacity: 0.65; cursor: not-allowed; }
.remember-row { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--muted); margin: -4px 0 12px; cursor: pointer; }
.remember-row input { width: 14px; height: 14px; accent-color: var(--accent); }
.login-footer { text-align: center; margin-top: 20px; font-size: 13px; color: var(--muted); }
.login-footer a { color: var(--accent); }
.error-msg { background: var(--danger-soft); color: var(--danger); padding: 10px 14px; border-radius: var(--radius); font-size: 13px; margin-bottom: var(--gap-md); }
</style>
