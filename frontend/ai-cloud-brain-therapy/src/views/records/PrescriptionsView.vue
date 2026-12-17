<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <router-link to="/">首页</router-link>
          <span class="sep">/</span>
          <span class="current">处方记录</span>
        </nav>
        <h1 class="h1">处方记录</h1>
        <p class="lead">查看您的处方信息和用药提醒。</p>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-100"></div>
        <div class="sk-box h-100"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载处方记录失败</p>
        <button type="button" size="small" @click="retryLoad">重新加载</button>
      </div>

      <!-- Empty -->
      <div v-else-if="prescriptions.length === 0" class="state-empty" v-animate>
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/>
        </svg>
        <p>暂无处方记录</p>
      </div>

      <!-- Prescription list -->
      <div v-else class="rx-list">
        <div v-for="(rx, i) in prescriptions" :key="rx.id" class="rx-row" :class="rx.status" :style="{ '--i': i }" @click="openPrescription(rx)">
          <!-- Header -->
          <div class="rx-head">
            <span class="status-pill" :class="rx.status">{{ rx.statusLabel }}</span>
            <div class="rx-head-right">
              <span class="rx-no">处方 <span class="rx-num">#{{ rx.no }}</span></span>
              <span class="rx-meta">{{ rx.dept }} · {{ rx.doctor }} · {{ formatDate(rx.date) }}</span>
            </div>
          </div>

          <!-- Medications -->
          <div class="rx-meds">
            <div v-for="med in rx.medications" :key="med.name" class="med-item">
              <span class="med-bullet"></span>
              <span class="med-name">{{ med.name }}</span>
              <span class="med-detail">{{ med.dosage }} · {{ med.frequency }}</span>
            </div>
          </div>

          <!-- Footer -->
          <div class="rx-foot">
            <span class="badge badge-neutral">AI 审核</span>
            <span v-if="rx.status === 'pending'" class="rx-remain">{{ rx.remaining }} 天后到期</span>
          </div>
        </div>
      </div>

      <el-dialog v-model="detailOpen" title="处方详情" :width="dialogWidth" class="rx-dialog" @closed="selectedPrescription = null">
        <template v-if="selectedPrescription">
          <div class="review-box">
            <strong>{{ selectedPrescription.statusText }}</strong>
            <p>{{ selectedPrescription.diagnosis }}</p>
          </div>
          <div class="detail-meds">
            <div v-for="(item, index) in selectedPrescription.items" :key="index" class="detail-med">
              <strong>{{ item.drugName }}</strong>
              <span>{{ item.specification }} · {{ item.dosage }} · {{ item.frequency }} · {{ item.usageMethod }} · {{ item.quantity }}</span>
              <small v-if="item.notes">{{ item.notes }}</small>
            </div>
          </div>
        </template>
      </el-dialog>

    </div>
  </section>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRecords } from '@/composables/useRecords'
import type { PrescriptionDetail, PrescriptionSummary } from '@/types'

const { getPrescriptionList, getPrescriptionDetail } = useRecords()

const loading = ref(true)
const error = ref(false)
const selectedPrescription = ref<PrescriptionDetail | null>(null)
interface PrescriptionRow {
  id: number; no: string; dept: string; doctor: string; date: string
  status: string; statusLabel: string; remaining: number
  medications: Array<{ name: string; dosage: string; frequency: string }>
}
const prescriptions = ref<PrescriptionRow[]>([])
const detailOpen = ref(false)
const dialogWidth = ref('600px')
function updateDialogWidth() { dialogWidth.value = window.innerWidth < 640 ? 'calc(100vw - 32px)' : '600px' }
onMounted(() => { updateDialogWidth(); window.addEventListener('resize', updateDialogWidth) })
onBeforeUnmount(() => window.removeEventListener('resize', updateDialogWidth))

function formatDate(iso?: string | null) {
  if (!iso) return '—'
  iso = iso.slice(0, 10)
  const [y, m, d] = iso.split('-')
  return `${y}/${m}/${d}`
}

function mapStatus(status: string) {
  return status === 'PENDING_DISPENSE' ? 'pending' : 'done'
}

async function loadPrescriptions() {
  const list = await getPrescriptionList() as Array<PrescriptionSummary & { departmentName?: string; statusLabel?: string }>
  prescriptions.value = list.map(item => ({
    id: item.prescriptionId,
    no: item.prescriptionNo,
    dept: item.departmentName ?? '',
    doctor: item.doctorName,
    date: item.createdAt,
    status: mapStatus(item.status),
    statusLabel: item.statusLabel ?? item.statusText ?? '',
    remaining: 2,
    medications: item.items.map(med => ({
      name: med.drugName,
      dosage: med.dosage,
      frequency: `${med.frequency} · ${med.usageMethod}`
    }))
  }))
}

async function openPrescription(rx: { id: number }) {
  try {
    selectedPrescription.value = await getPrescriptionDetail(rx.id)
    detailOpen.value = true
  } catch { /* 保持页面可用 */ }
}

async function retryLoad() {
  error.value = false
  loading.value = true
  try {
    await loadPrescriptions()
    loading.value = false
  } catch (err) {
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await loadPrescriptions()
    loading.value = false
  } catch (err) {
    loading.value = false
    error.value = true
  }
})
</script>

<style scoped>
/* ═══ Prescription list ═══ */
.rx-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.rx-row {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  transition: border-color 0.15s, transform 0.15s, background 0.15s;
  animation: rxEntrance 0.5s var(--ease-out-quart) both;
  animation-delay: calc(var(--i, 0) * 0.08s);
}
.rx-row:hover {
  border-color: var(--muted);
  transform: translateX(3px);
}
.rx-row:active {
  transform: translateX(3px) scale(0.99);
}
@keyframes rxEntrance {
  from { opacity: 0; transform: translateY(16px); }
  to   { opacity: 1; transform: translateY(0); }
}

/* Pending rx gets accent tint */
.rx-row.pending {
  background: var(--accent-light);
}

/* ═══ Status pill ═══ */
.status-pill {
  display: inline-flex;
  align-items: center;
  padding: 5px 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  letter-spacing: 0.03em;
  flex-shrink: 0;
}
.status-pill.pending {
  background: var(--warn-soft);
  color: var(--warn);
  animation: pillPulse 2s ease-in-out 0.5s 3;
}
.status-pill.done {
  background: var(--success-soft);
  color: var(--success);
}
@keyframes pillPulse {
  0%, 100% { box-shadow: 0 0 0 0 color-mix(in oklch, var(--warn) 20%, transparent); }
  50%      { box-shadow: 0 0 0 6px color-mix(in oklch, var(--warn) 0%, transparent); }
}

.rx-head {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  margin-bottom: var(--gap-md);
}
.rx-head-right {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.rx-no {
  font-size: 13px;
  color: var(--muted);
  font-weight: 400;
}
.rx-num {
  font-weight: 700;
  font-size: 16px;
  color: var(--fg);
  font-feature-settings: "tnum";
  letter-spacing: 0.02em;
}
.rx-meta {
  font-size: 13px;
  color: var(--muted);
}

/* ═══ Medications ═══ */
.rx-meds {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: var(--gap-md);
}
.med-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: var(--bg);
  border-radius: var(--radius);
  transition: background 0.12s, transform 0.12s;
}
.med-item:hover {
  background: var(--fg-soft);
  transform: translateX(2px);
}
.med-bullet {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
  flex-shrink: 0;
  opacity: 0.4;
  transition: opacity 0.2s, transform 0.2s;
}
.med-item:hover .med-bullet {
  opacity: 0.8;
  transform: scale(1.6);
}
.med-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--fg);
  white-space: nowrap;
}
.med-detail {
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ═══ Footer ═══ */
.rx-foot {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  font-size: 12px;
  color: var(--muted);
}
.rx-foot .badge-neutral {
  position: relative;
  overflow: hidden;
}
.rx-foot .badge-neutral::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, transparent 0%, rgba(255,255,255,0.5) 50%, transparent 100%);
  animation: shimmerBadge 1.2s ease 0.8s 1;
  transform: translateX(-100%);
}
@keyframes shimmerBadge {
  to { transform: translateX(100%); }
}
.rx-remain {
  color: var(--warn);
  font-weight: 600;
  font-size: 13px;
}

.review-box {
  padding: var(--gap-md);
  border-radius: var(--radius);
  background: var(--accent-bg);
  margin-bottom: var(--gap-md);
}
.review-box p {
  margin: 6px 0 0;
  font-size: 14px;
  line-height: 1.6;
}
.detail-meds {
  display: flex;
  flex-direction: column;
  gap: var(--gap-sm);
}
.detail-med {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: var(--gap-sm) 0;
  border-bottom: 1px solid var(--border);
}
.detail-med span, .detail-med small {
  color: var(--muted);
  line-height: 1.5;
}

/* ═══ States ═══ */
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
  height: 100px;
  border-radius: var(--radius-lg);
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
@media (prefers-reduced-motion: reduce) {
  .rx-row { animation: none; }
  .status-pill.pending { animation: none; }
  .rx-foot .badge-neutral::after { display: none; }
}

@media (max-width: 640px) {
  .rx-row { padding: var(--gap-md); }
  .rx-head { flex-direction: column; gap: var(--gap-sm); }
  .med-item { flex-direction: column; gap: 2px; }
  :deep(.rx-dialog .el-dialog__body) { padding: 16px; }
}
</style>
