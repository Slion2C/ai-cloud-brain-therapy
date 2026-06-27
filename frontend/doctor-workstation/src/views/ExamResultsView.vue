<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查结果</h2>
      <p>影像检查结果查看</p>
    </div>

    <!-- Patient filter -->
    <div class="section-card mb-md">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="exam-result-search" class="visually-hidden">搜索患者</label>
          <input id="exam-result-search" type="text" class="search-input" v-model="searchQuery" placeholder="搜索患者姓名…" />
        </div>
        <span class="order-count">共 {{ filteredOrders.length }} 条检查结果</span>
      </div>
    </div>

    <div v-if="filteredOrders.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>
      <h3>暂无检查结果</h3>
      <p>尚无已完成的检查报告</p>
    </div>

    <div v-else v-for="o in filteredOrders" :key="o.orderId" class="section-card mb-sm result-card">
      <div class="result-header">
        <div class="result-patient">
          <strong>{{ o.patientName }}</strong>
          <span class="badge badge-accent">影像</span>
        </div>
        <span class="result-date">{{ formatDate(o.completedAt) }}</span>
      </div>
      <div class="result-body">
        <p class="result-text">{{ o.resultSummary }}</p>
      </div>
      <!-- notes not available in API response -->
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const { fetchDoctorExamResults } = useDoctorOrder()

const searchQuery = ref('')
const orders = ref([])
const loading = ref(false)

onMounted(async () => {
  loading.value = true
  try {
    orders.value = await fetchDoctorExamResults()
  } catch (e) {
    console.error('加载检查结果失败', e)
  } finally {
    loading.value = false
  }
})

const filteredOrders = computed(() => {
  if (!searchQuery.value) return orders.value
  const q = searchQuery.value
  return orders.value.filter(o => o.patientName.includes(q))
})

function formatDate(dateStr) {
  if (!dateStr) return ''
  const d = new Date(dateStr)
  return `${d.getMonth()+1}月${d.getDate()}日 ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); white-space: nowrap; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
.result-card { padding: 16px 20px; }
.result-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }
.result-patient { display: flex; align-items: center; gap: 8px; }
.result-date { font: 400 12px/1 var(--font-body); color: var(--muted); }
.result-body { background: var(--bg); padding: 12px 14px; border-radius: 8px; margin-bottom: 6px; }
.result-text { font: 400 13px/1.5 var(--font-body); color: var(--fg); margin: 0; white-space: pre-wrap; }
.result-notes { font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.notes-label { color: var(--muted); }
.mb-sm { margin-bottom: 8px; }
</style>
