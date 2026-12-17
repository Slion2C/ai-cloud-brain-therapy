<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <router-link to="/">首页</router-link>
          <span class="sep">/</span>
          <span class="current">电子病历</span>
        </nav>
        <h1 class="h1">电子病历</h1>
        <p class="lead">查看您的历次就诊病历记录。</p>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-90"></div>
        <div class="sk-box h-90"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载病历记录失败，请重试</p>
        <button type="button" size="small" @click="retryLoad">重新加载</button>
      </div>

      <!-- Empty -->
      <div v-else-if="records.length === 0" class="state-empty" v-animate>
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/>
        </svg>
        <p>暂无病历记录</p>
      </div>

      <!-- Record list -->
      <div v-else class="rec-list" v-animate>
        <div v-for="rec in records" :key="rec.id" class="rec-row" @click="openRecord(rec)">
          <div class="rec-head">
            <span class="rec-dept">{{ rec.dept }}</span>
            <span class="rec-doctor">{{ rec.doctor }}</span>
            <span class="rec-date">{{ formatDate(rec.date) }}</span>
          </div>
          <div class="rec-details">
            <div class="rd"><span class="rd-label">主诉</span><span>{{ rec.chiefComplaint }}</span></div>
            <div class="rd"><span class="rd-label">诊断</span><span>{{ rec.diagnosis }}</span></div>
            <div class="rd"><span class="rd-label">治疗</span><span class="rd-text">{{ rec.treatment }}</span></div>
          </div>
          <div class="rec-badges">
            <span class="badge badge-success">已确认</span>
            <span v-if="rec.aiGenerated" class="badge badge-accent">AI 辅助</span>
          </div>
        </div>
      </div>

      <el-dialog v-model="detailOpen" title="病历详情" :width="dialogWidth" class="record-dialog" @closed="selectedRecord = null">
        <div v-if="selectedRecord" class="detail-grid">
          <div><span>主诉</span><p>{{ selectedRecord.chiefComplaint }}</p></div>
          <div><span>现病史</span><p>{{ selectedRecord.presentIllness }}</p></div>
          <div><span>既往史</span><p>{{ selectedRecord.pastHistory }}</p></div>
          <div><span>体格检查</span><p>{{ selectedRecord.physicalExam }}</p></div>
          <div><span>初步诊断</span><p>{{ selectedRecord.diagnosis }}</p></div>
          <div><span>治疗意见</span><p>{{ selectedRecord.treatmentAdvice }}</p></div>
        </div>
      </el-dialog>

    </div>
  </section>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRecords } from '@/composables/useRecords'
import type { MedicalRecordDetail, MedicalRecordSummary } from '@/types'

const { getMedicalRecordList, getMedicalRecordDetail } = useRecords()

const loading = ref(true)
const error = ref(false)
const selectedRecord = ref<MedicalRecordDetail | null>(null)
interface MedicalRecordRow {
  id: number; dept: string; doctor: string; date: string; chiefComplaint: string
  diagnosis: string; treatment?: string; aiGenerated: boolean; doctorConfirmed: boolean
}
const records = ref<MedicalRecordRow[]>([])
const detailOpen = ref(false)
const dialogWidth = ref('1080px')
function updateDialogWidth() { dialogWidth.value = window.innerWidth < 640 ? 'calc(100vw - 32px)' : 'min(1080px, 94vw)' }
onMounted(() => { updateDialogWidth(); window.addEventListener('resize', updateDialogWidth) })
onBeforeUnmount(() => window.removeEventListener('resize', updateDialogWidth))

function formatDate(iso?: string | null) {
  if (!iso) return '—'
  iso = iso.slice(0, 10)
  const [y, m, d] = iso.split('-')
  return `${y}/${m}/${d}`
}

async function openRecord(rec: { id: number }) {
  try {
    selectedRecord.value = await getMedicalRecordDetail(rec.id)
    detailOpen.value = true
  } catch { /* 保持页面可用 */ }
}

async function loadRecords() {
  const list = await getMedicalRecordList() as Array<MedicalRecordSummary & { treatmentAdvice?: string }>
  records.value = list.map(item => ({
    id: item.recordId,
    dept: item.departmentName,
    doctor: `${item.doctorName}`,
    date: item.visitTime,
    chiefComplaint: item.chiefComplaint,
    diagnosis: item.diagnosis,
    treatment: item.treatmentAdvice ?? '',
    aiGenerated: item.aiGenerated,
    doctorConfirmed: item.doctorConfirmed
  }))
}

async function retryLoad() {
  error.value = false
  loading.value = true
  try {
    await loadRecords()
    loading.value = false
  } catch (err) {
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await loadRecords()
    loading.value = false
  } catch (err) {
    loading.value = false
    error.value = true
  }
})
</script>

<style scoped>
/* ═══ Record list ═══ */
.rec-list {
  display: flex;
  flex-direction: column;
}
.rec-row {
  padding: 18px 14px;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
  transition: background 0.12s;
  border-radius: var(--radius);
  margin: 0 calc(-1 * 14px);
}
.rec-row:hover {
  background: var(--fg-soft);
}
.rec-row:last-child {
  border-bottom-color: transparent;
}

.rec-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 10px;
}
.rec-dept {
  font-weight: 600;
  font-size: 15px;
  color: var(--fg);
  white-space: nowrap;
}
.rec-doctor {
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rec-date {
  margin-left: auto;
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  font-feature-settings: "tnum";
}

.rec-details {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-bottom: 10px;
}
.rd {
  display: flex;
  gap: 8px;
  font-size: 14px;
  line-height: 1.5;
}
.rd-label {
  color: var(--muted);
  flex-shrink: 0;
  font-weight: 500;
  min-width: 40px;
}
.rd-text {
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.rec-badges {
  display: flex;
  gap: 6px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--gap-md);
}
.detail-grid span {
  display: block;
  color: var(--muted);
  font-size: 12px;
  margin-bottom: 4px;
}
.detail-grid p {
  margin: 0;
  line-height: 1.6;
  font-size: 14px;
}

/* ═══ States ═══ */
.state-empty {
  text-align: center;
  padding: 60px 0;
  color: var(--muted);
  font-size: 14px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--gap-md);
}
.state-error {
  text-align: center;
  padding: 60px var(--gap-lg);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--gap-md);
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}
.state-error p {
  color: var(--muted);
  font-size: 14px;
}

/* ═══ Loading skeleton ═══ */
.loading-shell {
  display: flex;
  flex-direction: column;
  gap: var(--gap-lg);
}
.sk-line {
  height: 14px;
  border-radius: 6px;
  background: linear-gradient(90deg, var(--fg-soft) 25%, var(--border) 50%, var(--fg-soft) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.sk-box {
  height: 90px;
  border-radius: var(--radius);
  background: linear-gradient(90deg, var(--fg-soft) 25%, var(--border) 50%, var(--fg-soft) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.w-60 { width: 60%; }
.w-40 { width: 40%; }
@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ═══ Responsive ═══ */
@media (max-width: 640px) {
  .rec-row { padding: 14px 0; margin: 0; }
  .rec-head { flex-wrap: wrap; gap: 4px 8px; }
  .rec-date { margin-left: 0; width: 100%; }
  .rd { flex-direction: column; gap: 0; }
  .rd-label { min-width: auto; }
  .detail-grid { grid-template-columns: 1fr; }
  :deep(.record-dialog .el-dialog__body) { padding: 16px; }
}
</style>
