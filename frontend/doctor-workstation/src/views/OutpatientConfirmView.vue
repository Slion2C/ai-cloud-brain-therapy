<template>
  <div>
    <div class="content-header fade-in">
      <h2>门诊确认</h2>
      <p>确认就诊完成，总结诊疗</p>
    </div>

    <!-- Patient selector -->
    <div class="section-card mb-md">
      <div class="patient-select-bar">
        <label for="patient-select" class="select-label">选择患者：</label>
        <select id="patient-select" class="form-control patient-select" v-model="selectedRegistrationId" @change="onPatientChange">
          <option v-for="p in activePatients" :key="p.registrationId" :value="p.registrationId">
            {{ p.queueNo }} {{ p.patientName }} ({{ p.gender }} &middot; {{ p.age }}岁) &mdash; {{ p.chiefComplaint.slice(0, 12) }}&hellip;
          </option>
        </select>
      </div>
    </div>

    <template v-if="currentPatient">
      <!-- Visit summary -->
      <div class="grid-2 mb-md">
        <div class="section-card">
          <div class="section-title">患者信息</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">姓名</span><span class="detail-value">{{ currentPatient.patientName }}</span></div>
            <div class="detail-row"><span class="detail-label">性别/年龄</span><span class="detail-value">{{ currentPatient.gender }} &middot; {{ currentPatient.age }} 岁</span></div>
            <div class="detail-row"><span class="detail-label">主诉</span><span class="detail-value">{{ currentPatient.chiefComplaint }}</span></div>
          </div>
        </div>
        <div class="section-card">
          <div class="section-title">就诊摘要</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">诊断</span><span v-if="diagnosisLoadError" class="detail-value text-danger">诊断加载失败，请返回工作台重试</span><span v-else class="detail-value">{{ diagnosis }}</span></div>
            <div class="detail-row"><span class="detail-label">已开检查</span><span class="detail-value">{{ examOrders.length }} 项</span></div>
            <div class="detail-row"><span class="detail-label">已开检验</span><span class="detail-value">{{ labOrders.length }} 项</span></div>
            <div class="detail-row no-border"><span class="detail-label">就诊状态</span><span class="detail-value"><span class="badge badge-warning">{{ statusText }}</span></span></div>
          </div>
        </div>
      </div>

      <!-- Orders placed this visit -->
      <div class="section-card mb-md">
        <div class="section-title">本次开单记录</div>
        <div class="section-body card-list-body">
          <div v-for="o in patientOrders" :key="o.id" class="order-row" :class="{'no-border': o === patientOrders[patientOrders.length-1]}">
            <div class="order-row-header">
              <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '检查' }}</span>
              <strong>{{ o.category }}</strong>
              <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'" style="margin-left:auto;">
                {{ o.statusText }}
              </span>
            </div>
            <div class="order-row-date">{{ o.createdAt }}</div>
          </div>
          <div v-if="patientOrders.length === 0" class="empty-hint">本次就诊尚未开单</div>
        </div>
      </div>

      <!-- Confirm action -->
      <div class="confirm-bar">
        <div class="confirm-info">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><circle cx="10" cy="10" r="7"/><path d="M7 10l2 2 4-4"/></svg>
          <span>确认后患者状态将标记为"已完成"</span>
        </div>
        <div class="confirm-actions">
          <button class="btn btn-secondary" @click="$router.push('/workbench')">返回工作台</button>
          <button class="btn btn-primary" @click="confirmVisit" :disabled="confirmed || isAlreadyCompleted">
            <span v-if="confirmed || isAlreadyCompleted">&check; 已完成</span>
            <span v-else>确认完成就诊</span>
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
import { ref, computed, onMounted } from 'vue'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { createCopilotSession, fetchCurrentConsultation } from '@/api/client'

const { fetchDoctorPatientQueue, completeDoctorVisit } = useDoctorPatient()
const { fetchDoctorExamOrders, fetchDoctorLabOrders } = useDoctorOrder()

const activePatients = ref([])
const selectedRegistrationId = ref(null)
const confirmed = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

const examOrders = ref([])
const labOrders = ref([])
const consultation = ref(null)
const copilotSession = ref(null)
const diagnosisLoadError = ref(false)

onMounted(async () => {
  try {
    const queue = await fetchDoctorPatientQueue()
    if (queue && queue.length > 0) {
      activePatients.value = queue
      selectedRegistrationId.value = queue[0].registrationId
      await loadOrders(queue[0])
    }
  } catch (err) {
    console.error('Failed to load patient queue:', err)
  }
})

const currentPatient = computed(() => {
  if (!selectedRegistrationId.value) return null
  return activePatients.value.find(p => p.registrationId === selectedRegistrationId.value) || null
})

const statusText = computed(() => {
  if (!currentPatient.value) return ''
  return currentPatient.value.statusText || currentPatient.value.status || ''
})
const isAlreadyCompleted = computed(() => currentPatient.value?.status === 'COMPLETED')

const patientOrders = computed(() => {
  const combined = []
  examOrders.value.forEach(o => {
    combined.push({
      id: o.orderId,
      type: 'imaging',
      category: o.itemName,
      status: o.status === 'COMPLETED' ? 'completed' : 'pending',
      statusText: o.statusText || (o.status === 'COMPLETED' ? '已完成' : '待结果'),
      createdAt: o.createdAt || '',
    })
  })
  labOrders.value.forEach(o => {
    combined.push({
      id: o.orderId,
      type: 'lab',
      category: o.itemName,
      status: o.status === 'COMPLETED' ? 'completed' : 'pending',
      statusText: o.statusText || (o.status === 'COMPLETED' ? '已完成' : '待结果'),
      createdAt: o.createdAt || '',
    })
  })
  return combined
})

const diagnosis = computed(() => consultation.value?.initialDiagnosis || consultation.value?.diagnosis || '—')

async function loadOrders(patient) {
  if (!patient) return
  try {
    diagnosisLoadError.value = false
    const [examResult, labResult, consultationResult] = await Promise.all([
      fetchDoctorExamOrders({ patientId: patient.patientId, registrationId: patient.registrationId }),
      fetchDoctorLabOrders({ patientId: patient.patientId, registrationId: patient.registrationId }),
      fetchCurrentConsultation(patient.registrationId),
    ])
    examOrders.value = examResult || []
    labOrders.value = labResult || []
    consultation.value = consultationResult || null
    copilotSession.value = await createCopilotSession({ registrationId: patient.registrationId, patientId: patient.patientId }).catch(() => null)
  } catch (err) {
    console.error('Failed to load orders:', err)
    examOrders.value = []
    labOrders.value = []
    consultation.value = null
    copilotSession.value = null
    diagnosisLoadError.value = true
  }
}

async function onPatientChange() {
  confirmed.value = false
  const patient = currentPatient.value
  if (patient) {
    await loadOrders(patient)
  }
}

function showToast(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

async function confirmVisit() {
  if (confirmed.value || isAlreadyCompleted.value || !selectedRegistrationId.value || diagnosisLoadError.value) return
  try {
    await completeDoctorVisit({
      registrationId: selectedRegistrationId.value,
      copilotSessionId: copilotSession.value?.id,
      confirmedDraftId: copilotSession.value?.draft?.status === 'CONFIRMED' ? copilotSession.value.draft.id : undefined,
      highRiskAlertIds: copilotSession.value?.alerts.filter(alert => alert.severity === 'CRITICAL' && alert.acknowledged).map(alert => alert.id),
    })
    confirmed.value = true
    showToast('就诊已完成！患者状态已更新', 'success')
  } catch (err) {
    console.error('Failed to complete visit:', err)
    showToast('操作失败：' + (err.message || '请重试'), 'error')
  }
}
</script>

<style scoped>
.patient-select-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.select-label { font: 500 13px/1 var(--font-body); color: var(--fg); white-space: nowrap; }
.patient-select { flex: 1; padding: 8px 12px; font-size: 13px; }
.mb-md { margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.detail-row { display: flex; padding: 8px 0; border-bottom: 1px solid var(--border); }
.detail-row.no-border { border-bottom: 0; }
.detail-label { width: 80px; font: 400 12px/1.4 var(--font-body); color: var(--muted); flex-shrink: 0; }
.detail-value { font: 400 13px/1.4 var(--font-body); color: var(--fg); }
.text-danger { color: var(--danger); }
.card-list-body { padding: 0 20px; }
.order-row { padding: 10px 0; border-bottom: 1px solid var(--border); }
.order-row.no-border { border-bottom: 0; }
.order-row-header { display: flex; align-items: center; gap: 8px; font-size: 13px; }
.order-row-date { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 4px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 16px 0; text-align: center; }
.confirm-bar { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px 20px; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
.confirm-info { display: flex; align-items: center; gap: 8px; font: 400 13px/1 var(--font-body); color: var(--muted); }
.confirm-actions { display: flex; gap: 8px; }
</style>
