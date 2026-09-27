<template>
  <section class="section">
    <div class="container portal-stack">
      <div class="page-head profile-head">
        <div>
          <h1 class="h1">个人资料</h1>
          <p class="lead">维护就诊时使用的基本信息和健康资料。</p>
        </div>
        <span v-if="patient?.updatedAt" class="updated-at">最近更新：{{ formatDate(patient.updatedAt) }}</span>
      </div>

      <div v-if="loading" class="portal-card portal-empty" role="status">正在加载个人资料...</div>
      <div v-else-if="error" class="portal-error" role="alert">
        个人资料加载失败
        <button class="btn btn-secondary" type="button" @click="load">重试</button>
      </div>

      <template v-else-if="patient">
        <div v-if="savedMessage" class="portal-success" role="status">{{ savedMessage }}</div>
        <div v-if="saveError" class="portal-error" role="alert">{{ saveError }}</div>

        <article class="portal-card account-card">
          <div class="portal-row">
            <div class="portal-avatar" aria-hidden="true">{{ patient.name?.[0] || '我' }}</div>
            <div>
              <h2>{{ patient.name || '未填写姓名' }}</h2>
              <p class="portal-muted">患者账号 · {{ patient.username }}</p>
            </div>
          </div>
          <div class="account-meta">
            <span>账号仅用于登录，不能在资料页修改</span>
            <span>资料保存后会同步到后续就诊记录</span>
          </div>
        </article>

        <form class="portal-card profile-form" novalidate @submit.prevent="save">
          <div class="card-heading">
            <div>
              <h2>基本信息</h2>
              <p class="portal-muted">带 <strong class="required-mark">*</strong> 的字段为必填项。</p>
            </div>
          </div>
          <div class="form-grid">
            <label class="field">
              <span>姓名 <strong class="required-mark">*</strong></span>
              <input v-model.trim="form.name" type="text" maxlength="32" autocomplete="name" required placeholder="请输入真实姓名" />
              <small>用于报告、预约和就诊记录展示。</small>
            </label>
            <label class="field">
              <span>手机号 <strong class="required-mark">*</strong></span>
              <input v-model.trim="form.phone" type="tel" inputmode="numeric" maxlength="11" autocomplete="tel" required placeholder="请输入 11 位手机号" />
              <small>用于账号联系和就诊提醒。</small>
            </label>
            <label class="field">
              <span>年龄 <em>选填</em></span>
              <input v-model.number="form.age" type="number" min="0" max="120" inputmode="numeric" placeholder="例如 35" />
            </label>
            <label class="field">
              <span>性别 <em>选填</em></span>
              <select v-model="form.gender">
                <option value="">未提供</option>
                <option value="男">男</option>
                <option value="女">女</option>
                <option value="未知">不便说明</option>
              </select>
            </label>
          </div>

          <div class="card-heading health-heading">
            <div>
              <h2>健康资料</h2>
              <p class="portal-muted">以下内容均为选填；没有相关情况时可填写“无”，有变化请及时更新。</p>
            </div>
          </div>
          <div class="health-grid">
            <label class="field">
              <span>过敏史 <em>选填</em></span>
              <textarea v-model.trim="form.allergyHistory" maxlength="500" rows="3" placeholder="例如：青霉素过敏；无相关情况请填写“无”" />
            </label>
            <label class="field">
              <span>既往病史 <em>选填</em></span>
              <textarea v-model.trim="form.pastHistory" maxlength="500" rows="3" placeholder="例如：高血压、手术史；无相关情况请填写“无”" />
            </label>
            <label class="field field-wide">
              <span>当前用药 <em>选填</em></span>
              <textarea v-model.trim="form.currentMedication" maxlength="500" rows="3" placeholder="请填写药品名称、剂量和频次；没有用药请填写“无”" />
            </label>
          </div>

          <div class="form-footer">
            <p class="portal-muted">健康资料仅用于医护人员了解您的就诊情况，不替代医生问诊。</p>
            <div class="form-actions">
              <button class="btn btn-secondary" type="button" :disabled="saving" @click="resetForm">取消修改</button>
              <button class="btn btn-primary" type="submit" :disabled="saving">{{ saving ? '保存中...' : '保存资料' }}</button>
            </div>
          </div>
        </form>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useAuth } from '@/composables/useAuth'
import { useAppStore } from '@/stores/useAppStore'
import type { PatientInfo, PatientInfoUpdate } from '@/types'

const { getPatientInfo, updatePatientInfo } = useAuth()
const store = useAppStore()
const patient = ref<PatientInfo | null>(null)
const loading = ref(false)
const saving = ref(false)
const error = ref(false)
const saveError = ref('')
const savedMessage = ref('')

const form = reactive<PatientInfoUpdate>({
  name: '', phone: '', age: undefined, gender: '',
  allergyHistory: '', pastHistory: '', currentMedication: '',
})

function fillForm(value: PatientInfo) {
  form.name = value.name || ''
  form.phone = value.phone || ''
  form.age = value.age ?? undefined
  form.gender = value.gender || ''
  form.allergyHistory = value.allergyHistory || ''
  form.pastHistory = value.pastHistory || ''
  form.currentMedication = value.currentMedication || ''
}

function resetForm() {
  if (patient.value) fillForm(patient.value)
  saveError.value = ''
  savedMessage.value = ''
}

function validate(): string | null {
  if (!form.name?.trim()) return '请填写姓名。'
  if (!/^1\d{10}$/.test(form.phone?.trim() || '')) return '请填写正确的 11 位手机号。'
  if (form.age != null && (form.age < 0 || form.age > 120)) return '年龄应在 0 到 120 岁之间。'
  return null
}

async function load() {
  loading.value = true
  error.value = false
  try {
    patient.value = await getPatientInfo()
    fillForm(patient.value)
    store.setUser(patient.value)
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}

async function save() {
  saveError.value = ''
  savedMessage.value = ''
  const validationError = validate()
  if (validationError) { saveError.value = validationError; return }
  saving.value = true
  try {
    const updated = await updatePatientInfo({ ...form })
    patient.value = updated
    fillForm(updated)
    store.setUser(updated)
    savedMessage.value = '个人资料已保存。'
  } catch (cause: any) {
    saveError.value = cause?.message || '保存失败，请稍后重试。'
  } finally {
    saving.value = false
  }
}

function formatDate(value: string) {
  return new Date(value).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
}

onMounted(load)
</script>

<style scoped>
.profile-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.updated-at { color: var(--muted); font-size: 13px; white-space: nowrap; }
.account-card { display: grid; gap: 18px; }
.account-meta { display: flex; flex-wrap: wrap; gap: 8px 22px; color: var(--muted); font-size: 13px; padding-top: 14px; border-top: 1px solid var(--line); }
.account-meta span::before { content: '•'; color: var(--accent); margin-right: 7px; }
.profile-form { display: grid; gap: 28px; }
.card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.card-heading h2 { font-size: 19px; margin-bottom: 3px; }
.required-mark { color: #c2413b; font-style: normal; }
.form-grid, .health-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px 24px; }
.field { display: grid; gap: 7px; color: var(--fg); font-size: 14px; font-weight: 600; }
.field > span em { color: var(--muted); font-size: 12px; font-style: normal; font-weight: 400; margin-left: 7px; }
.field small { color: var(--muted); font-size: 12px; font-weight: 400; }
.field input, .field select, .field textarea { width: 100%; border: 1px solid var(--line-strong, #d7ded9); border-radius: 8px; background: var(--surface, #fff); color: var(--fg); padding: 10px 12px; outline: none; transition: border-color .2s, box-shadow .2s; font-weight: 400; }
.field textarea { resize: vertical; min-height: 86px; line-height: 1.55; }
.field input:focus, .field select:focus, .field textarea:focus { border-color: var(--accent); box-shadow: 0 0 0 3px color-mix(in srgb, var(--accent) 15%, transparent); }
.field-wide { grid-column: 1 / -1; }
.health-heading { padding-top: 4px; border-top: 1px solid var(--line); }
.form-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding-top: 4px; border-top: 1px solid var(--line); }
.form-footer p { font-size: 12px; }
.form-actions { display: flex; gap: 10px; flex-shrink: 0; }
.portal-success { border: 1px solid #b8dfc7; background: #effaf3; color: #21663c; border-radius: 8px; padding: 12px 14px; font-size: 14px; }
@media (max-width: 700px) {
  .profile-head { display: block; }
  .updated-at { display: block; margin-top: 8px; }
  .form-grid, .health-grid { grid-template-columns: 1fr; }
  .field-wide { grid-column: auto; }
  .form-footer { display: block; }
  .form-actions { margin-top: 16px; justify-content: flex-end; }
}
</style>
