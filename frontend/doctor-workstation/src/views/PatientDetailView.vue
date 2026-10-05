<template>
  <div v-if="loading" class="loading-state">加载中...</div>
  <div v-else-if="!patient" class="empty-state">未找到患者信息</div>
  <div v-else>
    <!-- Patient header -->
    <div class="section-card">
      <div class="patient-header">
        <div class="big-avatar" aria-hidden="true">{{ patient.name?.[0] || '患' }}</div>
        <div class="patient-header-info">
          <h2>{{ patient.name || '患者' }}
            <span class="badge" :class="'badge-' + riskBadgeClass">{{ triageResult?.riskLevel || '—' }}</span>
          </h2>
          <div class="meta">{{ genderText }} &middot; {{ patient.age }} 岁 &middot; 门诊号: {{ registration?.registrationNo || '—' }}</div>
          <div class="meta triage-suggestion" v-if="triageResult">
            <span class="risk-indicator" :class="riskLevelClass"><span class="dot"></span> AI 分诊建议: {{ triageResult.recommendedDepartment || '未指定科室' }}<template v-if="triageResult.recommendedDepartment">优先接诊</template></span>
            <span class="triage-source" v-if="triageResult.source">来源：{{ triageResult.source }}</span>
          </div>
          <div class="meta" v-if="triageResult?.symptomDescription">就诊前自述：{{ triageResult.symptomDescription }}<template v-if="triageResult.duration"> · {{ triageResult.duration }}</template></div>
        </div>
        <div class="patient-header-actions">
          <router-link :to="'/consultation-record?patientId=' + patient.patientId + '&registrationId=' + registrationId" class="btn btn-primary" v-if="visitActions?.canStartConsultation">开始问诊</router-link>
          <router-link :to="'/orders/exam/create?patientId=' + patient.patientId" class="btn btn-outline" v-if="visitActions?.canCreateExamOrder">
            <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" style="vertical-align:-2px;margin-right:4px;"><path d="M8 3v10M3 8h10"/><circle cx="8" cy="8" r="7"/></svg>
            申请检查
          </router-link>
          <router-link :to="'/prescription?patientId=' + patient.patientId" class="btn btn-primary" v-if="visitActions?.canCreatePrescription">开具处方</router-link>
          <router-link to="/patient-list" class="btn btn-secondary">返回列表</router-link>
        </div>
      </div>
      <div class="section-body">
        <div class="grid-2">
          <div>
            <div v-for="info in basicInfo" :key="info.label" class="detail-row">
              <span class="detail-label">{{ info.label }}</span>
              <span class="detail-value" :class="{ 'text-danger': info.danger }">{{ info.value }}</span>
            </div>
          </div>
          <div>
            <div v-for="info in regInfo" :key="info.label" class="detail-row">
              <span class="detail-label">{{ info.label }}</span>
              <span class="detail-value" v-html="info.value"></span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <BodyMarkerWorkspace v-if="registrationId" :key="registrationId" :registration-id="registrationId" mode="doctor" :patient-name="patient.name" />
    <!-- Complaint + Triage -->
    <div class="grid-2">
      <div class="section-card">
        <div class="section-title">主诉</div>
        <div class="section-body">
          <p class="chief-complaint-text">{{ chiefComplaintText }}</p>
        </div>
      </div>
      <div class="section-card">
        <div class="section-title">AI 分诊结果</div>
        <div class="section-body">
          <EvidenceGateBadge :summary="triageResult?.evidenceSummary" :model-used="triageResult?.modelUsed" />
          <div v-for="item in triageInfo" :key="item.label" class="detail-row" :class="{ 'no-border': item.last }">
            <span class="detail-label">{{ item.label }}</span>
            <span class="detail-value" v-html="item.value"></span>
          </div>
        </div>
      </div>
    </div>

    <!-- AI Risk card -->
    <div class="ai-risk-card" role="alert" v-if="triageResult?.riskLevel === '高风险' || triageResult?.redFlag">
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="var(--danger)" stroke-width="1.8" class="risk-alert-icon" aria-hidden="true"><path d="M12 2L2 18h20L12 2z"/><path d="M12 10v4"/><path d="M12 16v.5"/></svg>
      <div class="ai-risk-content">
        <h3 class="risk-alert-heading">{{ triageResult.redFlag ? '分诊紧急警示信号' : 'AI 风险提醒' }}</h3>
        <p>患者年龄 {{ patient.age }} 岁，{{ triageResult.basis || '需密切关注' }}。{{ patient.allergyHistory ? '患者有' + patient.allergyHistory + '过敏史，用药时需注意规避。' : '' }}</p>
        <p class="risk-source">{{ triageResult.source || 'AI 分诊' }}，仅供参考，请以医生评估为准。</p>
      </div>
    </div>

    <!-- Exam / Lab Results -->
    <div class="section-card exam-results-section">
      <div class="section-title">检查/检验结果</div>
      <div class="section-body card-list-body">
        <div v-for="o in patientOrders" :key="o.id" class="order-item" :class="{ 'no-border': o === patientOrders[patientOrders.length - 1] }">
          <div class="order-item-header">
            <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '影像' }}</span>
            <strong>{{ o.category }}</strong>
            <span class="status-tag" :class="o.status === 'completed' ? 'done' : o.status === 'processing' ? 'treating' : 'wait'" style="margin-left:auto;">{{ o.statusText }}</span>
          </div>
          <div v-if="o.status === 'completed' && o.result" class="order-result">
            <p>{{ o.result }}</p>
          </div>
          <div class="order-meta">开单: {{ o.createdAt }}</div>
        </div>
        <div v-if="patientOrders.length === 0" class="empty-hint">暂无检查/检验记录</div>
      </div>
    </div>

    <!-- History + Prescriptions -->
    <div class="grid-2-1">
      <div class="section-card">
        <div class="section-title">历史病历</div>
        <div class="section-body card-list-body">
          <div v-for="h in history" :key="h.date" class="history-item" :class="{ 'no-border': h.last }">
            <div class="history-date">{{ h.date }}</div>
            <div class="history-diag">{{ h.diagnosis }}</div>
            <div class="history-dept">{{ h.dept }}</div>
          </div>
        </div>
      </div>
      <div class="section-card">
        <div class="section-title">历史处方</div>
        <div class="section-body card-list-body">
          <div v-for="rx in prescriptions" :key="rx.name" class="prescription-item" :class="{ 'no-border': rx.last }">
            <div>
              <div class="prescription-name">{{ rx.name }}</div>
              <div class="prescription-detail">{{ rx.detail }}</div>
            </div>
            <span class="badge badge-success">已用</span>
          </div>
          <div v-if="prescriptions.length === 0" class="empty-hint">暂无处方记录</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import BodyMarkerWorkspace from '@/components/BodyMarkerWorkspace.vue'
import { useRoute } from 'vue-router'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'

const route = useRoute()
const { fetchDoctorPatientDetail } = useDoctorPatient()
const { fetchDoctorMedicalRecords } = useDoctorConsultation()
const { fetchDoctorExamResults, fetchDoctorLabResults } = useDoctorOrder()

const registrationId = computed(() => Number(route.query.registrationId) || 0)

const patient = ref(null)
const registration = ref(null)
const triageResult = ref(null)
const visitActions = ref(null)
const medicalRecords = ref([])
const prescriptionsList = ref([])
const patientOrders = ref([])
const loading = ref(true)

let detailRequest = 0
watch(registrationId, async (id) => {
  const request = ++detailRequest
  loading.value = true
  patient.value = null
  registration.value = null
  triageResult.value = null
  visitActions.value = null
  medicalRecords.value = []
  prescriptionsList.value = []
  patientOrders.value = []
  if (!id) {
    loading.value = false
    return
  }
  try {
    const detail = await fetchDoctorPatientDetail(id)
    if (request !== detailRequest) return
    if (!detail) {
      loading.value = false
      return
    }
    patient.value = detail.patient
    registration.value = detail.registration
    triageResult.value = detail.triageResult
    visitActions.value = detail.visitActions
    prescriptionsList.value = (detail.prescriptions || [])

    // Fetch medical records
    const records = await fetchDoctorMedicalRecords(detail.patient.patientId, detail.registration.registrationId)
    if (request !== detailRequest) return
    medicalRecords.value = records || (detail.medicalRecords || [])

    // Fetch exam + lab results
    const [examResults, labResults] = await Promise.all([
      fetchDoctorExamResults({ patientId: detail.patient.patientId, registrationId: detail.registration.registrationId }),
      fetchDoctorLabResults({ patientId: detail.patient.patientId, registrationId: detail.registration.registrationId }),
    ])

    if (request !== detailRequest) return
    const combined = []
    if (examResults && examResults.length) {
      examResults.forEach(r => {
        const st = r.orderStatus || r.status || 'PENDING'
        combined.push({
          id: r.orderId,
          type: 'imaging',
          category: r.itemName,
          status: st === 'COMPLETED' ? 'completed' : st === 'PROCESSING' ? 'processing' : 'pending',
          statusText: st === 'COMPLETED' ? '已完成' : st === 'PROCESSING' ? '检查中' : '待结果',
          result: r.summary || r.resultSummary || '',
          createdAt: r.completedAt || r.orderedAt || '',
        })
      })
    }
    if (labResults && labResults.length) {
      labResults.forEach(r => {
        const st = r.orderStatus || r.status || 'PENDING'
        combined.push({
          id: r.orderId,
          type: 'lab',
          category: r.itemName,
          status: st === 'COMPLETED' ? 'completed' : st === 'PROCESSING' ? 'processing' : 'pending',
          statusText: st === 'COMPLETED' ? '已完成' : st === 'PROCESSING' ? '检验中' : '待结果',
          result: r.summary || r.resultSummary || '',
          createdAt: r.completedAt || r.orderedAt || '',
        })
      })
    }
    patientOrders.value = combined
  } catch (err) {
    console.error('Failed to load patient detail:', err)
  } finally {
    if (request === detailRequest) loading.value = false
  }
}, { immediate: true })

const genderText = computed(() => {
  if (!patient.value) return ''
  const g = patient.value.gender
  if (g === 'MALE' || g === '男') return '男'
  if (g === 'FEMALE' || g === '女') return '女'
  return g || ''
})

const riskBadgeClass = computed(() => {
  if (!triageResult.value) return 'info'
  const map = { '高风险': 'danger', '中风险': 'warning', '低风险': 'info' }
  return map[triageResult.value.riskLevel] || 'info'
})

const riskLevelClass = computed(() => {
  if (!triageResult.value) return 'low'
  const map = { '高风险': 'high', '中风险': 'mid', '低风险': 'low' }
  return map[triageResult.value.riskLevel] || 'low'
})

const basicInfo = computed(() => {
  if (!patient.value) return []
  return [
    { label: '姓名', value: patient.value.name || '—' },
    { label: '性别', value: genderText.value },
    { label: '年龄', value: patient.value.age + ' 岁' },
    { label: '联系电话', value: patient.value.phone || '—' },
    { label: '过敏史', value: patient.value.allergyHistory || '无', danger: !!patient.value.allergyHistory },
  ]
})

const regInfo = computed(() => {
  if (!registration.value) return []
  return [
    { label: '挂号科室', value: registration.value.departmentName || '—' },
    { label: '挂号医生', value: registration.value.doctorName || '—' },
    { label: '排队号', value: registration.value.queueNo ? registration.value.queueNo + ' 号' : '—' },
    { label: '挂号时间', value: [registration.value.visitDate, registration.value.visitTime].filter(Boolean).join(' ') || '—' },
    { label: '就诊状态', value: '<span class="badge badge-warning">' + (registration.value.statusText || registration.value.status || '—') + '</span>' },
  ]
})

const triageInfo = computed(() => {
  if (!triageResult.value) return []
  return [
    { label: '分诊科室', value: triageResult.value.recommendedDepartment || '—' },
    { label: '风险等级', value: '<span class="badge badge-danger">' + (triageResult.value.riskLevel || '—') + '</span>' },
    { label: '推荐医生', value: registration.value?.doctorName || '—' },
    { label: '分诊依据', value: triageResult.value.basis || '—', last: true },
  ]
})

const chiefComplaintText = computed(() => {
  if (medicalRecords.value.length > 0 && medicalRecords.value[0].chiefComplaint) {
    return medicalRecords.value[0].chiefComplaint
  }
  return '—'
})

const history = computed(() => {
  return medicalRecords.value.map((r, i) => ({
    date: r.visitTime ? r.visitTime.slice(0, 10) : '—',
    diagnosis: r.diagnosis || r.chiefComplaint || '—',
    dept: [r.departmentName, r.doctorName].filter(Boolean).join(' · ') || '—',
    last: i === medicalRecords.value.length - 1,
  }))
})

const prescriptions = computed(() => {
  return prescriptionsList.value.map((rx, i) => ({
    name: rx.prescriptionNo || '处方 #' + (rx.prescriptionId || rx.id || ''),
    detail: rx.diagnosis || '',
    last: i === prescriptionsList.value.length - 1,
  }))
})
</script>

<style scoped>
.patient-header { display: flex; align-items: center; gap: 20px; padding: 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.big-avatar { width: 56px; height: 56px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 22px/1 var(--font-display); flex-shrink: 0; }
.patient-header-info { flex: 1; }
.patient-header-info h2 { font: 600 20px/1.3 var(--font-display); display: flex; align-items: center; gap: 8px; }
.patient-header-info .meta { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-top: 4px; }
.triage-suggestion { margin-top: 6px; }
.patient-header-actions { display: flex; gap: 8px; }
.text-danger { color: var(--danger); }

.chief-complaint-text { font: 400 15px/1.6 var(--font-body); }

.ai-risk-card { background: var(--danger-soft); border: 1px solid color-mix(in oklch, var(--danger) 15%, transparent); border-radius: var(--radius-md); padding: 16px 20px; display: flex; gap: 12px; align-items: flex-start; margin-bottom: 20px; }
.risk-alert-icon { flex-shrink: 0; margin-top: 2px; }
.ai-risk-content h3 { font: 600 14px/1 var(--font-body); color: var(--danger); }
.ai-risk-content p { font: 400 13px/1.4 var(--font-body); color: var(--fg); margin-top: 4px; }

.card-list-body { padding: 0 20px; }
.history-item, .prescription-item { padding: 12px 0; border-bottom: 1px solid var(--border); }
.history-item.no-border, .prescription-item.no-border { border-bottom: 0; }
.history-date { font: 400 12px/1 var(--font-body); color: var(--muted); }
.history-diag { font: 500 14px/1.3 var(--font-body); margin: 4px 0; }
.history-dept { font: 400 12px/1 var(--font-body); color: var(--muted); }
.prescription-item { display: flex; justify-content: space-between; align-items: center; }
.prescription-name { font: 500 13px/1 var(--font-body); }
.prescription-detail { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }
.no-border { border-bottom: 0; }

.exam-results-section { margin-bottom: 20px; }
.order-item { padding: 12px 0; border-bottom: 1px solid var(--border); }
.order-item.no-border { border-bottom: 0; }
.order-item-header { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.order-result { font: 400 13px/1.5 var(--font-body); color: var(--fg); background: var(--accent-bg); padding: 10px 12px; border-radius: 6px; margin: 6px 0; }
.order-meta { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 4px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }
.loading-state, .empty-state { text-align: center; padding: 60px 20px; font: 400 14px/1.5 var(--font-body); color: var(--muted); }
</style>
