<template>
  <div class="login-page">
    <el-card class="login-card fade-in">
      <div class="login-logo" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" width="22" height="22">
          <circle cx="12" cy="12" r="10" />
          <path d="M12 8v8M8 12h8" />
        </svg>
      </div>
      <h2>医生登录</h2>
      <p class="login-sub">智慧云脑诊疗平台 · 医生工作站</p>

      <el-alert v-if="errorMsg" type="error" :title="errorMsg" show-icon class="mb-md" closable />

      <el-form @submit.prevent="handleLogin" label-position="top">
        <el-form-item label="账号">
          <el-input v-model.trim="username" placeholder="请输入医生账号" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model.trim="password" type="password" placeholder="请输入密码" autocomplete="current-password" show-password />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loggingIn" style="width:100%">
            {{ loggingIn ? '登录中...' : '登录' }}
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useDoctorAuth } from '@/composables/useDoctorAuth'
const { doctorLogin, saveDoctorSession } = useDoctorAuth()
import { setRole } from '@/composables/useRole'

const router = useRouter()
const username = ref('')
const password = ref('')
const loggingIn = ref(false)
const errorMsg = ref('')

async function handleLogin() {
  if (!username.value) {
    errorMsg.value = '请输入账号'
    return
  }
  if (!password.value) {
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
.login-card { width: 100%; max-width: 400px; }
.login-logo { width: 48px; height: 48px; background: var(--accent); border-radius: 12px; display: grid; place-items: center; color: #fff; margin-bottom: 24px; }
.login-card h2 { font: 600 22px/1.3 var(--font-display); margin-bottom: 4px; }
.login-sub { font: 400 14px/1.4 var(--font-body); color: var(--muted); margin-bottom: 28px; }
.mb-md { margin-bottom: 16px; }
</style>
