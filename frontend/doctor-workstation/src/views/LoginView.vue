<template>
  <div class="login-page">
    <div class="login-card fade-in">
      <div class="login-logo">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" width="22" height="22" aria-hidden="true">
          <circle cx="12" cy="12" r="10"/>
          <path d="M12 8v8M8 12h8"/>
        </svg>
      </div>
      <h2>医生登录</h2>
      <p class="login-sub">AI 智慧云脑诊疗平台 · 医生工作站</p>

      <div v-if="errorMsg" class="alert alert-danger mb-md" role="alert">
        <span>⚠</span><span>{{ errorMsg }}</span>
      </div>

      <div class="form-group">
        <label for="username">工号 / 用户名</label>
        <input type="text" id="username" v-model="username" class="form-control" placeholder="请输入工号" aria-required="true" @keydown.enter="handleLogin" />
      </div>
      <div class="form-group">
        <label for="password">密码</label>
        <input type="password" id="password" v-model="password" class="form-control" placeholder="请输入密码" aria-required="true" @keydown.enter="handleLogin" />
      </div>
      <div class="login-options">
        <label class="login-remember">
          <input type="checkbox" v-model="remember" /> 记住登录
        </label>
      </div>
      <button type="button" class="btn btn-primary w-full btn-lg" :disabled="loggingIn" @click="handleLogin">
        <span v-if="loggingIn" class="spinner spinner-sm" aria-hidden="true"></span>
        {{ loggingIn ? '登录中...' : '登 录' }}
      </button>
      <p class="login-hint">
        演示账号: admin / 密码任填
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useDoctorAuth } from '@/composables/useDoctorAuth'
import { setRole } from '@/composables/useRole'

const { doctorLogin, saveDoctorSession } = useDoctorAuth()

const router = useRouter()
const username = ref('')
const password = ref('')
const remember = ref(true)
const loggingIn = ref(false)
const errorMsg = ref('')

async function handleLogin() {
  if (!username.value.trim()) {
    errorMsg.value = '请输入工号'
    return
  }
  if (!password.value.trim()) {
    errorMsg.value = '请输入密码'
    return
  }
  errorMsg.value = ''
  loggingIn.value = true
  try {
    const result = await doctorLogin(username.value, password.value)
    saveDoctorSession(result)
    setRole(result.doctor.roleId)
    router.push('/dashboard')
  } catch (error) {
    errorMsg.value = error.message || '登录失败'
  } finally {
    loggingIn.value = false
  }
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: oklch(22% 0.008 160); padding: 20px; }
.login-card { background: var(--surface); border-radius: var(--radius-lg); padding: 40px; width: 100%; max-width: 400px; box-shadow: var(--shadow-lg); }
.login-logo { width: 48px; height: 48px; background: var(--accent); border-radius: 12px; display: grid; place-items: center; color: #fff; margin-bottom: 24px; }
.login-card h2 { font: 600 22px/1.3 var(--font-display); margin-bottom: 4px; }
.login-sub { font: 400 14px/1.4 var(--font-body); color: var(--muted); margin-bottom: 28px; }
.login-options { display: flex; align-items: center; justify-content: flex-end; margin-bottom: 20px; }
.login-remember { display: flex; align-items: center; gap: 6px; cursor: pointer; font: 400 13px/1 var(--font-body); color: var(--muted); }
.login-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); text-align: center; margin-top: 24px; }
</style>
