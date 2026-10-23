<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 病历生成</h2>
      <p>AI 辅助生成的结构化病历草稿</p>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>AI 生成中...</h3>
      <p>正在基于问诊记录生成结构化病历</p>
    </div>

    <template v-else-if="recordData">
      <div class="alert alert-info mb-md" role="alert">
        <span>ℹ</span>
        <span>以下病历由 AI 根据问诊记录自动生成，请医生确认后签名。</span>
      </div>

      <EvidenceGateBadge :summary="recordData.evidenceSummary" :claims="recordData.claims" :model-used="recordData.modelUsed" />

      <div class="section-card fade-in">
        <div class="section-title">病历草稿</div>
        <div class="section-body">
          <div class="detail-row"><span class="detail-label">患者</span><span class="detail-value">{{ patientInfo.name }}</span></div>
          <div class="detail-row"><span class="detail-label">性别</span><span class="detail-value">{{ patientInfo.gender }}</span></div>
          <div class="detail-row"><span class="detail-label">年龄</span><span class="detail-value">{{ patientInfo.age }}</span></div>
          <div class="detail-row"><span class="detail-label">主诉</span><span class="detail-value">{{ recordData.chiefComplaint }}</span></div>
          <div class="detail-row"><span class="detail-label">现病史</span><span class="detail-value">{{ recordData.presentIllness }}</span></div>
          <div class="detail-row"><span class="detail-label">既往史</span><span class="detail-value">{{ recordData.pastHistory }}</span></div>
          <div class="detail-row"><span class="detail-label">体格检查</span><span class="detail-value">{{ recordData.physicalExam }}</span></div>
          <div class="detail-row"><span class="detail-label">初步诊断</span><span class="detail-value">{{ recordData.diagnosis }}</span></div>
          <div class="detail-row no-border"><span class="detail-label">处置意见</span><span class="detail-value">{{ recordData.treatmentAdvice }}</span></div>
        </div>
      </div>

      <div class="ai-records-actions">
        <button type="button" class="btn btn-primary" @click="confirmRecord">确认并签名</button>
        <router-link :to="'/prescription?patientId=' + patientId" class="btn btn-primary">开具处方</router-link>
        <router-link :to="'/orders/exam/create?patientId=' + patientId + '&registrationId=' + registrationId" class="btn btn-outline">
          <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" style="vertical-align:-2px;margin-right:4px;"><path d="M8 3v10M3 8h10"/><circle cx="8" cy="8" r="7"/></svg>
          申请检查
        </router-link>
        <router-link to="/consultation-record" class="btn btn-secondary">返回修改</router-link>
      </div>
    </template>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'

const route = useRoute()
const { generateMedicalRecord, saveMedicalRecord } = useDoctorConsultation()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const loading = ref(true)
const patientInfo = ref({ name: '-', gender: '-', age: '-' })
const recordData = ref(null)
const patientId = ref(0)
const registrationId = ref(0)
const consultationId = ref(0)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

function showToastMsg(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

onMounted(async () => {
  loading.value = true
  try {
    patientId.value = Number(route.query.patientId) || 0
    registrationId.value = Number(route.query.registrationId) || 0
    consultationId.value = Number(route.query.consultationId) || 0

    // Fetch patient context if no patientId from route
    if (!patientId.value) {
      const queue = await fetchDoctorPatientQueue()
      if (queue && queue.length > 0) {
        const first = queue[0]
        patientId.value = first.patientId
        registrationId.value = first.registrationId
        patientInfo.value = {
          name: first.patientName,
          gender: first.gender,
          age: first.age + ' 岁',
        }
      }
    }

    // Generate AI medical record
    if (patientId.value) {
      const genPayload = {
        consultationId: consultationId.value,
        registrationId: registrationId.value,
        patientId: patientId.value,
      }
      const result = await generateMedicalRecord(genPayload)
      recordData.value = {
        chiefComplaint: result.chiefComplaint || '',
        presentIllness: result.presentIllness || '',
        pastHistory: result.pastHistory || '',
        physicalExam: result.physicalExam || '',
        diagnosis: result.diagnosis || '',
        treatmentAdvice: result.treatmentAdvice || '',
        evidenceSummary: result.evidenceSummary || null,
        claims: result.claims || [],
        modelUsed: result.modelUsed === true,
      }
    }
  } catch (e) {
    console.error('AI 病历生成失败', e)
    showToastMsg('病历生成失败，请重试', 'danger')
  } finally {
    loading.value = false
  }
})

async function confirmRecord() {
  if (!recordData.value || !patientId.value) return
  try {
    const savePayload = {
      consultationId: consultationId.value,
      registrationId: registrationId.value,
      patientId: patientId.value,
      chiefComplaint: recordData.value.chiefComplaint,
      presentIllness: recordData.value.presentIllness,
      pastHistory: recordData.value.pastHistory,
      physicalExam: recordData.value.physicalExam,
      diagnosis: recordData.value.diagnosis,
      treatmentAdvice: recordData.value.treatmentAdvice,
      aiGenerated: true,
    }
    await saveMedicalRecord(savePayload)
    showToastMsg('病历已确认并签名', 'success')
  } catch (e) {
    console.error('保存病历失败', e)
    showToastMsg('保存失败，请重试', 'danger')
  }
}
</script>

<style scoped>
.no-border { border-bottom: 0; }
.ai-records-actions { display: flex; gap: 12px; justify-content: center; margin-top: 24px; }
</style>
