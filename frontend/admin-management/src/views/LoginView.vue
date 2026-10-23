<template>
  <div class="login-page">
    <div class="login-container">
      <div class="login-split">

        <!-- Left: Admin Brand -->
        <div class="brand-side">
          <div class="brand-bg"></div>
          <div class="brand-content">
            <div class="brand-logo">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <rect x="3" y="3" width="18" height="18" rx="3"/>
                <path d="M3 9h18M9 3v18"/>
              </svg>
              <span>智慧云脑 · 管理端</span>
            </div>

            <h1 class="brand-title">全局管控，<br/>洞察有方</h1>
            <p class="brand-desc">用户管理 · 数据洞察 · 系统配置一站式管理</p>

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
              <h2>管理员登录</h2>
              <p>管理员账号登录后进入管理后台</p>
            </div>

            <div v-if="errorMsg" class="error-msg">⚠ {{ errorMsg }}</div>

            <div class="login-form">
              <div class="form-field">
                <label>管理员账号</label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>
                  </svg>
                  <input
                    v-model="username"
                    type="text"
                    class="form-input"
                    placeholder="请输入管理员账号"
                    @keydown.enter="handleLogin"
                  />
                </div>
              </div>

              <div class="form-field">
                <label>密码</label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <rect x="3" y="8" width="14" height="10" rx="2"/><path d="M6 8V5a4 4 0 0 1 8 0v3"/>
                  </svg>
                  <input
                    v-model="password"
                    :type="showPwd ? 'text' : 'password'"
                    class="form-input"
                    placeholder="请输入密码"
                    @keydown.enter="handleLogin"
                  />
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

              <div class="form-options">
                <label class="remember-me">
                  <input type="checkbox" v-model="remember" />
                  <span>记住账号</span>
                </label>
              </div>

              <button type="button" class="login-btn" :disabled="loggingIn" @click="handleLogin">
                <span v-if="loggingIn" class="spinner"></span>
                <span v-else class="btn-shine"></span>
                {{ loggingIn ? '登录中...' : '登 录' }}
              </button>
            </div>

            <p class="demo-hint">请使用已配置的管理员账号登录，登录后的功能由账号角色决定。</p>
          </div>
        </div>

      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { post, saveAdminSession } from '@/api/client'
import { resolveAdminRedirect } from '@/auth/access'
import { ElMessage } from 'element-plus'

const REMEMBER_KEY = 'admin_login_remember'

const router = useRouter()
const route = useRoute()
const username = ref('')
const password = ref('')
const remember = ref(false)
const showPwd = ref(false)
const loggingIn = ref(false)
const errorMsg = ref('')

const features = [
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/></svg>',
    title: '用户与医生管理',
    desc: '统一账号管理与权限分配',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg>',
    title: '数据洞察',
    desc: '门诊量、处方风险实时可视化',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="10" r="7"/><path d="M10 7v4"/><path d="M10 14v.5"/></svg>',
    title: 'AI 日志审计',
    desc: '全量 AI 调用记录与溯源',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="10" r="3"/><path d="M10 1v3M10 16v3M1 10h3M16 10h3"/></svg>',
    title: '系统配置',
    desc: '科室、排班、药品灵活配置',
  },
]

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
    if (res.code !== 200) {
      const message = res.code === 0
        ? '登录服务暂不可用，请检查后端网关是否已启动'
        : (res.message || '用户名或密码错误')
      errorMsg.value = message
      ElMessage.error(message)
      return
    }
    saveAdminSession(res)
    if (remember.value) {
      localStorage.setItem(REMEMBER_KEY, JSON.stringify({ username: username.value }))
    } else {
      localStorage.removeItem(REMEMBER_KEY)
    }
    ElMessage.success('登录成功')
    router.push(resolveAdminRedirect(route.query.redirect))
  } catch (err: any) {
    const message = err?.code === 403
      ? (err.message || '管理员账号不可用')
      : err?.code >= 500
        ? '登录服务暂不可用，请稍后重试'
        : (err?.message || '用户名或密码错误')
    errorMsg.value = message
    ElMessage.error(message)
  } finally {
    loggingIn.value = false
  }
}

onMounted(() => {
  const saved = localStorage.getItem(REMEMBER_KEY)
  if (saved) {
    try {
      const { username: u } = JSON.parse(saved)
      username.value = u || ''
      localStorage.setItem(REMEMBER_KEY, JSON.stringify({ username: username.value }))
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

.login-container { width: 100%; max-width: 1060px; }

.login-split {
  display: grid;
  grid-template-columns: 1fr 1fr;
  border-radius: var(--radius-xl);
  overflow: hidden;
  min-height: 640px;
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
  font-size: 18px; font-weight: 700; margin-bottom: 44px; opacity: 0.95;
}
.brand-logo svg { width: 28px; height: 28px; opacity: 0.9; }

.brand-title {
  font-size: 32px; font-weight: 600; line-height: 1.35;
  margin-bottom: 12px; letter-spacing: 0.02em;
}

.brand-desc {
  font-size: 14px; opacity: 0.7; line-height: 1.6; margin-bottom: 40px;
}

.brand-features { display: flex; flex-direction: column; gap: 18px; }

.feature-item {
  display: flex; align-items: flex-start; gap: 14px;
  opacity: 0; animation: fadeInUp 0.5s var(--ease-out) forwards;
}
@keyframes fadeInUp {
  from { opacity: 0; transform: translateY(12px); }
  to   { opacity: 1; transform: translateY(0); }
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

.form-card { width: 100%; max-width: 380px; }

.form-header { text-align: center; margin-bottom: 28px; }
.form-header h2 { font-size: 24px; font-weight: 700; color: var(--fg); margin-bottom: 6px; }
.form-header p { font-size: 14px; color: var(--muted); }

.login-form { display: flex; flex-direction: column; gap: 20px; }

.form-field label {
  display: block; font-size: 13px; font-weight: 500;
  color: var(--fg); margin-bottom: 6px;
}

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

.pwd-toggle {
  position: absolute; right: 8px; top: 50%; transform: translateY(-50%);
  background: none; border: none; cursor: pointer;
  color: var(--muted); padding: 6px; display: flex;
}
.pwd-toggle:hover { color: var(--fg); }

.form-options { display: flex; align-items: center; justify-content: flex-end; }

.remember-me {
  display: flex; align-items: center; gap: 8px;
  font-size: 13px; color: var(--muted); cursor: pointer;
}
.remember-me input[type="checkbox"] {
  width: 15px; height: 15px; accent-color: var(--accent);
}

/* ═══ Login Button ═══ */

.login-btn {
  position: relative; width: 100%; height: 46px;
  border: none; border-radius: var(--radius);
  background: linear-gradient(135deg, oklch(50% 0.13 160) 0%, oklch(45% 0.11 170) 100%);
  color: #fff; font-size: 15px; font-weight: 600; cursor: pointer;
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
  width: 18px; height: 18px;
  border: 2px solid rgba(255,255,255,0.3); border-top-color: #fff;
  border-radius: 50%; animation: spin 0.7s linear infinite;
}
@keyframes spin { to { transform: rotate(360deg); } }

/* ═══ Footer ═══ */

.error-msg {
  background: var(--danger-soft); color: var(--danger);
  padding: 10px 14px; border-radius: var(--radius); font-size: 13px;
  margin-bottom: 20px;
}

.demo-hint {
  text-align: center; margin-top: 20px;
  font-size: 12px; color: var(--muted); opacity: 0.6;
}

/* ═══ Responsive ═══ */

@media (max-width: 860px) {
  .login-split { grid-template-columns: 1fr; min-height: auto; }
  .brand-side { padding: 32px 28px; min-height: 260px; }
  .brand-logo { margin-bottom: 28px; }
  .brand-title { font-size: 26px; }
  .brand-desc { margin-bottom: 28px; }
  .brand-features { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
  .form-side { padding: 32px 24px; }
}

@media (max-width: 480px) {
  .login-page { padding: 12px; }
  .brand-side { padding: 24px 20px; min-height: 220px; }
  .brand-title { font-size: 22px; }
  .brand-features { grid-template-columns: 1fr; }
  .form-side { padding: 24px 16px; }
}
</style>
