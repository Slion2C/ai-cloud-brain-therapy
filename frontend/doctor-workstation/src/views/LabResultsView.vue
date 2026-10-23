<template>
  <div>
    <div class="content-header fade-in page-heading">
      <div>
        <h2>检验结果</h2>
        <p>检验结果查看</p>
      </div>
      <div class="page-actions">
        <button type="button" class="btn btn-secondary" @click="goBack">返回上一页</button>
        <router-link :to="continueExamTo" class="btn btn-outline">继续开检查</router-link>
        <router-link :to="continueLabTo" class="btn btn-primary">继续开检验</router-link>
        <router-link to="/orders" class="btn btn-outline">检查 / 检验列表</router-link>
      </div>
    </div>

    <div class="section-card mb-md">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="lab-result-search" class="visually-hidden">搜索患者</label>
          <input id="lab-result-search" type="text" class="search-input" v-model="searchQuery" placeholder="搜索患者姓名…" />
        </div>
        <span class="order-count">共 {{ filteredOrders.length }} 条检验结果</span>
      </div>
    </div>

    <div v-if="filteredOrders.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>
      <h3>暂无检验结果</h3>
      <p>尚无已完成的检验报告</p>
    </div>

    <div v-else v-for="o in filteredOrders" :key="o.orderId" class="section-card mb-sm result-card">
      <div class="result-header">
        <div class="result-patient">
          <strong>{{ o.patientName }}</strong>
          <span class="badge badge-info">{{ labItemName(o) }}</span>
        </div>
        <span class="result-date">{{ formatDate(o.completedAt) }}</span>
      </div>
      <div class="result-meta">
        <span>检验项目：{{ labItemName(o) }}</span>
        <span v-if="o.orderNo">检验单号：{{ o.orderNo }}</span>
        <span v-if="o.sampleType">标本：{{ o.sampleType }}</span>
        <span>状态：{{ resultStatus(o) }}</span>
      </div>
      <div class="result-body">
        <span class="result-label">检验结论</span>
        <p class="result-text">{{ resultText(o) }}</p>
      </div>
      <div v-if="o.abnormalFlags" class="result-notes">
        <span class="notes-label">异常标记：</span>{{ o.abnormalFlags }}
      </div>
      <div v-if="o.doctorInterpretation" class="result-notes">
        <span class="notes-label">医生解读：</span>{{ o.doctorInterpretation }}
      </div>
      <div v-if="!o.abnormalFlags && !o.doctorInterpretation" class="result-notes">
        <span class="notes-label">备注：</span>—
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const { fetchDoctorLabResults } = useDoctorOrder()
const route = useRoute()
const router = useRouter()

const searchQuery = ref('')
const results = ref([])

onMounted(async () => {
  try {
    const res = await fetchDoctorLabResults({
      patientId: route.query.patientId,
      registrationId: route.query.registrationId,
    })
    results.value = res
  } catch (e) {
    console.error('加载检验结果失败', e)
  }
})

const filteredOrders = computed(() => {
  if (!searchQuery.value) return results.value
  const q = searchQuery.value.trim().toLowerCase()
  return results.value.filter(o => [o.patientName, labItemName(o), o.orderNo].some(value => String(value || '').toLowerCase().includes(q)))
})

const patientContextQuery = computed(() => {
  const query = {}
  if (route.query.patientId) query.patientId = String(route.query.patientId)
  if (route.query.registrationId) query.registrationId = String(route.query.registrationId)
  return query
})
const continueExamTo = computed(() => ({ path: '/orders/exam/create', query: patientContextQuery.value }))
const continueLabTo = computed(() => ({ path: '/orders/lab/create', query: patientContextQuery.value }))

function goBack() {
  if (window.history.length > 1) router.back()
  else router.push({ path: '/orders', query: patientContextQuery.value })
}

function formatDate(dateStr) {
  if (!dateStr) return ''
  const d = new Date(dateStr)
  return `${d.getMonth()+1}月${d.getDate()}日 ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}

function labItemName(order) {
  return order.itemName || order.labItemName || '检验项目'
}

function resultText(order) {
  const text = order.resultSummary || order.summary || order.doctorInterpretation || order.aiInterpretation
  if (text) return text
  const status = order.orderStatus || order.status
  if (status === 'PENDING') return '待完成，检验尚未开始。'
  if (status === 'PROCESSING') return '检验进行中，结果尚未返回。'
  return '已完成，暂无文字摘要。'
}

function resultStatus(order) {
  const status = order.orderStatus || order.status
  if (status === 'COMPLETED') return '已完成'
  if (status === 'PROCESSING') return '进行中'
  if (status === 'PENDING') return '待完成'
  return status || '—'
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.page-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.page-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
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
.result-meta { display: flex; flex-wrap: wrap; gap: 12px; margin: -2px 0 10px; font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.result-body { background: var(--bg); padding: 12px 14px; border-radius: 8px; margin-bottom: 6px; }
.result-label { display: block; margin-bottom: 4px; font: 500 12px/1.3 var(--font-body); color: var(--muted); }
.result-text { font: 400 13px/1.5 var(--font-body); color: var(--fg); margin: 0; white-space: pre-wrap; }
.result-notes { font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.notes-label { color: var(--muted); }
.mb-sm { margin-bottom: 8px; }
@media (max-width: 640px) {
  .page-heading { align-items: flex-start; flex-direction: column; }
  .page-actions { width: 100%; }
}
</style>
