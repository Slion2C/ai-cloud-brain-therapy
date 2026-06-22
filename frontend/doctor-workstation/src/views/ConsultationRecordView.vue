<template>
  <div>
    <div class="content-header fade-in">
      <h2>问诊记录</h2>
      <p>录入本次门诊问诊内容，保存后生成 AI 病历草稿</p>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>正在加载患者信息...</h3>
    </div>

    <div v-else-if="error" class="state-box">
      <h3>无法进入问诊</h3>
      <p>{{ error }}</p>
      <router-link to="/patient-list" class="btn btn-primary">返回患者列表</router-link>
    </div>

    <template v-else>
      <div class="section-card mb-md">
        <div class="patient-context-bar">
          <div class="patient-context-avatar">{{ patient.name?.[0] || '患' }}</div>
          <div class="patient-context-info">
            <div class="patient-context-name">
              {{ patient.name }}
              <span class="patient-context-meta">{{ patient.gender || '未知' }} · {{ patient.age ?? '-' }} 岁 · 排队号 {{ registration.queueNo || '-' }}</span>
              <span v-if="riskLevel" class="badge" :class="riskClass(riskLevel)">{{ riskLevel }}</span>
            </div>
            <div class="patient-context-complaint">挂号主诉：{{ registration.symptomDescription || '暂无主诉' }}</div>
            <div class="patient-context-complaint">AI 提醒：{{ detail.riskReminder || '暂无 AI 风险提醒' }}</div>
          </div>
          <div class="patient-context-actions">
            <router-link :to="`/patient-detail?registrationId=${registration.registrationId}`" class="btn btn-sm btn-outline">患者详情</router-link>
            <router-link :to="`/medical-records?registrationId=${registration.registrationId}&patientId=${patient.patientId}`" class="btn btn-sm btn-outline">历史病历</router-link>
          </div>
        </div>
      </div>

      <div class="status-bar" :class="saving ? 'saving' : 'editing'" role="status">
        {{ saving ? '保存中...' : '编辑中 - 请填写问诊项目' }}
      </div>

      <div v-if="validationErrors.length" class="alert alert-danger mb-md" role="alert">
        <span>!</span>
        <div>
          <div v-for="item in validationErrors" :key="item">{{ item }}</div>
        </div>
      </div>

      <div class="section-card">
        <div class="section-title">本次问诊记录</div>
        <div class="section-body">
          <div class="form-group">
            <label class="required" for="chiefComplaint">主诉</label>
            <textarea id="chiefComplaint" v-model="form.chiefComplaint" class="form-control" rows="2" placeholder="患者主要症状、持续时间"></textarea>
          </div>
          <div class="form-group">
            <label for="presentIllness">现病史</label>
            <textarea id="presentIllness" v-model="form.presentIllness" class="form-control" rows="4" placeholder="起病情况、症状演变、诊疗经过"></textarea>
          </div>
          <div class="form-group">
            <label for="pastHistory">既往史</label>
            <textarea id="pastHistory" v-model="form.pastHistory" class="form-control" rows="3" placeholder="既往疾病史、手术史、过敏史"></textarea>
          </div>
          <div class="form-row">
            <div class="form-group">
              <label for="physicalExam">体格检查</label>
              <textarea id="physicalExam" v-model="form.physicalExam" class="form-control" rows="3" placeholder="生命体征、专科查体"></textarea>
            </div>
            <div class="form-group">
              <label class="required" for="initialDiagnosis">初步诊断</label>
              <textarea id="initialDiagnosis" v-model="form.initialDiagnosis" class="form-control" rows="3" placeholder="初步诊断意见"></textarea>
            </div>
          </div>
          <div class="form-group">
            <label for="note">问诊备注</label>
            <textarea id="note" v-model="form.note" class="form-control" rows="2" placeholder="其他需要记录的信息"></textarea>
          </div>
        </div>
        <div class="form-footer">
          <router-link to="/patient-list" class="btn btn-secondary">返回列表</router-link>
          <button type="button" class="btn btn-primary" :disabled="saving" @click="submit">
            <span v-if="saving" class="spinner spinner-sm" aria-hidden="true"></span>
            {{ saving ? '保存中...' : '保存并生成 AI 病历' }}
          </button>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
const { fetchDoctorPatientDetail, getCurrentPatientContext, saveCurrentPatientContext } = useDoctorPatient()
const { saveConsultation } = useDoctorConsultation()

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const saving = ref(false)
const error = ref('')
const validationErrors = ref([])
const detail = ref({})

const form = reactive({
  chiefComplaint: '',
  presentIllness: '',
  pastHistory: '',
  physicalExam: '',
  initialDiagnosis: '',
  note: '',
})

const patient = computed(() => detail.value.patient || {})
const registration = computed(() => detail.value.registration || {})
const triage = computed(() => detail.value.triageResult || null)
const riskLevel = computed(() => triage.value?.riskLevel || '')

onMounted(loadDetail)

async function loadDetail() {
  let registrationId = route.query.registrationId
  if (!registrationId) {
    const context = getCurrentPatientContext()
    if (context?.registrationId && context?.patientId) {
      router.replace(`/consultation-record?registrationId=${context.registrationId}&patientId=${context.patientId}`)
      registrationId = context.registrationId
    }
  }
  if (!registrationId) {
    error.value = '缺少 registrationId，请从患者详情页进入问诊。'
    loading.value = false
    return
  }
  try {
    detail.value = await fetchDoctorPatientDetail(registrationId)
    saveCurrentPatientContext({
      registrationId: registration.value.registrationId,
      patientId: patient.value.patientId,
      patientName: patient.value.name,
      registrationNo: registration.value.registrationNo,
    })
    form.chiefComplaint = registration.value.symptomDescription || triage.value?.symptomDescription || ''
    form.presentIllness = triage.value?.reason || ''
    form.pastHistory = patient.value.pastHistory || ''
    form.physicalExam = ''
    form.initialDiagnosis = triage.value?.recommendedDepartment?.name ? `${triage.value.recommendedDepartment.name}相关症状待查` : ''
    form.note = detail.value.riskReminder || ''
  } catch (err) {
    error.value = err.message || '患者信息加载失败'
  } finally {
    loading.value = false
  }
}

function validate() {
  const errors = []
  if (!form.chiefComplaint.trim()) errors.push('请填写主诉')
  if (!form.initialDiagnosis.trim()) errors.push('请填写初步诊断')
  validationErrors.value = errors
  return errors.length === 0
}

async function submit() {
  if (!validate()) return
  saving.value = true
  try {
    const result = await saveConsultation({
      registrationId: registration.value.registrationId,
      patientId: patient.value.patientId,
      chiefComplaint: form.chiefComplaint,
      presentIllness: form.presentIllness,
      pastHistory: form.pastHistory,
      physicalExam: form.physicalExam,
      initialDiagnosis: form.initialDiagnosis,
      note: form.note,
    })
    router.push(`/ai-records?consultationId=${result.consultationId}&registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
  } catch (err) {
    validationErrors.value = [err.message || '问诊记录保存失败']
  } finally {
    saving.value = false
  }
}

function riskClass(value) {
  if (value?.includes('高')) return 'badge-danger'
  if (value?.includes('中')) return 'badge-warning'
  return 'badge-info'
}
</script>

<style scoped>
.patient-context-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.patient-context-info { flex: 1; min-width: 0; }
.patient-context-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.patient-context-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-context-complaint { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 3px; }
.patient-context-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
.badge-warning { background: #fff3cd; color: #9a6700; }
.badge-info { background: #e6f4ff; color: #0958d9; }
</style>
