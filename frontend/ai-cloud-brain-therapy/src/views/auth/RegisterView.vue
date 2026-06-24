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

      <el-alert v-if="errorMsg" type="error" :title="errorMsg" show-icon closable class="mb-md" />

      <el-form>
        <el-form-item label="用户名">
          <el-input v-model="username" placeholder="请设置登录用户名" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="name" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="phone" placeholder="请输入手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="password" type="password" placeholder="请设置登录密码" show-password />
        </el-form-item>
        <el-form-item label="性别">
          <el-select v-model="gender" style="width:100%">
            <el-option label="男" value="男" />
            <el-option label="女" value="女" />
          </el-select>
        </el-form-item>
        <el-form-item label="年龄">
          <el-input v-model.number="age" type="number" placeholder="请输入年龄" />
        </el-form-item>
        <el-form-item label="过敏史">
          <el-input v-model="allergyHistory" placeholder="请输入过敏史（选填）" />
        </el-form-item>
        <el-form-item label="既往史">
          <el-input v-model="pastHistory" placeholder="请输入既往史（选填）" />
        </el-form-item>
        <el-form-item label="当前用药">
          <el-input v-model="currentMedication" placeholder="请输入当前用药情况（选填）" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleRegister" style="width:100%">注册</el-button>
        </el-form-item>
      </el-form>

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

const { register } = useAuth()

const router = useRouter()
const username = ref('')
const name = ref('')
const phone = ref('')
const password = ref('')
const gender = ref('男')
const age = ref(22)
const allergyHistory = ref('')
const pastHistory = ref('')
const currentMedication = ref('')
const errorMsg = ref('')
const loading = ref(false)

async function handleRegister() {
  if (!username.value || !name.value || !phone.value || !password.value) {
    errorMsg.value = '请填写所有必填字段（用户名、姓名、手机号、密码）'
    return
  }
  errorMsg.value = ''
  loading.value = true
  try {
    await register({
      username: username.value.trim(),
      password: password.value.trim(),
      name: name.value.trim(),
      phone: phone.value.trim(),
      gender: gender.value,
      age: age.value,
      allergyHistory: allergyHistory.value.trim() || '无',
      pastHistory: pastHistory.value.trim() || '无',
      currentMedication: currentMedication.value.trim() || '无',
    })
    router.push('/login')
  } catch (error: any) {
    errorMsg.value = error.message || '注册失败'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page { display: grid; place-items: center; min-height: 100vh; background: var(--bg); }
.login-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 40px 36px; width: 100%; max-width: 480px; box-shadow: var(--shadow-sm); }
@media (max-width: 640px) { .login-card { padding: 28px 20px; border-radius: var(--radius); } }
@media (max-width: 400px) { .login-card { padding: 24px 16px; } }
.logo { display: flex; align-items: center; justify-content: center; gap: 10px; font-size: 20px; font-weight: 700; color: var(--fg); margin-bottom: 32px; }
.logo svg { width: 28px; height: 28px; color: var(--accent); }
.login-card h1 { font-size: 22px; font-weight: 700; text-align: center; margin-bottom: 6px; }
.login-card .sub { text-align: center; color: var(--muted); font-size: 14px; margin-bottom: 28px; }
.login-footer { text-align: center; margin-top: 20px; font-size: 13px; color: var(--muted); }
.login-footer a { color: var(--accent); }
</style>
