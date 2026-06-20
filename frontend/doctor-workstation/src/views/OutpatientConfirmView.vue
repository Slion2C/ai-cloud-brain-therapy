<template>
  <div>
    <div class="content-header fade-in">
      <h2>门诊确认</h2>
      <p>确认本次门诊已完成，患者状态将更新为已完成。</p>
    </div>

    <div v-if="errorMsg" class="alert alert-danger mb-md" role="alert">
      <span>!</span><span>{{ errorMsg }}</span>
    </div>

    <div v-if="loading" class="section-card state-card">
      <div class="spinner"></div>
      <span>正在加载待确认患者...</span>
    </div>

    <div v-else-if="confirmablePatients.length === 0" class="section-card empty-card">
      <h3>暂无待确认门诊患者</h3>
      <p>门诊确认只显示已开始问诊、状态为“就诊中”的患者。</p>
      <router-link to="/patient-list" class="btn btn-primary">返回患者列表</router-link>
    </div>

    <template v-else>
      <div class="section-card mb-md">
        <div class="patient-select-bar">
          <label for="patient-select" class="select-label">选择患者：</label>
          <select id="patient-select" class="form-control patient-select" v-model="selectedRegistrationId" @change="onPatientChange">
            <option v-for="p in confirmablePatients" :key="p.registrationId" :value="String(p.registrationId)">
              {{ p.queueNo || '-' }} {{ p.patientName }}（{{ p.gender || '-' }} · {{ p.age || '-' }} 岁 · {{ shortComplaint(p.chiefComplaint) }}）
            </option>
          </select>
        </div>
      </div>

      <div v-if="currentPatient" class="grid-2 mb-md">
        <div class="section-card">
          <div class="section-title">患者信息</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">姓名</span><span class="detail-value">{{ currentPatient.patientName }}</span></div>
            <div class="detail-row"><span class="detail-label">性别/年龄</span><span class="detail-value">{{ currentPatient.gender || '-' }} · {{ currentPatient.age || '-' }} 岁</span></div>
            <div class="detail-row"><span class="detail-label">排队号</span><span class="detail-value">{{ currentPatient.queueNo || '-' }}</span></div>
            <div class="detail-row no-border"><span class="detail-label">主诉</span><span class="detail-value">{{ currentPatient.chiefComplaint || '-' }}</span></div>
          </div>
        </div>

        <div class="section-card">
          <div class="section-title">就诊摘要</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">风险等级</span><span class="detail-value">{{ currentPatient.riskLevel || '未评估' }}</span></div>
            <div class="detail-row"><span class="detail-label">当前状态</span><span class="detail-value"><span class="badge badge-warning">{{ currentPatient.statusLabel || currentPatient.status }}</span></span></div>
            <div class="detail-row no-border"><span class="detail-label">说明</span><span class="detail-value">确认后本次挂号将标记为已完成。</span></div>
          </div>
        </div>
      </div>

      <div v-if="currentPatient" class="confirm-bar">
        <div class="confirm-info">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><circle cx="10" cy="10" r="7"/><path d="M7 10l2 2 4-4"/></svg>
          <span>确认后患者会从门诊确认列表移除，并在患者列表显示为已完成。</span>
        </div>
        <div class="confirm-actions">
          <router-link :to="`/patient-detail?registrationId=${currentPatient.registrationId}`" class="btn btn-secondary">患者详情</router-link>
          <router-link to="/patient-list" class="btn btn-secondary">返回患者列表</router-link>
          <button class="btn btn-primary" @click="confirmVisit" :disabled="submitting">
            <span v-if="submitting" class="spinner spinner-sm"></span>
            {{ submitting ? '确认中...' : '确认完成门诊' }}
          </button>
        </div>
      </div>
    </template>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { completeDoctorVisit, fetchDoctorPatientQueue, saveCurrentPatientContext } from '@/api/client'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const submitting = ref(false)
const errorMsg = ref('')
const patients = ref([])
const selectedRegistrationId = ref('')
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

const confirmablePatients = computed(() => patients.value.filter(patient => patient.status === 'IN_PROGRESS'))
const currentPatient = computed(() => confirmablePatients.value.find(patient => String(patient.registrationId) === String(selectedRegistrationId.value)))

onMounted(loadPatients)

async function loadPatients() {
  loading.value = true
  errorMsg.value = ''
  try {
    patients.value = await fetchDoctorPatientQueue()
    const preferred = route.query.registrationId
    const matched = confirmablePatients.value.find(patient => String(patient.registrationId) === String(preferred))
    selectedRegistrationId.value = String((matched || confirmablePatients.value[0])?.registrationId || '')
    rememberCurrentPatient()
  } catch (error) {
    errorMsg.value = error.message || '门诊确认列表加载失败'
    patients.value = []
  } finally {
    loading.value = false
  }
}

function onPatientChange() {
  rememberCurrentPatient()
}

function rememberCurrentPatient() {
  if (!currentPatient.value) return
  saveCurrentPatientContext({
    registrationId: currentPatient.value.registrationId,
    patientId: currentPatient.value.patientId,
    patientName: currentPatient.value.patientName,
    registrationNo: currentPatient.value.registrationNo,
  })
}

function shortComplaint(value) {
  if (!value) return '暂无主诉'
  return value.length > 14 ? `${value.slice(0, 14)}...` : value
}

function showToast(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

async function confirmVisit() {
  if (!currentPatient.value || submitting.value) return
  submitting.value = true
  errorMsg.value = ''
  try {
    await completeDoctorVisit(currentPatient.value.registrationId)
    showToast('门诊已确认完成，患者状态已更新', 'success')
    await loadPatients()
    if (!currentPatient.value) {
      router.push('/patient-list')
    }
  } catch (error) {
    errorMsg.value = error.message || '门诊确认失败'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.state-card { padding: 24px; display: flex; align-items: center; gap: 12px; }
.empty-card { padding: 32px; text-align: center; }
.empty-card p { color: var(--muted); margin: 8px 0 16px; }
.patient-select-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.select-label { font: 500 13px/1 var(--font-body); color: var(--fg); white-space: nowrap; }
.patient-select { flex: 1; padding: 8px 12px; font-size: 13px; }
.mb-md { margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.detail-row { display: flex; padding: 8px 0; border-bottom: 1px solid var(--border); }
.detail-row.no-border { border-bottom: 0; }
.detail-label { width: 80px; font: 400 12px/1.4 var(--font-body); color: var(--muted); flex-shrink: 0; }
.detail-value { font: 400 13px/1.4 var(--font-body); color: var(--fg); }
.confirm-bar { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px 20px; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
.confirm-info { display: flex; align-items: center; gap: 8px; font: 400 13px/1.4 var(--font-body); color: var(--muted); }
.confirm-actions { display: flex; gap: 8px; flex-wrap: wrap; }
</style>
