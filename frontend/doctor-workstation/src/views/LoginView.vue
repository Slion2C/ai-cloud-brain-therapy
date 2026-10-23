<template>
  <div class="login-page">
    <div class="login-container">
      <div class="login-split">

        <!-- Left: Doctor Brand -->
        <div class="brand-side">
          <div class="brand-bg"></div>
          <div class="brand-content">
            <div class="brand-logo">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
                <circle cx="12" cy="12" r="10"/>
                <path d="M12 8v8M8 12h8"/>
              </svg>
              <span>智慧云脑 · 医生工作站</span>
            </div>

            <span class="brand-kicker">临床协作工作台</span>

            <h1 class="brand-title">AI 辅助，<br/>精准诊疗</h1>
            <p class="brand-desc">智能诊断 · 病历生成 · 处方审核一站完成</p>

            <div class="brand-features" aria-label="医生端能力">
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
              <div class="workspace-context">
                <span class="context-mark" aria-hidden="true">{{ workspaceContext.mark }}</span>
                <span>{{ workspaceContext.label }}</span>
              </div>
              <h2>{{ workspaceContext.title }}</h2>
              <p>{{ workspaceContext.subtitle }}</p>
            </div>

            <div v-if="errorMsg" class="error-msg" role="alert">⚠ {{ errorMsg }}</div>

            <div class="login-form">
              <div class="form-field">
                <label for="doctor-username">工号 / 用户名</label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>
                  </svg>
                  <input
                    id="doctor-username"
                    v-model="username"
                    type="text"
                    class="form-input"
                    placeholder="请输入工号"
                    autocomplete="username"
                    @keydown.enter="handleLogin"
                  />
                </div>
              </div>

              <div class="form-field">
                <label for="doctor-password">密码</label>
                <div class="input-wrapper">
                  <svg class="input-icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
                    <rect x="3" y="8" width="14" height="10" rx="2"/><path d="M6 8V5a4 4 0 0 1 8 0v3"/>
                  </svg>
                  <input
                    id="doctor-password"
                    v-model="password"
                    :type="showPwd ? 'text' : 'password'"
                    class="form-input"
                    placeholder="请输入密码"
                    autocomplete="current-password"
                    @keydown.enter="handleLogin"
                  />
                  <button type="button" class="pwd-toggle" :aria-label="showPwd ? '隐藏密码' : '显示密码'" @click="showPwd = !showPwd">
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
                  <span>记住登录</span>
                </label>
              </div>

              <button type="button" class="login-btn" :disabled="loggingIn" :aria-busy="loggingIn" @click="handleLogin">
                <span v-if="loggingIn" class="spinner"></span>
                <span v-else class="btn-shine"></span>
                {{ loggingIn ? '登录中...' : '登 录' }}
              </button>
            </div>

            <p class="demo-hint">演示账号：doctor001 / 密码：123456</p>
            <p class="student-entry">参加实训的学生？<router-link to="/student-register">用邀请码注册</router-link></p>
          </div>
        </div>

      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useDoctorAuth } from '@/composables/useDoctorAuth'
import { setRole } from '@/composables/useRole'
import { resolveLoginRedirect } from '@/router/roleRouting'

const REMEMBER_KEY = 'doctor_login_remember'

const { doctorLogin, saveDoctorSession } = useDoctorAuth()

const router = useRouter()
const route = useRoute()
const username = ref('')
const password = ref('')
const remember = ref(true)
const showPwd = ref(false)
const loggingIn = ref(false)
const errorMsg = ref('')

const WORKSPACE_CONTEXTS = {
  general: {
    mark: '医',
    label: '医生端通用入口',
    title: '医生工作台登录',
    subtitle: '登录后将根据账号角色进入对应的医生工作台',
  },
  exam: {
    mark: '检',
    label: '检查工作台',
    title: '检查工作台登录',
    subtitle: '登录后处理影像检查申请、结果录入与复核任务',
  },
  lab: {
    mark: '验',
    label: '检验工作台',
    title: '检验工作台登录',
    subtitle: '登录后处理检验申请、样本结果与危急值任务',
  },
  pharmacy: {
    mark: '药',
    label: '药房工作台',
    title: '药房工作台登录',
    subtitle: '登录后处理处方调配、退药和库存任务',
  },
}

const workspaceContext = computed(() => {
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  if (redirect.includes('/exam-workbench')) return WORKSPACE_CONTEXTS.exam
  if (redirect.includes('/lab-workbench')) return WORKSPACE_CONTEXTS.lab
  if (redirect.includes('/pharmacy-workbench')) return WORKSPACE_CONTEXTS.pharmacy
  return WORKSPACE_CONTEXTS.general
})

const features = [
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="10" r="8"/><path d="M10 6v8M6 10h8"/></svg>',
    title: 'AI 辅助诊断',
    desc: '智能分析患者症状与病史',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M4 4h16v16H4z"/><path d="M8 4v16M16 4v16M4 8h16M4 16h16"/></svg>',
    title: '智能病历生成',
    desc: '一键生成规范结构化病历',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/></svg>',
    title: 'AI 处方审核',
    desc: '实时风险预警与合理用药建议',
  },
  {
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14M8 4v12M3 12h14"/></svg>',
    title: '检查检验管理',
    desc: '开单、结果追踪一站完成',
  },
]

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
    if (remember.value) {
      localStorage.setItem(REMEMBER_KEY, JSON.stringify({ username: username.value, password: password.value }))
    } else {
      localStorage.removeItem(REMEMBER_KEY)
    }
    const requestedRedirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    const redirect = resolveLoginRedirect(result.doctor.roleId, requestedRedirect)
    router.push(redirect)
  } catch (error) {
    errorMsg.value = error.message || '登录失败'
  } finally {
    loggingIn.value = false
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
  min-height: 100dvh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg);
  padding: clamp(12px, 3vw, 28px);
  box-sizing: border-box;
}

.login-container { width: 100%; max-width: 1080px; min-width: 0; }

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
  background: linear-gradient(135deg, oklch(56% 0.14 150) 0%, oklch(48% 0.13 152) 55%, oklch(40% 0.11 155) 100%);
  z-index: 0;
}

.brand-bg::before {
  content: '';
  position: absolute;
  inset: 0;
  background: radial-gradient(ellipse at 20% 30%, oklch(80% 0.12 140 / 0.22) 0%, transparent 60%),
              radial-gradient(ellipse at 80% 70%, oklch(90% 0.06 150 / 0.12) 0%, transparent 50%);
}

.brand-content { position: relative; z-index: 1; color: #fff; width: 100%; max-width: 440px; }

.brand-logo {
  display: flex; align-items: center; gap: 10px;
  font-size: 18px; font-weight: 700; margin-bottom: 44px; opacity: 0.95;
}
.brand-logo svg { width: 28px; height: 28px; opacity: 0.9; }

.brand-kicker {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 14px;
  color: rgba(255,255,255,0.72);
  font-size: 11px;
  letter-spacing: 0.14em;
  text-transform: uppercase;
}
.brand-kicker::before { content: ''; width: 20px; height: 1px; background: rgba(255,255,255,0.55); }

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
.feature-icon :deep(svg) {
  display: block;
  width: 18px;
  height: 18px;
  flex: 0 0 auto;
}
.feature-title { font-size: 14px; font-weight: 600; margin-bottom: 2px; }
.feature-desc { font-size: 12px; opacity: 0.65; }

/* ═══ Form Side ═══ */

.form-side {
  display: flex; align-items: center; justify-content: center;
  min-width: 0;
  padding: clamp(28px, 5vw, 48px) clamp(22px, 4vw, 44px); background: var(--surface);
}

.form-card { width: 100%; max-width: 390px; min-width: 0; }

.form-header { text-align: center; margin-bottom: 30px; }
.workspace-context {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 10px 5px 6px;
  margin-bottom: 14px;
  border: 1px solid var(--border);
  border-radius: 999px;
  color: var(--accent);
  background: var(--accent-light);
  font-size: 12px;
  font-weight: 600;
}
.context-mark {
  display: grid;
  place-items: center;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  color: #fff;
  background: var(--accent);
  font-size: 11px;
}
.form-header h2 { font-size: 24px; font-weight: 700; color: var(--fg); margin-bottom: 6px; }
.form-header p { font-size: 13px; line-height: 1.6; color: var(--muted); max-width: 320px; margin: 0 auto; }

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
.pwd-toggle:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; border-radius: 6px; }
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
  background: linear-gradient(135deg, oklch(55% 0.14 150) 0%, oklch(49% 0.13 152) 100%);
  color: #fff; font-size: 15px; font-weight: 600; cursor: pointer;
  overflow: hidden;
  display: flex; align-items: center; justify-content: center; gap: 8px;
  transition: transform 0.15s, box-shadow 0.2s;
}

.login-btn:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 6px 20px oklch(52% 0.135 150 / 0.3);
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
.student-entry { text-align: center; margin-top: 8px; font-size: 13px; color: var(--muted); }
.student-entry a { color: var(--accent); font-weight: 600; }

/* ═══ Responsive ═══ */

@media (max-width: 860px) {
  .login-page { align-items: flex-start; }
  .login-split { grid-template-columns: 1fr; min-height: auto; }
  .brand-side { padding: 32px 28px 30px; min-height: 0; }
  .brand-logo { margin-bottom: 22px; }
  .brand-title { font-size: 26px; }
  .brand-desc { margin-bottom: 24px; }
  .brand-features { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
  .form-side { padding: 36px 28px 42px; }
}

@media (max-width: 480px) {
  .login-page { padding: 0; }
  .login-split { border-radius: 0; box-shadow: none; }
  .brand-side { padding: 22px 18px 24px; }
  .brand-logo { font-size: 15px; gap: 8px; }
  .brand-logo svg { width: 25px; height: 25px; }
  .brand-kicker { margin-bottom: 10px; font-size: 10px; }
  .brand-title { font-size: 23px; margin-bottom: 8px; }
  .brand-desc { font-size: 12px; margin-bottom: 20px; }
  .brand-features { gap: 10px; }
  .feature-item { gap: 8px; min-width: 0; }
  .feature-icon { width: 31px; height: 31px; border-radius: 8px; }
  .feature-icon :deep(svg) { width: 16px; height: 16px; }
  .feature-title { font-size: 12px; white-space: nowrap; }
  .feature-desc { font-size: 10px; line-height: 1.35; }
  .form-side { padding: 28px 18px 32px; }
  .form-header { margin-bottom: 24px; }
  .form-header h2 { font-size: 21px; }
  .form-header p { font-size: 12px; }
  .login-form { gap: 17px; }
  .form-input { height: 46px; }
  .login-btn { height: 48px; }
  .demo-hint { margin-top: 16px; }
}

@media (max-width: 360px) {
  .brand-features { grid-template-columns: 1fr; }
  .brand-title { font-size: 21px; }
  .form-side { padding-left: 15px; padding-right: 15px; }
}

@media (prefers-reduced-motion: reduce) {
  .feature-item { animation: none; opacity: 1; }
}
</style>
