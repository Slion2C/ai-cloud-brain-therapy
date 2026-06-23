<template>
  <div class="login-page">
    <div class="login-card fade-in">
      <router-link to="/" class="logo" aria-label="智慧云脑诊疗首页">
        <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <circle cx="14" cy="14" r="12"/><path d="M14 8v12M8 14h12"/>
        </svg>
        智慧云脑诊疗
      </router-link>
      <h1>患者注册</h1>
      <p class="sub">注册后即可使用智能分诊、在线挂号等服务</p>

      <div class="error-msg" v-if="errorMsg">{{ errorMsg }}</div>

      <div class="field">
        <label for="name">姓名</label>
        <input type="text" v-model="name" placeholder="请输入姓名" />
      </div>
      <div class="field">
        <label for="phone">手机号</label>
        <input type="tel" v-model="phone" placeholder="请输入手机号" maxlength="11" />
      </div>
      <div class="field">
        <label for="idCard">身份证号</label>
        <input type="text" v-model="idCard" placeholder="请输入身份证号" />
      </div>
      <div class="field">
        <label for="password">设置密码</label>
        <input type="password" v-model="password" placeholder="请设置登录密码" />
      </div>
      <div class="field">
        <label for="code">验证码</label>
        <div class="input-row">
          <input type="text" v-model="code" placeholder="请输入验证码" maxlength="6" />
          <button class="btn-code" :disabled="codeCountdown > 0" @click="sendVerificationCode">
            {{ codeCountdown > 0 ? `${codeCountdown}s` : '获取验证码' }}
          </button>
        </div>
      </div>
      <button class="btn-login" @click="handleRegister">注册</button>

      <div class="login-footer">
        已有账号？<router-link to="/login">立即登录</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuth } from '@/composables/useAuth'

const { sendCaptcha, register } = useAuth()

const router = useRouter()
const name = ref('')
const phone = ref('13800000000')
const idCard = ref('')
const password = ref('')
const code = ref('')
const codeCountdown = ref(0)
const errorMsg = ref('')
const loading = ref(false)
let codeTimer: ReturnType<typeof setInterval> | null = null

async function sendVerificationCode() {
  if (!/^1\d{10}$/.test(phone.value)) {
    errorMsg.value = '请输入正确的手机号'
    return
  }
  errorMsg.value = ''
  try {
    const captchaToken = await sendCaptcha(phone.value)
    code.value = '123456'
    codeCountdown.value = 60
    codeTimer = setInterval(() => {
      codeCountdown.value--
      if (codeCountdown.value <= 0 && codeTimer) clearInterval(codeTimer)
    }, 1000)
  } catch (err: any) {
    errorMsg.value = err.message || '验证码发送失败'
  }
}

async function handleRegister() {
  if (!name.value || !phone.value || !idCard.value || !password.value) {
    errorMsg.value = '请填写所有必填字段'
    return
  }
  errorMsg.value = ''
  loading.value = true
  try {
    await register({
      username: phone.value,
      password: password.value,
      name: name.value,
      phone: phone.value,
    })
    router.push('/login')
  } catch (err: any) {
    errorMsg.value = err.message || '注册失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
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
.btn-login { width: 100%; padding: 12px; background: var(--accent); color: white; border: none; border-radius: var(--radius); font-size: 15px; font-weight: 500; cursor: pointer; margin-top: 8px; }
.btn-login:hover { background: color-mix(in oklch, var(--accent) 88%, black); }
.login-footer { text-align: center; margin-top: 20px; font-size: 13px; color: var(--muted); }
.login-footer a { color: var(--accent); }
.error-msg { background: var(--danger-soft); color: var(--danger); padding: 10px 14px; border-radius: var(--radius); font-size: 13px; margin-bottom: var(--gap-md); }
</style>
