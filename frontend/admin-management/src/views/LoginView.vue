<template>
  <div class="login-page">
    <div class="login-card fade-in">
      <div class="login-logo">⚙</div>
      <h2>管理员登录</h2>
      <p class="login-sub">AI 智慧云脑诊疗平台 · 管理端</p>

      <div v-if="errorMsg" class="alert alert-danger mb-md" role="alert">
        <span>⚠</span><span>{{ errorMsg }}</span>
      </div>

      <div class="form-group">
        <label for="username">管理员账号</label>
        <input type="text" id="username" v-model="username" class="form-control" placeholder="请输入管理员账号" aria-required="true" @keydown.enter="handleLogin" />
      </div>
      <div class="form-group">
        <label for="password">密码</label>
        <input type="password" id="password" v-model="password" class="form-control" placeholder="请输入密码" aria-required="true" @keydown.enter="handleLogin" />
      </div>
      <button type="button" class="btn btn-primary w-full btn-lg" :disabled="loggingIn" @click="handleLogin">
        <span v-if="loggingIn" class="spinner spinner-sm" aria-hidden="true"></span>
        {{ loggingIn ? '登录中...' : '登 录' }}
      </button>
      <p class="login-hint">
        演示账号: admin / 密码任意
      </p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { post } from '@/api/client'
import { ElMessage } from 'element-plus'

const router = useRouter()
const username = ref('')
const password = ref('')
const loggingIn = ref(false)
const errorMsg = ref('')

async function handleLogin() {
  if (!username.value.trim()) { errorMsg.value = '请输入管理员账号'; return }
  if (!password.value.trim()) { errorMsg.value = '请输入密码'; return }
  errorMsg.value = ''
  loggingIn.value = true
  try {
    const res = await post('/api/admin/login', {
      username: username.value,
      password: password.value,
    })
    localStorage.setItem('adminToken', res.token)
    localStorage.setItem('adminInfo', JSON.stringify(res.admin))
    ElMessage.success('登录成功')
    router.push('/')
  } catch {
    errorMsg.value = '用户名或密码错误'
    ElMessage.error('用户名或密码错误')
  } finally {
    loggingIn.value = false
  }
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: oklch(22% 0.008 160); padding: 20px; }
.login-card { background: var(--surface); border-radius: var(--radius-lg); padding: 40px; width: 100%; max-width: 400px; box-shadow: var(--shadow-lg); }
.login-logo { width: 48px; height: 48px; background: var(--accent); border-radius: 12px; display: grid; place-items: center; color: #fff; font-size: 24px; margin-bottom: 24px; }
.login-card h2 { font: 600 22px/1.3 var(--font-display); margin-bottom: 4px; }
.login-sub { font: 400 14px/1.4 var(--font-body); color: var(--muted); margin-bottom: 28px; }
.login-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); text-align: center; margin-top: 24px; }
</style>
