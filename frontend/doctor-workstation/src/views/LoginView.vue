<template>
  <div class="login-page">
    <div class="login-card fade-in">
      <div class="login-logo">+</div>
      <h2>医生登录</h2>
      <p class="login-sub">AI 智慧云脑诊疗平台 · 医生工作站</p>

      <div v-if="errorMsg" class="alert alert-danger" style="margin-bottom:16px;">
        <span>⚠</span><span>{{ errorMsg }}</span>
      </div>

      <div class="form-group">
        <label for="username">工号 / 用户名</label>
        <input type="text" id="username" v-model="username" class="form-control" placeholder="请输入工号" @keydown.enter="handleLogin" />
      </div>
      <div class="form-group">
        <label for="password">密码</label>
        <input type="password" id="password" v-model="password" class="form-control" placeholder="请输入密码" @keydown.enter="handleLogin" />
      </div>
      <div class="login-options">
        <label class="login-remember">
          <input type="checkbox" v-model="remember" /> 记住登录
        </label>
        <a href="#" class="login-forgot">忘记密码？</a>
      </div>
      <button class="btn btn-primary w-full btn-lg" :disabled="loggingIn" @click="handleLogin">
        {{ loggingIn ? '登录中…' : '登 录' }}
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

const router = useRouter()
const username = ref('')
const password = ref('')
const remember = ref(true)
const loggingIn = ref(false)
const errorMsg = ref('')

function handleLogin() {
  if (!username.value.trim()) {
    errorMsg.value = '请输入工号'
    return
  }
  errorMsg.value = ''
  loggingIn.value = true
  setTimeout(() => { router.push('/dashboard') }, 800)
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: oklch(22% 0.008 160); padding: 20px; }
.login-card { background: var(--surface); border-radius: var(--radius-lg); padding: 40px; width: 100%; max-width: 400px; box-shadow: var(--shadow-lg); }
.login-logo { width: 48px; height: 48px; background: var(--accent); border-radius: 12px; display: grid; place-items: center; font: 700 22px/1 var(--font-display); color: #fff; margin-bottom: 24px; }
.login-card h2 { font: 600 22px/1.3 var(--font-display); margin-bottom: 4px; }
.login-sub { font: 400 14px/1.4 var(--font-body); color: var(--muted); margin-bottom: 28px; }
.login-options { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
.login-remember { display: flex; align-items: center; gap: 6px; cursor: pointer; font: 400 13px/1 var(--font-body); color: var(--muted); }
.login-forgot { font: 400 13px/1 var(--font-body); color: var(--accent); }
.login-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); text-align: center; margin-top: 24px; }
</style>
