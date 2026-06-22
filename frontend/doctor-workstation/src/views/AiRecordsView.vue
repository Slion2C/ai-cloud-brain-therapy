<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 病历生成</h2>
      <p>根据问诊记录生成结构化病历草稿，医生确认后保存正式病历</p>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>AI 生成中...</h3>
      <p>正在基于问诊记录生成结构化病历</p>
    </div>

    <div v-else-if="error" class="state-box">
      <h3>病历草稿生成失败</h3>
      <p>{{ error }}</p>
      <router-link :to="backToConsultation" class="btn btn-primary">返回问诊记录</router-link>
    </div>

    <template v-else>
      <div class="alert mb-md" :class="draft.mockUsed ? 'alert-warning' : 'alert-info'" role="alert">
        <span>{{ draft.mockUsed ? '!' : 'i' }}</span>
        <span>{{ draft.mockUsed ? '当前使用基础 Mock / 规则草稿，请医生仔细确认。' : '以下病历由 AI 生成，请医生确认后保存。' }}</span>
      </div>

      <div class="section-card fade-in mb-md">
        <div class="section-title">患者信息</div>
        <div class="section-body compact-body">
          <div class="detail-row"><span class="detail-label">患者</span><span class="detail-value">{{ draft.patientName }}</span></div>
          <div class="detail-row"><span class="detail-label">性别</span><span class="detail-value">{{ draft.gender || '-' }}</span></div>
          <div class="detail-row no-border"><span class="detail-label">年龄</span><span class="detail-value">{{ draft.age ?? '-' }} 岁</span></div>
        </div>
      </div>

      <div class="section-card fade-in">
        <div class="section-title">病历草稿</div>
        <div class="section-body">
          <div class="form-group">
            <label class="required" for="chiefComplaint">主诉</label>
            <textarea id="chiefComplaint" v-model="form.chiefComplaint" class="form-control" rows="2"></textarea>
          </div>
          <div class="form-group">
            <label for="presentIllness">现病史</label>
            <textarea id="presentIllness" v-model="form.presentIllness" class="form-control" rows="4"></textarea>
          </div>
          <div class="form-group">
            <label for="pastHistory">既往史</label>
            <textarea id="pastHistory" v-model="form.pastHistory" class="form-control" rows="3"></textarea>
          </div>
          <div class="form-group">
            <label for="physicalExam">体格检查</label>
            <textarea id="physicalExam" v-model="form.physicalExam" class="form-control" rows="3"></textarea>
          </div>
          <div class="form-group">
            <label class="required" for="diagnosis">诊断</label>
            <textarea id="diagnosis" v-model="form.diagnosis" class="form-control" rows="3"></textarea>
          </div>
          <div class="form-group">
            <label for="treatmentAdvice">治疗意见</label>
            <textarea id="treatmentAdvice" v-model="form.treatmentAdvice" class="form-control" rows="4"></textarea>
          </div>
        </div>
      </div>

      <div v-if="validationErrors.length" class="alert alert-danger mt-md" role="alert">
        <span>!</span>
        <div>
          <div v-for="item in validationErrors" :key="item">{{ item }}</div>
        </div>
      </div>

      <div v-if="saveSuccess" class="alert alert-success mt-md" role="status">
        <span>✓</span>
        <span>正式病历已保存，可以继续为当前患者开具处方。</span>
      </div>

      <div class="ai-records-actions">
        <button type="button" class="btn btn-primary" :disabled="saving || saveSuccess" @click="confirmRecord">
          <span v-if="saving" class="spinner spinner-sm" aria-hidden="true"></span>
          {{ saving ? '保存中...' : saveSuccess ? '病历已保存' : '确认并保存病历' }}
        </button>
        <router-link v-if="saveSuccess" :to="prescriptionPath" class="btn btn-primary">开具处方</router-link>
        <router-link :to="backToConsultation" class="btn btn-secondary">返回修改</router-link>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
const { generateMedicalRecord, saveMedicalRecord } = useDoctorConsultation()

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const saving = ref(false)
const saveSuccess = ref(false)
const error = ref('')
const validationErrors = ref([])
const draft = ref({})

const form = reactive({
  chiefComplaint: '',
  presentIllness: '',
  pastHistory: '',
  physicalExam: '',
  diagnosis: '',
  treatmentAdvice: '',
})

const backToConsultation = computed(() => {
  const registrationId = route.query.registrationId || draft.value.registrationId || ''
  const patientId = route.query.patientId || draft.value.patientId || ''
  return `/consultation-record?registrationId=${registrationId}&patientId=${patientId}`
})

const prescriptionPath = computed(() => {
  const registrationId = route.query.registrationId || draft.value.registrationId || ''
  const patientId = route.query.patientId || draft.value.patientId || ''
  return `/prescription?registrationId=${registrationId}&patientId=${patientId}`
})

onMounted(loadDraft)

async function loadDraft() {
  const consultationId = route.query.consultationId
  if (!consultationId) {
    error.value = '缺少 consultationId，请先保存问诊记录。'
    loading.value = false
    return
  }
  try {
    draft.value = await generateMedicalRecord(Number(consultationId))
    Object.assign(form, {
      chiefComplaint: draft.value.chiefComplaint || '',
      presentIllness: draft.value.presentIllness || '',
      pastHistory: draft.value.pastHistory || '',
      physicalExam: draft.value.physicalExam || '',
      diagnosis: draft.value.diagnosis || '',
      treatmentAdvice: draft.value.treatmentAdvice || '',
    })
  } catch (err) {
    error.value = err.message || 'AI 病历生成失败'
  } finally {
    loading.value = false
  }
}

function validate() {
  const errors = []
  if (!form.chiefComplaint.trim()) errors.push('请填写主诉')
  if (!form.diagnosis.trim()) errors.push('请填写诊断')
  validationErrors.value = errors
  return errors.length === 0
}

async function confirmRecord() {
  if (!validate()) return
  saving.value = true
  validationErrors.value = []
  try {
    await saveMedicalRecord({
      consultationId: draft.value.consultationId,
      chiefComplaint: form.chiefComplaint,
      presentIllness: form.presentIllness,
      pastHistory: form.pastHistory,
      physicalExam: form.physicalExam,
      diagnosis: form.diagnosis,
      treatmentAdvice: form.treatmentAdvice,
      aiGenerated: true,
    })
    saveSuccess.value = true
  } catch (err) {
    validationErrors.value = [err.message || '病历保存失败']
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.no-border { border-bottom: 0; }
.compact-body { padding-top: 6px; padding-bottom: 6px; }
.ai-records-actions { display: flex; gap: 12px; justify-content: center; margin-top: 24px; flex-wrap: wrap; }
.alert-warning { background: #fff8e6; color: #8a5a00; border-color: #ffe0a3; }
.mt-md { margin-top: 16px; }
</style>
