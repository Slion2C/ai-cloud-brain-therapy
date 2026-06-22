<template>
  <div>
    <div class="content-header fade-in">
      <h2>病历首页</h2>
      <p>查看当前接诊患者的正式电子病历</p>
    </div>

    <div v-if="!patientId" class="state-box">
      <h3>缺少患者信息</h3>
      <p>请从患者详情或 AI 病历保存流程进入病历首页。</p>
      <router-link to="/patient-list" class="btn btn-primary">返回患者列表</router-link>
    </div>

    <div v-else-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>正在加载病历...</h3>
    </div>

    <div v-else-if="error" class="state-box">
      <h3>病历加载失败</h3>
      <p>{{ error }}</p>
      <button type="button" class="btn btn-primary" @click="loadRecords">重新加载</button>
    </div>

    <template v-else>
      <div class="section-card mb-md">
        <div class="section-title">病历列表</div>
        <div class="section-body card-list-body">
          <div v-if="records.length === 0" class="empty-hint">暂无正式病历</div>
          <button
            v-for="record in records"
            :key="record.recordId"
            type="button"
            class="record-item"
            :class="{ active: selectedRecord?.recordId === record.recordId }"
            @click="selectedRecord = record"
          >
            <div>
              <div class="record-title">{{ record.diagnosis || '未填写诊断' }}</div>
              <div class="record-meta">{{ formatDate(record.visitTime) }} · {{ record.departmentName || '-' }} · {{ record.doctorName || '-' }}</div>
              <div class="record-complaint">主诉：{{ record.chiefComplaint || '-' }}</div>
            </div>
            <div class="record-tags">
              <span v-if="record.aiGenerated" class="badge badge-info">AI 生成</span>
              <span v-if="record.doctorConfirmed" class="badge badge-success">医生确认</span>
            </div>
          </button>
        </div>
      </div>

      <div v-if="selectedRecord" class="section-card fade-in">
        <div class="section-title">病历详情</div>
        <div class="section-body">
          <div class="detail-row"><span class="detail-label">主诉</span><span class="detail-value">{{ selectedRecord.chiefComplaint || '-' }}</span></div>
          <div class="detail-row"><span class="detail-label">现病史</span><span class="detail-value">{{ selectedRecord.presentIllness || '-' }}</span></div>
          <div class="detail-row"><span class="detail-label">既往史</span><span class="detail-value">{{ selectedRecord.pastHistory || '-' }}</span></div>
          <div class="detail-row"><span class="detail-label">体格检查</span><span class="detail-value">{{ selectedRecord.physicalExam || '-' }}</span></div>
          <div class="detail-row"><span class="detail-label">诊断</span><span class="detail-value">{{ selectedRecord.diagnosis || '-' }}</span></div>
          <div class="detail-row no-border"><span class="detail-label">治疗意见</span><span class="detail-value">{{ selectedRecord.treatmentAdvice || '-' }}</span></div>
        </div>
      </div>

    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
const { fetchDoctorMedicalRecords } = useDoctorConsultation()
const { getCurrentPatientContext, saveCurrentPatientContext } = useDoctorPatient()

const route = useRoute()
const router = useRouter()

const patientId = computed(() => route.query.patientId ? Number(route.query.patientId) : null)
const registrationId = computed(() => route.query.registrationId || '')
const loading = ref(false)
const error = ref('')
const records = ref([])
const selectedRecord = ref(null)
onMounted(loadRecords)


async function loadRecords() {
  if (!patientId.value) {
    const context = getCurrentPatientContext()
    if (context?.registrationId && context?.patientId) {
      router.replace(`/medical-records?registrationId=${context.registrationId}&patientId=${context.patientId}`)
      return
    }
  }
  if (!patientId.value) return
  loading.value = true
  error.value = ''
  try {
    records.value = await fetchDoctorMedicalRecords(patientId.value)
    selectedRecord.value = records.value[0] || null
    if (registrationId.value) {
      saveCurrentPatientContext({
        registrationId: registrationId.value,
        patientId: patientId.value,
      })
    }
  } catch (err) {
    error.value = err.message || '病历加载失败'
  } finally {
    loading.value = false
  }
}

function formatDate(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 16)
}
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.card-list-body { padding: 0; }
.record-item {
  width: 100%;
  border: 0;
  border-bottom: 1px solid var(--border);
  background: transparent;
  text-align: left;
  padding: 14px 20px;
  display: flex;
  justify-content: space-between;
  gap: 12px;
  cursor: pointer;
}
.record-item:hover,
.record-item.active { background: var(--accent-soft); }
.record-title { font: 600 14px/1.4 var(--font-body); color: var(--fg); }
.record-meta { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 4px; }
.record-complaint { font: 400 13px/1.4 var(--font-body); color: var(--fg); margin-top: 6px; }
.record-tags { display: flex; gap: 6px; flex-wrap: wrap; align-content: flex-start; justify-content: flex-end; min-width: 110px; }
.badge-info { background: #e6f4ff; color: #0958d9; }
.badge-success { background: #e9f8ef; color: #137333; }
.no-border { border-bottom: 0; }
</style>
