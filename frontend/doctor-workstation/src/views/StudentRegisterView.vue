<template>
  <main class="register-page">
    <form class="register-card" novalidate @submit.prevent="submit">
      <h1>实训学生注册</h1>
      <p class="hint">请使用课堂发放的邀请码。编号建议用参与者编号（如 S01），不要填写真实姓名。</p>

      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <p v-if="done" class="success" role="status">注册成功，编号 {{ done }}。<router-link to="/login">去登录</router-link></p>

      <label for="sr-code">邀请码</label>
      <input id="sr-code" v-model="inviteCode" autocomplete="off" placeholder="如 ABCDE-FGHJK" :disabled="busy || !!done" />

      <label for="sr-user">参与者编号</label>
      <input id="sr-user" v-model="username" autocomplete="username" placeholder="2-32 位字母、数字、- 或 _" :disabled="busy || !!done" />

      <label for="sr-pwd">密码</label>
      <input id="sr-pwd" v-model="password" type="password" autocomplete="new-password" placeholder="6-64 位" :disabled="busy || !!done" />

      <label for="sr-pwd2">确认密码</label>
      <input id="sr-pwd2" v-model="password2" type="password" autocomplete="new-password" :disabled="busy || !!done" />

      <button type="submit" :disabled="busy || !!done">{{ busy ? '注册中…' : '注 册' }}</button>
      <p class="back"><router-link to="/login">已有账号，返回登录</router-link></p>
    </form>
  </main>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { studentRegister } from '@/composables/useTraining'

const inviteCode = ref(''), username = ref(''), password = ref(''), password2 = ref('')
const busy = ref(false), error = ref(''), done = ref('')

function validate(): string {
  if (!inviteCode.value.trim()) return '请输入邀请码'
  if (!/^[A-Za-z0-9_-]{2,32}$/.test(username.value.trim())) return '编号须为 2-32 位字母、数字、- 或 _'
  if (password.value.length < 6 || password.value.length > 64) return '密码须为 6-64 位'
  if (password.value !== password2.value) return '两次输入的密码不一致'
  return ''
}

async function submit() {
  error.value = validate()
  if (error.value) return
  busy.value = true
  try {
    const result = await studentRegister({ username: username.value.trim(), password: password.value, inviteCode: inviteCode.value.trim() })
    done.value = result?.username || username.value.trim()
  } catch (e) {
    error.value = (e as Error).message || '注册失败'
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
.register-page { min-height: 100vh; display: flex; align-items: center; justify-content: center; background: var(--bg); padding: 20px; }
.register-card { width: 100%; max-width: 420px; background: var(--surface); border-radius: var(--radius-lg); box-shadow: var(--shadow-lg); padding: 32px; display: flex; flex-direction: column; gap: 8px; }
h1 { font-size: 22px; margin: 0; color: var(--fg); }
.hint { margin: 0 0 8px; font-size: 13px; color: var(--muted); line-height: 1.6; }
label { font-size: 13px; font-weight: 600; color: var(--muted); margin-top: 6px; }
input { height: 40px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); font-size: 14px; background: var(--surface); color: var(--fg); }
input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
button { margin-top: 14px; height: 42px; border: 0; border-radius: var(--radius-sm); background: var(--accent); color: #fff; font-size: 15px; font-weight: 600; cursor: pointer; }
button:disabled { opacity: 0.6; cursor: not-allowed; }
.error { margin: 0; padding: 8px 12px; border-radius: var(--radius-sm); background: var(--danger-soft); color: var(--danger); font-size: 13px; }
.success { margin: 0; padding: 8px 12px; border-radius: var(--radius-sm); background: var(--success-soft); color: var(--success); font-size: 13px; }
.success a, .back a { color: var(--accent); font-weight: 600; }
.back { text-align: center; font-size: 13px; margin: 8px 0 0; }
</style>
