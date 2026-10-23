	<template>
	  <div>
	    <!-- Patient context + switcher -->
	    <div class="section-card mb-md">
	      <div class="patient-context-bar">
	        <div class="patient-context-avatar" aria-hidden="true">{{ currentPatient?.patientName?.[0] || '患' }}</div>
	        <div class="patient-context-info">
	          <div class="patient-context-name">{{ currentPatient?.patientName }}
	            <span class="patient-context-meta">{{ currentPatient?.gender }} · {{ currentPatient?.age }} 岁 · 排队号 {{ currentPatient?.queueNo }}</span>
	            	          </div>
	          <div class="patient-context-complaint">主诉: {{ currentPatient?.chiefComplaint }}</div>
	        </div>
	        <div class="patient-context-actions">
	          <router-link :to="'/orders/exam/create?patientId=' + (currentPatient?.patientId || '')" class="btn btn-sm btn-outline">
	            <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12" style="vertical-align:-2px;margin-right:3px;"><path d="M8 3v10M3 8h10"/><circle cx="8" cy="8" r="7"/></svg>
	            申请检查
	          </router-link>
	          <router-link :to="'/prescription?patientId=' + (currentPatient?.patientId || '')" class="btn btn-sm btn-primary">开具处方</router-link>
	          <div class="patient-switcher">
	            <select class="switcher-select" v-model="selectedRegistrationId" @change="switchPatient">
	              <option v-for="p in switchablePatients" :key="p.registrationId" :value="p.registrationId">
	                {{ p.queueNo }} {{ p.patientName }} ({{ p.gender }}/{{ p.age }})
	              </option>
	            </select>
	            <svg class="switcher-chevron" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M4 6l4 4 4-4"/></svg>
	          </div>
	        </div>
	      </div>
	    </div>

    <!-- Status bar -->
	    <div class="status-bar" :class="statusClass" role="status" aria-live="polite">
	      <span>{{ statusText }}</span>
	    </div>

	    <!-- Validation error alert -->
	    <div v-if="validationErrors.length" class="alert alert-danger mb-md" role="alert">
	      <span>⚠</span>
	      <div>
	        <div v-for="err in validationErrors" :key="err">{{ err }}</div>
	      </div>
	    </div>

	    <!-- Form -->
	    <div class="section-card">
	      <div class="section-title">看诊记录 — {{ currentPatient?.patientName || '--' }}</div>
	      <div class="section-body">
	        <div class="form-group">
	          <label :for="'complaint-' + (currentPatient?.patientId || '')" class="required">主诉</label>
	          <textarea :id="'complaint-' + (currentPatient?.patientId || '')" class="form-control" v-model="formData.complaint" placeholder="患者主要症状、持续时间…" rows="2" aria-required="true"></textarea>
	        </div>
	        <div class="form-group">
	          <label :for="'presentHistory-' + (currentPatient?.patientId || '')" class="required">现病史</label>
	          <textarea :id="'presentHistory-' + (currentPatient?.patientId || '')" class="form-control" v-model="formData.presentHistory" placeholder="起病情况、症状演变、诊疗经过…" rows="4" aria-required="true"></textarea>
	        </div>
	        <div class="form-group">
	          <label :for="'pastHistory-' + (currentPatient?.patientId || '')" class="required">既往史</label>
	          <textarea :id="'pastHistory-' + (currentPatient?.patientId || '')" class="form-control" v-model="formData.pastHistory" placeholder="既往疾病史、手术史、过敏史…" rows="3" aria-required="true"></textarea>
	        </div>
	        <div class="form-row">
	          <div class="form-group">
	            <label :for="'physicalExam-' + (currentPatient?.patientId || '')">体格检查</label>
	            <textarea :id="'physicalExam-' + (currentPatient?.patientId || '')" class="form-control" v-model="formData.physicalExam" placeholder="生命体征、神经系统检查…" rows="3"></textarea>
	          </div>
	          <div class="form-group">
	            <label :for="'diagnosis-' + (currentPatient?.patientId || '')" class="required">初步诊断</label>
	            <textarea :id="'diagnosis-' + (currentPatient?.patientId || '')" class="form-control" v-model="formData.diagnosis" placeholder="初步诊断意见…" rows="3" aria-required="true"></textarea>
	          </div>
	        </div>
	        <div class="form-group">
	          <label :for="'notes-' + (currentPatient?.patientId || '')">问诊备注</label>
	          <textarea :id="'notes-' + (currentPatient?.patientId || '')" class="form-control" v-model="formData.notes" placeholder="其他需要记录的信息…" rows="2"></textarea>
	        </div>
	      </div>
	      <div class="form-footer">
	        <button type="button" class="btn btn-secondary" @click="saveDraft">暂存草稿</button>
	        <button type="button" class="btn btn-primary" @click="saveAndGenerate" :disabled="saving">
	          <span v-if="saving" class="spinner spinner-sm" aria-hidden="true"></span>
	          {{ saving ? '保存中...' : '保存并生成 AI 病历' }}
	        </button>
	      </div>
	    </div>
	  </div>
	</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { useDoctorPatient } from '@/composables/useDoctorPatient'

const route = useRoute()
const router = useRouter()

const { saveConsultation, generateMedicalRecord } = useDoctorConsultation()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const status = ref('editing')
const saving = ref(false)
const validationErrors = ref([])
const queuePatients = ref([])

// Patient switching state
const selectedRegistrationId = ref(Number(route.query.registrationId) || 0)
const draftCache = ref({})
const consultationId = ref(null)

const switchablePatients = computed(() =>
  queuePatients.value.filter(p => p.status === 'wait' || p.status === 'treating')
)

const currentPatient = computed(() =>
  queuePatients.value.find(p => p.registrationId === selectedRegistrationId.value) || null
)

// Form data for current patient
const formData = ref(getDefaultForm(selectedRegistrationId.value))

function getDefaultForm(patientId) {
  return {
    complaint: '',
    presentHistory: '',
    pastHistory: '',
    physicalExam: '',
    diagnosis: '',
    notes: '',
  }
}

function initFormForPatient(patientId) {
  if (draftCache.value[patientId]) {
    formData.value = { ...draftCache.value[patientId] }
  } else {
    formData.value = getDefaultForm(patientId)
  }
}

function cacheCurrentForm() {
  draftCache.value[selectedRegistrationId.value] = { ...formData.value }
}

function switchPatient() {
  consultationId.value = null
  initFormForPatient(selectedRegistrationId.value)
  status.value = 'editing'
  validationErrors.value = []
}

watch(selectedRegistrationId, (_next, previous) => {
  if (previous) draftCache.value[previous] = { ...formData.value }
  initFormForPatient(selectedRegistrationId.value)
  consultationId.value = null
}, { flush: 'sync' })
watch(() => route.query.registrationId, value => {
  if (value) selectedRegistrationId.value = Number(value)
})

// Init from route
onMounted(async () => {
  try {
    queuePatients.value = await fetchDoctorPatientQueue()
    if (!selectedRegistrationId.value) selectedRegistrationId.value = queuePatients.value.find(p => p.patientId === Number(route.query.patientId))?.registrationId || switchablePatients.value[0]?.registrationId || 0
  } catch (e) {
    console.error('Failed to fetch patient queue', e)
  }
  initFormForPatient(selectedRegistrationId.value)
})

const statusClass = computed(() => {
  const map = { editing: 'editing', saving: 'saving', saved: 'saved', 'ai-triggered': 'ai-triggered' }
  return map[status.value] || 'editing'
})

const statusText = computed(() => {
  const map = {
    editing: '编辑中 - 请填写以下问诊项目',
    saving: '保存中...',
    saved: '保存成功，正在触发 AI 病历生成...',
    'ai-triggered': 'AI 病历生成中...'
  }
  return map[status.value] || ''
})

function validate() {
  const errors = []
  if (!formData.value.complaint.trim()) errors.push('请填写主诉')
  if (!formData.value.presentHistory.trim()) errors.push('请填写现病史')
  if (!formData.value.pastHistory.trim()) errors.push('请填写既往史')
  if (!formData.value.diagnosis.trim()) errors.push('请填写初步诊断')
  validationErrors.value = errors
  return errors.length === 0
}

async function saveDraft() {
  if (!validate()) return
  cacheCurrentForm()
  status.value = 'saving'
  saving.value = true
  validationErrors.value = []
  try {
    const result = await saveConsultation({
      registrationId: currentPatient.value?.registrationId || 0,
      patientId: currentPatient.value?.patientId || 0,
      chiefComplaint: formData.value.complaint,
      presentIllness: formData.value.presentHistory,
      pastHistory: formData.value.pastHistory,
      physicalExam: formData.value.physicalExam,
      initialDiagnosis: formData.value.diagnosis,
      note: formData.value.notes || undefined,
    })
    consultationId.value = result.consultationId
    status.value = 'editing'
  } catch (e) {
    validationErrors.value.push('保存失败: ' + (e.message || '未知错误'))
  } finally {
    saving.value = false
  }
}

async function saveAndGenerate() {
  if (!validate()) return
  cacheCurrentForm()
  status.value = 'saving'
  saving.value = true
  validationErrors.value = []
  try {
    const result = await saveConsultation({
      registrationId: currentPatient.value?.registrationId || 0,
      patientId: currentPatient.value?.patientId || 0,
      chiefComplaint: formData.value.complaint,
      presentIllness: formData.value.presentHistory,
      pastHistory: formData.value.pastHistory,
      physicalExam: formData.value.physicalExam,
      initialDiagnosis: formData.value.diagnosis,
      note: formData.value.notes || undefined,
    })
    consultationId.value = result.consultationId
    status.value = 'saved'

    status.value = 'ai-triggered'
    await generateMedicalRecord({
      consultationId: result.consultationId,
      registrationId: currentPatient.value?.registrationId || 0,
      patientId: currentPatient.value?.patientId || 0,
    })

    router.push('/ai-records?patientId=' + (currentPatient.value?.patientId || ''))
  } catch (e) {
    validationErrors.value.push('操作失败: ' + (e.message || '未知错误'))
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.patient-context-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.patient-context-info { flex: 1; min-width: 0; }
.patient-context-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.patient-context-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-context-complaint { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }
.patient-context-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
.badge-sm { font-size: 10px; padding: 2px 6px; }

/* Patient switcher */
.patient-switcher { position: relative; margin-left: 4px; }
.switcher-select {
  appearance: none; -webkit-appearance: none; -moz-appearance: none;
  padding: 5px 28px 5px 10px;
  border: 1px solid var(--border); border-radius: 6px;
  font: 500 12px/1.3 var(--font-body); color: var(--fg);
  background: var(--surface); cursor: pointer; outline: none;
  min-width: 110px;
}
.switcher-select:focus { border-color: var(--accent); }
.switcher-chevron {
  position: absolute; right: 8px; top: 50%; transform: translateY(-50%);
  color: var(--muted); pointer-events: none;
}

.status-bar { display: flex; align-items: center; gap: 8px; padding: 9px 16px; border-radius: 8px; font: 500 12px/1 var(--font-body); margin-bottom: 16px; }
.status-bar.editing { background: var(--info-soft); color: var(--info); }
.status-bar.saving { background: var(--warning-soft); color: var(--warning); }
.status-bar.saved { background: var(--success-soft); color: var(--success); }
.status-bar.ai-triggered { background: var(--accent-soft); color: var(--accent); }

.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; align-items: center; }
</style>
