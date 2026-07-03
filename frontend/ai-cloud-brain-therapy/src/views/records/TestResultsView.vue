<template>
  <section class="section">
    <div class="container">
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">检查 / 检验结果</span>
        </nav>
        <h1 class="h1">检查 / 检验结果</h1>
        <p class="lead">查看检查医生和检验医生录入后回流的真实报告。</p>
      </div>

      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-120"></div>
        <div class="sk-box h-100"></div>
      </div>

      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载检查 / 检验结果失败</p>
        <button type="primary" size="small" @click="retryLoad">重新加载</button>
      </div>

      <div v-else-if="reports.length === 0" class="state-empty" v-animate>
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/>
        </svg>
        <p>暂无检查 / 检验结果</p>
      </div>

      <div v-else class="report-list" v-animate>
        <button
          v-for="report in reports"
          :key="`${report.resultType}-${report.id}`"
          class="report-card"
          :class="{ abnormal: report.abnormal }"
          type="button"
          @click="openReport(report)"
        >
          <div class="report-head">
            <div class="report-head-left">
              <div class="name-row">
                <span class="report-name">{{ report.name }}</span>
                <span class="type-pill">{{ report.resultTypeLabel }}</span>
              </div>
              <span class="report-meta">{{ formatDate(report.date) }} · {{ report.dept }}</span>
            </div>
            <span class="badge" :class="report.abnormal ? 'badge-warn' : 'badge-success'">
              {{ report.abnormal ? '有异常指标' : '正常' }}
            </span>
          </div>

          <div class="test-summary">{{ report.abnormalFlags || '无明显异常' }}</div>
          <div v-if="report.note" class="report-note">{{ report.note }}</div>
          <div class="report-note">数据来源：{{ report.sourceLabel }}</div>
        </button>
      </div>

      <el-dialog v-model="detailOpen" :title="detailTitle" :width="dialogWidth" class="report-dialog" @closed="selectedReport = null">
        <div v-if="selectedReport" class="detail-grid">
          <div><span>报告编号</span><p>{{ selectedReport.reportNo }}</p></div>
          <div><span>报告类型</span><p>{{ selectedReport.resultTypeLabel }}</p></div>
          <div><span>项目类型</span><p>{{ selectedReport.itemType }}</p></div>
          <div><span>异常指标</span><p>{{ selectedReport.abnormalFlags || '无明显异常' }}</p></div>
          <div><span>数据来源</span><p>{{ selectedReport.sourceLabel }}</p></div>
          <div><span>结果摘要</span><p>{{ selectedReport.summary }}</p></div>
          <div><span>医生解读</span><p>{{ selectedReport.doctorInterpretation }}</p></div>
          <div><span>AI 辅助解释</span><p>{{ selectedReport.aiInterpretation || '暂未接入 AI 解读' }}</p></div>
        </div>
      </el-dialog>
    </div>
  </section>
</template>

<script setup lang="ts">
// @ts-nocheck
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRecords } from '@/composables/useRecords'

const { getExamResultList, getLabResultList, getLabResultDetail, getExamResultDetail } = useRecords()

const loading = ref(true)
const error = ref(false)
const selectedReport = ref(null)
const reports = ref([])
const detailOpen = ref(false)
const detailTitle = computed(() => selectedReport.value
  ? `${selectedReport.value.resultTypeLabel}详情`
  : '报告详情')
// 响应式弹窗宽度：窄屏撑满，宽屏固定 600px
const dialogWidth = ref('600px')
function updateDialogWidth() {
  dialogWidth.value = window.innerWidth < 640 ? 'calc(100vw - 32px)' : '600px'
}
onMounted(() => {
  updateDialogWidth()
  window.addEventListener('resize', updateDialogWidth)
})
onBeforeUnmount(() => window.removeEventListener('resize', updateDialogWidth))

function formatDate(iso) {
  if (!iso) return '-'
  const value = iso.slice(0, 10)
  const [y, m, d] = value.split('-')
  return `${y}/${m}/${d}`
}

function mapExamReport(item: any) {
  return {
    id: item.examId ?? item.resultId,
    resultType: 'EXAM',
    resultTypeLabel: '检查结果',
    name: item.examItem || item.itemName,
    dept: item.departmentName || '',
    date: item.createdAt,
    abnormal: Boolean(item.abnormalFlags && item.abnormalFlags !== '无明显异常' && item.abnormalFlags !== '未见明显异常'),
    note: item.summary || item.resultSummary,
    abnormalFlags: item.abnormalFlags,
    source: item.source || 'EXAM_DOCTOR_ENTRY',
    sourceLabel: item.sourceLabel || '检查医生录入',
    summary: item.summary || item.resultSummary,
    doctorInterpretation: item.doctorInterpretation,
    aiInterpretation: item.aiInterpretation,
    examNo: item.examNo || '',
  }
}

function mapLabReport(item: any) {
  return {
    id: item.labId ?? item.resultId,
    resultType: 'LAB',
    resultTypeLabel: '检验结果',
    name: item.labItemName || item.itemName,
    dept: item.departmentName || '',
    date: item.createdAt,
    abnormal: Boolean(item.abnormalFlags && item.abnormalFlags !== '无明显异常' && item.abnormalFlags !== '未见明显异常'),
    note: item.resultSummary,
    abnormalFlags: item.abnormalFlags,
    source: item.source || 'LAB_DOCTOR_ENTRY',
    sourceLabel: item.sourceLabel || '检验医生录入',
    summary: item.resultSummary,
    doctorInterpretation: item.doctorInterpretation,
    aiInterpretation: item.aiInterpretation,
    labNo: item.labNo || '',
  }
}

async function loadReports() {
  const [examList, labList] = await Promise.all([
    getExamResultList().catch(() => []),
    getLabResultList().catch(() => []),
  ])
  reports.value = [
    ...examList.map(mapExamReport),
    ...labList.map(mapLabReport),
  ]
    .sort((a, b) => new Date(b.date || 0).getTime() - new Date(a.date || 0).getTime())
}

async function openReport(report: any) {
  if (!report.id) return
  try {
    if (report.resultType === 'LAB') {
      const detail = await getLabResultDetail(report.id)
      if (!detail) return
      selectedReport.value = {
        resultTypeLabel: '检验结果',
        reportNo: detail.labNo || '',
        itemType: detail.sampleType || detail.labItemName || '',
        abnormalFlags: detail.abnormalFlags || '',
        sourceLabel: detail.sourceLabel || '检验医生录入',
        summary: detail.resultSummary || '',
        doctorInterpretation: detail.doctorInterpretation || '',
        aiInterpretation: detail.aiInterpretation || '',
      }
    } else {
      const detail = await getExamResultDetail(report.id)
      if (!detail) return
      selectedReport.value = {
        resultTypeLabel: '检查结果',
        reportNo: detail.examNo || '',
        itemType: detail.examItem || '',
        abnormalFlags: detail.abnormalFlags || '',
        sourceLabel: detail.sourceLabel || '检查医生录入',
        summary: detail.summary || '',
        doctorInterpretation: detail.doctorInterpretation || '',
        aiInterpretation: detail.aiInterpretation || '',
      }
    }
    // 数据加载完成后再打开弹窗
    detailOpen.value = true
  } catch {
    /* 详情加载失败时保持页面可用 */
  }
}

async function retryLoad() {
  error.value = false
  loading.value = true
  try {
    await loadReports()
    loading.value = false
  } catch {
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await loadReports()
    loading.value = false
  } catch {
    loading.value = false
    error.value = true
  }
})
</script>

<style scoped>
.report-list { display: flex; flex-direction: column; gap: var(--gap-md); }
.report-card {
  width: 100%;
  text-align: left;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  transition: border-color 0.15s;
  cursor: pointer;
}
.report-card:hover { border-color: var(--muted); }
.report-card.abnormal { border-color: color-mix(in oklch, var(--danger) 20%, transparent); }
.report-head { display: flex; align-items: flex-start; justify-content: space-between; gap: var(--gap-md); margin-bottom: var(--gap-md); }
.report-head-left { display: flex; flex-direction: column; gap: 2px; }
.name-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.report-name { font-weight: 700; font-size: 16px; color: var(--fg); }
.type-pill { padding: 3px 8px; border-radius: 999px; background: var(--accent-bg); color: var(--accent); font-size: 12px; }
.report-meta { font-size: 13px; color: var(--muted); }
.test-summary { font-size: 12px; color: var(--muted); margin-bottom: var(--gap-sm); padding-left: 2px; }
.report-note { margin-top: var(--gap-md); padding: 10px 14px; background: var(--accent-bg); border-radius: var(--radius); font-size: 13px; color: var(--fg); line-height: 1.5; }
:deep(.report-dialog .el-dialog__body) { padding: 20px; }
.detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--gap-md); }
.detail-grid span { display: block; color: var(--muted); font-size: 12px; margin-bottom: 4px; }
.detail-grid p { margin: 0; line-height: 1.6; font-size: 14px; }
.state-error { text-align: center; padding: 60px var(--gap-lg); display: flex; flex-direction: column; align-items: center; gap: var(--gap-md); background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); }
.state-error p { color: var(--muted); font-size: 14px; }
.state-empty { text-align: center; padding: 60px 0; color: var(--muted); font-size: 14px; display: flex; flex-direction: column; align-items: center; gap: var(--gap-md); }
.loading-shell { display: flex; flex-direction: column; gap: var(--gap-lg); }
.sk-line, .sk-box { border-radius: 6px; background: linear-gradient(90deg,var(--fg-soft) 25%,var(--border) 50%,var(--fg-soft) 75%); background-size: 200% 100%; animation: shimmer 1.4s ease-in-out infinite; }
.sk-line { height: 14px; }
.sk-box { border-radius: var(--radius-lg); }
.h-120 { height: 120px; }
.h-100 { height: 100px; }
.w-60 { width: 60%; }
.w-40 { width: 40%; }
@keyframes shimmer { 0% { background-position: 200% 0; } 100% { background-position: -200% 0; } }
@media (max-width: 640px) {
  .report-card { padding: var(--gap-md); }
  .report-head { flex-direction: column; gap: var(--gap-sm); }
  .detail-grid { grid-template-columns: 1fr; }
  :deep(.report-dialog .el-dialog__body) { padding: 16px; }
}
</style>
