<template>
  <div>
    <div class="content-header fade-in">
      <div>
        <h2>检验结果</h2>
        <p>查看门诊医生开立的检验申请与结果回流。</p>
      </div>
      <router-link class="btn btn-outline" :to="backPath">{{ backLabel }}</router-link>
    </div>

    <div v-if="error" class="alert alert-danger mb-md" role="alert">
      <span>!</span><span>{{ error }}</span>
    </div>

    <div class="section-card mb-md">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="lab-result-search" class="visually-hidden">搜索检验结果</label>
          <input id="lab-result-search" type="text" class="search-input" v-model.trim="searchQuery" placeholder="搜索患者、项目、诊断或申请单号" />
        </div>
        <span class="order-count">共 {{ filteredResults.length }} 条检验申请</span>
      </div>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>正在加载检验结果...</h3>
    </div>

    <div v-else-if="filteredResults.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>
      <h3>暂无检验结果</h3>
      <p>当前筛选条件下没有检验申请或结果。</p>
    </div>

    <div v-else class="result-list">
      <section v-for="item in filteredResults" :key="item.orderId" class="section-card result-card">
        <div class="result-header">
          <div>
            <div class="result-title">
              <strong>{{ item.patientName }}</strong>
              <span class="badge badge-info">{{ item.itemName }}</span>
              <span class="badge badge-neutral">{{ item.sampleType || '样本' }}</span>
              <span class="badge" :class="statusClass(item.orderStatus)">{{ statusLabel(item.orderStatus) }}</span>
            </div>
            <div class="result-meta">
              {{ item.orderNo }} · {{ item.category || '检验' }} · {{ formatDateTime(item.orderedAt) }}
            </div>
          </div>
          <span v-if="item.completedAt" class="result-date">完成：{{ formatDateTime(item.completedAt) }}</span>
        </div>

        <div class="detail-grid">
          <div class="detail-row"><span class="detail-label">申请诊断</span><span class="detail-value">{{ item.clinicalDiagnosis || '-' }}</span></div>
          <div class="detail-row"><span class="detail-label">申请目的</span><span class="detail-value">{{ item.purpose || '-' }}</span></div>
          <div class="detail-row"><span class="detail-label">结果摘要</span><span class="detail-value">{{ item.resultSummary || resultPlaceholder(item.orderStatus) }}</span></div>
          <div class="detail-row"><span class="detail-label">异常指标</span><span class="detail-value">{{ item.abnormalFlags || '-' }}</span></div>
          <div class="detail-row wide"><span class="detail-label">医生解读</span><span class="detail-value">{{ item.doctorInterpretation || '-' }}</span></div>
          <div class="detail-row wide"><span class="detail-label">AI 辅助解释</span><span class="detail-value">{{ item.aiInterpretation || '暂未生成 AI 辅助解释' }}</span></div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
const { fetchDoctorLabResults } = useDoctorOrder()

const route = useRoute()
const loading = ref(false)
const error = ref('')
const results = ref([])
const searchQuery = ref('')

const queryParams = computed(() => ({
  patientId: route.query.patientId || '',
  registrationId: route.query.registrationId || '',
}))
const backPath = computed(() => queryParams.value.registrationId
  ? `/patient-detail?registrationId=${queryParams.value.registrationId}`
  : '/patient-list')
const backLabel = computed(() => queryParams.value.registrationId ? '返回患者详情' : '返回患者列表')

const filteredResults = computed(() => {
  const keyword = searchQuery.value.toLowerCase()
  if (!keyword) return results.value
  return results.value.filter((item) => [
    item.patientName,
    item.orderNo,
    item.itemName,
    item.category,
    item.sampleType,
    item.clinicalDiagnosis,
    item.resultSummary,
  ].some((value) => String(value || '').toLowerCase().includes(keyword)))
})

async function loadResults() {
  loading.value = true
  error.value = ''
  try {
    results.value = await fetchDoctorLabResults(queryParams.value)
  } catch (err) {
    error.value = err.message || '检验结果加载失败'
    results.value = []
  } finally {
    loading.value = false
  }
}

function statusLabel(status) {
  return {
    PENDING: '待处理',
    PROCESSING: '检验中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
  }[status] || status || '-'
}

function statusClass(status) {
  return {
    PENDING: 'badge-warning',
    PROCESSING: 'badge-info',
    COMPLETED: 'badge-success',
    CANCELLED: 'badge-neutral',
  }[status] || 'badge-neutral'
}

function resultPlaceholder(status) {
  if (status === 'PENDING') return '检验申请待处理，暂无结果'
  if (status === 'PROCESSING') return '检验进行中，暂无结果'
  if (status === 'CANCELLED') return '检验申请已取消'
  return '暂无结果'
}

function formatDateTime(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 16)
}

onMounted(loadResults)
watch(() => [route.query.patientId, route.query.registrationId], loadResults)
</script>

<style scoped>
.content-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 220px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); white-space: nowrap; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
.result-list { display: grid; gap: 12px; }
.result-card { padding: 16px 20px; }
.result-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; margin-bottom: 14px; }
.result-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.result-meta, .result-date { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 4px; }
.detail-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 20px; border-top: 1px solid var(--border); }
.detail-row { display: grid; grid-template-columns: 96px 1fr; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.detail-row.wide { grid-column: 1 / -1; }
.detail-label { color: var(--muted); font: 400 13px/1.5 var(--font-body); }
.detail-value { font: 400 13px/1.6 var(--font-body); color: var(--fg); white-space: pre-wrap; }
@media (max-width: 720px) {
  .detail-grid { grid-template-columns: 1fr; }
  .result-header { flex-direction: column; }
}
</style>
