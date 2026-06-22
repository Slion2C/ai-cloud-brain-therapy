<template>
  <div>
    <div v-if="errorMsg" class="alert alert-danger mb-md" role="alert">
      <span>!</span><span>{{ errorMsg }}</span>
    </div>

    <div v-if="loading" class="section-card state-card">
      <div class="spinner"></div>
      <span>正在加载患者详情...</span>
    </div>

    <div v-else-if="!detail" class="section-card state-card">
      <h3>未找到患者详情</h3>
      <router-link to="/patient-list" class="btn btn-primary">返回患者列表</router-link>
    </div>

    <template v-else>
      <div class="section-card">
        <div class="patient-header">
          <div class="big-avatar" aria-hidden="true">{{ patient.name?.slice(0, 1) || '患' }}</div>
          <div class="patient-header-info">
            <h2>
              {{ patient.name }}
              <span :class="['badge', riskBadgeClass(triage?.riskLevel)]">{{ triage?.riskLevel || '未评估' }}</span>
            </h2>
            <div class="meta">
              {{ patient.gender || '-' }} · {{ patient.age || '-' }} 岁 · 挂号号 {{ registration.registrationNo }}
            </div>
            <div class="meta triage-suggestion">
              <span :class="['risk-indicator', isHighRisk ? 'high' : 'normal']">
                <span class="dot"></span>
                AI 分诊建议：{{ triageDepartmentText }}
              </span>
            </div>
          </div>
          <div class="patient-header-actions">
            <router-link v-if="visitActions.canStartConsultation" :to="consultationPath" class="btn btn-primary">{{ labels.startConsultation }}</router-link>
            <router-link v-if="visitActions.canEditConsultation" :to="consultationPath" class="btn btn-primary">{{ labels.continueConsultation }}</router-link>
            <router-link :to="currentMedicalRecordPath" class="btn btn-secondary">
              {{ visitActions.currentMedicalRecordId ? labels.currentMedicalRecord : labels.medicalRecordHome }}
            </router-link>
            <router-link v-if="visitActions.canCreateExamOrder" :to="examOrderPath" class="btn btn-secondary">{{ labels.createExamOrder }}</router-link>
            <router-link v-if="visitActions.canCreateLabOrder" :to="labOrderPath" class="btn btn-secondary">{{ labels.createLabOrder }}</router-link>
            <router-link :to="examResultsPath" class="btn btn-secondary">{{ labels.examResults }}</router-link>
            <router-link :to="labResultsPath" class="btn btn-secondary">{{ labels.labResults }}</router-link>
            <router-link v-if="visitActions.canCreatePrescription" :to="prescriptionPath" class="btn btn-primary">{{ labels.createPrescription }}</router-link>
            <router-link v-if="visitActions.currentPrescriptionId" :to="currentPrescriptionPath" class="btn btn-secondary">{{ labels.currentPrescription }}</router-link>
            <router-link v-if="visitActions.canConfirmVisit" :to="outpatientConfirmPath" class="btn btn-primary">{{ labels.confirmVisit }}</router-link>
            <router-link to="/patient-list" class="btn btn-outline">{{ labels.backToList }}</router-link>
            <div v-if="actionHint" class="action-hint">{{ actionHint }}</div>
          </div>
        </div>
        <div class="section-body">
          <div class="grid-2">
            <div>
              <div v-for="info in basicInfo" :key="info.label" class="detail-row">
                <span class="detail-label">{{ info.label }}</span>
                <span class="detail-value" :class="{ 'text-danger': info.danger }">{{ info.value || '-' }}</span>
              </div>
            </div>
            <div>
              <div v-for="info in regInfo" :key="info.label" class="detail-row">
                <span class="detail-label">{{ info.label }}</span>
                <span class="detail-value">{{ info.value || '-' }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="grid-2">
        <section class="section-card">
          <div class="section-title">主诉</div>
          <div class="section-body">
            <p class="chief-complaint-text">{{ registration.symptomDescription || triage?.symptomDescription || '暂无主诉' }}</p>
            <p class="chief-complaint-detail">
              持续时间：{{ triage?.duration || '未记录' }}；
              发热：{{ triage?.fever === true ? '是' : triage?.fever === false ? '否' : '未记录' }}；
              疼痛等级：{{ triage?.painLevel ?? '未记录' }}
            </p>
          </div>
        </section>

        <section class="section-card">
          <div class="section-title">AI 分诊结果</div>
          <div class="section-body">
            <div v-for="info in triageInfo" :key="info.label" class="detail-row">
              <span class="detail-label">{{ info.label }}</span>
              <span class="detail-value">{{ info.value || '-' }}</span>
            </div>
          </div>
        </section>
      </div>

      <div class="ai-risk-card" :class="{ high: isHighRisk }" role="alert">
        <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="var(--danger)" stroke-width="1.8" class="risk-alert-icon" aria-hidden="true">
          <path d="M12 2L2 18h20L12 2z" />
          <path d="M12 10v4" />
          <path d="M12 16v.5" />
        </svg>
        <div class="ai-risk-content">
          <h3 class="risk-alert-heading">AI 风险提醒</h3>
          <p>{{ detail.riskReminder }}</p>
        </div>
      </div>

      <div class="grid-2-1">
        <section class="section-card">
          <div class="section-title">历史病历</div>
          <div class="section-body card-list-body">
            <div v-if="!detail.medicalRecords.length" class="empty-hint">暂无历史病历</div>
            <div v-for="record in detail.medicalRecords" :key="record.recordId" class="history-item">
              <div class="history-date">{{ formatDateTime(record.visitTime || record.createdAt) }}</div>
              <div class="history-diag">{{ record.diagnosis || '未填写诊断' }}</div>
              <div class="history-dept">{{ record.departmentName || '-' }} · {{ record.doctorName || '-' }}</div>
              <div class="history-summary">{{ record.chiefComplaint }}</div>
            </div>
          </div>
        </section>

        <section class="section-card">
          <div class="section-title">历史处方</div>
          <div class="section-body card-list-body">
            <div v-if="!detail.prescriptions.length" class="empty-hint">暂无历史处方</div>
            <div
              v-for="rx in detail.prescriptions"
              :id="rx.prescriptionId === visitActions.currentPrescriptionId ? 'current-prescription' : null"
              :key="rx.prescriptionId"
              class="prescription-item"
              :class="{ current: rx.prescriptionId === visitActions.currentPrescriptionId }"
            >
              <div>
                <div class="prescription-name">{{ rx.prescriptionNo }}</div>
                <div class="prescription-detail">{{ rx.diagnosis }} · {{ formatDateTime(rx.createdAt) }}</div>
                <div class="prescription-detail">AI 审核：{{ rx.reviewRiskLevel || '-' }}，{{ rx.reviewSuggestion || '-' }}</div>
              </div>
              <span class="badge badge-success">{{ rx.statusLabel || rx.status }}</span>
            </div>
          </div>
        </section>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
const { fetchDoctorPatientDetail, saveCurrentPatientContext } = useDoctorPatient()

const route = useRoute()
const loading = ref(true)
const errorMsg = ref('')
const detail = ref(null)
const labels = {
  startConsultation: '\u5f00\u59cb\u95ee\u8bca',
  continueConsultation: '\u7ee7\u7eed\u95ee\u8bca',
  currentMedicalRecord: '\u67e5\u770b\u672c\u6b21\u75c5\u5386',
  medicalRecordHome: '\u75c5\u5386\u9996\u9875',
  createExamOrder: '\u5f00\u7acb\u68c0\u67e5\u7533\u8bf7',
  createLabOrder: '\u5f00\u7acb\u68c0\u9a8c\u7533\u8bf7',
  examResults: '\u68c0\u67e5\u7ed3\u679c',
  labResults: '\u68c0\u9a8c\u7ed3\u679c',
  createPrescription: '\u5f00\u5177\u5904\u65b9',
  currentPrescription: '\u67e5\u770b\u672c\u6b21\u5904\u65b9',
  confirmVisit: '\u95e8\u8bca\u786e\u8ba4',
  backToList: '\u8fd4\u56de\u5217\u8868',
  readonlyHint: '\u95e8\u8bca\u5df2\u786e\u8ba4\u5b8c\u6210\uff0c\u4ec5\u652f\u6301\u67e5\u770b\u3002',
  prescriptionHint: '\u672c\u6b21\u6302\u53f7\u5df2\u5f00\u5177\u5904\u65b9\uff0c\u4e0d\u80fd\u91cd\u590d\u5f00\u65b9\u3002',
  medicalRecordHint: '\u5df2\u4fdd\u5b58\u6b63\u5f0f\u75c5\u5386\uff0c\u4e0d\u80fd\u91cd\u65b0\u5f00\u59cb\u95ee\u8bca\u3002',
  pendingHint: '\u8bf7\u5148\u5f00\u59cb\u95ee\u8bca\uff0c\u4fdd\u5b58\u6b63\u5f0f\u75c5\u5386\u540e\u518d\u5f00\u7acb\u68c0\u67e5\u3001\u68c0\u9a8c\u6216\u5904\u65b9\u3002',
}

const registrationId = computed(() => route.query.registrationId)
const patient = computed(() => detail.value?.patient || {})
const registration = computed(() => detail.value?.registration || {})
const triage = computed(() => detail.value?.triageResult)
const visitActions = computed(() => detail.value?.visitActions || {})
const isHighRisk = computed(() => (triage.value?.riskLevel || '').includes('高'))

const triageDepartmentText = computed(() => {
  const department = triage.value?.recommendedDepartment?.name
  const doctor = triage.value?.recommendedDoctor?.name
  if (!department && !doctor) return '暂无 AI 分诊结果'
  return `${department || '未推荐科室'}${doctor ? `，推荐医生 ${doctor}` : ''}`
})

const basicInfo = computed(() => [
  { label: '姓名', value: patient.value.name },
  { label: '性别', value: patient.value.gender },
  { label: '年龄', value: patient.value.age ? `${patient.value.age} 岁` : '' },
  { label: '联系电话', value: patient.value.phone },
  { label: '过敏史', value: patient.value.allergyHistory, danger: Boolean(patient.value.allergyHistory && patient.value.allergyHistory !== '无') },
  { label: '既往史', value: patient.value.pastHistory },
  { label: '当前用药', value: patient.value.currentMedication },
])

const regInfo = computed(() => [
  { label: '挂号科室', value: registration.value.departmentName },
  { label: '挂号医生', value: `${registration.value.doctorName || ''} ${registration.value.doctorTitle || ''}`.trim() },
  { label: '排队号', value: registration.value.queueNo },
  { label: '就诊日期', value: registration.value.visitDate },
  { label: '就诊时间', value: registration.value.timeSlot },
  { label: '就诊状态', value: registration.value.statusLabel || registration.value.status },
  { label: '诊室', value: `${registration.value.floor || ''} ${registration.value.room || ''}`.trim() },
])

const triageInfo = computed(() => [
  { label: '分诊科室', value: triage.value?.recommendedDepartment?.name },
  { label: '风险等级', value: triage.value?.riskLevel || '未评估' },
  { label: '推荐医生', value: triage.value?.recommendedDoctor ? `${triage.value.recommendedDoctor.name} ${triage.value.recommendedDoctor.title || ''}` : '' },
  { label: '分诊依据', value: triage.value?.reason },
  { label: 'AI 状态', value: triage.value ? `${triage.value.modelUsed ? '真实模型' : 'Mock/规则'} · RAG ${triage.value.ragUsed ? '已使用' : '未使用'}` : '暂无' },
])

const consultationPath = computed(() => `/consultation-record?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
const medicalRecordPath = computed(() => `/medical-records?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
const currentMedicalRecordPath = computed(() => {
  const recordId = visitActions.value.currentMedicalRecordId
  const suffix = recordId ? `&recordId=${recordId}` : ''
  return `${medicalRecordPath.value}${suffix}`
})
const examOrderPath = computed(() => `/orders/exam/create?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
const labOrderPath = computed(() => `/orders/lab/create?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
const examResultsPath = computed(() => `/results/exam?registrationId=${registration.value.registrationId}`)
const labResultsPath = computed(() => `/results/lab?registrationId=${registration.value.registrationId}`)
const prescriptionPath = computed(() => `/prescription?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
const currentPrescriptionPath = computed(() => `/patient-detail?registrationId=${registration.value.registrationId}&highlightPrescriptionId=${visitActions.value.currentPrescriptionId || ''}#current-prescription`)
const outpatientConfirmPath = computed(() => `/outpatient-confirm?registrationId=${registration.value.registrationId}`)
const actionHint = computed(() => {
  if (visitActions.value.readonly) return labels.readonlyHint
  if (visitActions.value.currentPrescriptionId) return labels.prescriptionHint
  if (visitActions.value.currentMedicalRecordId) return labels.medicalRecordHint
  if (registration.value.status === 'PENDING') return labels.pendingHint
  return ''
})

function riskBadgeClass(riskLevel) {
  if (!riskLevel) return 'badge-info'
  if (riskLevel.includes('高')) return 'badge-danger'
  if (riskLevel.includes('中')) return 'badge-warning'
  if (riskLevel.includes('低')) return 'badge-success'
  return 'badge-info'
}

function formatDateTime(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 16)
}

async function loadDetail() {
  if (!registrationId.value) {
    errorMsg.value = '缺少 registrationId，无法加载患者详情'
    loading.value = false
    return
  }
  loading.value = true
  errorMsg.value = ''
  try {
    detail.value = await fetchDoctorPatientDetail(registrationId.value)
    saveCurrentPatientContext({
      registrationId: registration.value.registrationId,
      patientId: patient.value.patientId,
      patientName: patient.value.name,
      registrationNo: registration.value.registrationNo,
    })
  } catch (error) {
    errorMsg.value = error.message || '患者详情加载失败'
    detail.value = null
  } finally {
    loading.value = false
  }
}

onMounted(loadDetail)
watch(() => [route.query.registrationId, route.query.refresh], loadDetail)
</script>

<style scoped>
.state-card { padding: 24px; display: flex; align-items: center; gap: 12px; }
.patient-header { display: flex; align-items: center; gap: 20px; padding: 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.big-avatar { width: 56px; height: 56px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 22px/1 var(--font-display); flex-shrink: 0; }
.patient-header-info { flex: 1; min-width: 260px; }
.patient-header-info h2 { font: 600 20px/1.3 var(--font-display); display: flex; align-items: center; gap: 8px; }
.patient-header-info .meta { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-top: 4px; }
.triage-suggestion { margin-top: 6px; }
.patient-header-actions { display: flex; gap: 8px; flex-wrap: wrap; }
.action-hint { flex-basis: 100%; font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 2px; }
.text-danger { color: var(--danger); }
.chief-complaint-text { font: 500 15px/1.6 var(--font-body); }
.chief-complaint-detail { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-top: 8px; }
.ai-risk-card { background: var(--accent-bg); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px 20px; display: flex; gap: 12px; align-items: flex-start; margin-bottom: 20px; }
.ai-risk-card.high { background: var(--danger-soft); border-color: color-mix(in oklch, var(--danger) 15%, transparent); }
.risk-alert-icon { flex-shrink: 0; margin-top: 2px; }
.ai-risk-content h3 { font: 600 14px/1 var(--font-body); color: var(--danger); }
.ai-risk-content p { font: 400 13px/1.5 var(--font-body); color: var(--fg); margin-top: 4px; }
.card-list-body { padding: 0 20px; }
.history-item, .prescription-item { padding: 12px 0; border-bottom: 1px solid var(--border); }
.prescription-item.current { background: var(--accent-bg); border-radius: var(--radius-sm); padding: 12px; margin: 4px 0; }
.history-item:last-child, .prescription-item:last-child { border-bottom: 0; }
.history-date { font: 400 12px/1 var(--font-body); color: var(--muted); }
.history-diag { font: 500 14px/1.3 var(--font-body); margin: 4px 0; }
.history-dept, .history-summary, .prescription-detail { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; }
.prescription-item { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.prescription-name { font: 500 13px/1 var(--font-body); }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }
</style>
