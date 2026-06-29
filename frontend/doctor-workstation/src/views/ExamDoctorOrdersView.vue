<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查申请</h2>
      <p>待处理的检查与检验申请</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="order-count">共 {{ filteredOrders.length }} 项</span>
      </div>

      <div v-if="filteredOrders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无待处理申请</h3>
        <p>当前没有待处理的检查或检验申请</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>项目</th>
              <th>类型</th>
              <th>开单时间</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in filteredOrders" :key="o.orderId">
              <td><strong>{{ o.patientName }}</strong></td>
              <td>{{ o.examItemName }}</td>
              <td><span class="badge badge-accent">影像</span></td>
              <td class="time-cell">{{ formatTime(o.createdAt) }}</td>
              <td><span class="status-tag" :class="examStatusClass(o.status)">{{ examStatusLabel(o.status) }}</span></td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const { fetchExamDoctorOrders } = useDoctorOrder()

const activeTab = ref('all')
const orders = ref([])
const loading = ref(false)

const tabs = [
  { key: 'all', label: '全部' },
  { key: 'pending', label: '待处理' },
  { key: 'completed', label: '已完成' },
]

const filteredOrders = computed(() => {
  if (activeTab.value === 'all') return orders.value
  const statusMap = { pending: 'PENDING', completed: 'COMPLETED' }
  return orders.value.filter(o => o.status === statusMap[activeTab.value])
})

onMounted(async () => {
  loading.value = true
  try {
    orders.value = await fetchExamDoctorOrders()
  } catch (e) {
    console.error('加载检查申请失败', e)
  } finally {
    loading.value = false
  }
})

function examStatusClass(s) {
  const map = { PENDING: 'wait', PROCESSING: 'treating', COMPLETED: 'done' }
  return map[s] || ''
}
function examStatusLabel(s) {
  const map = { PENDING: '待检查', PROCESSING: '检查中', COMPLETED: '已完成' }
  return map[s] || s
}

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getMonth()+1}/${d.getDate()} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.time-cell { font: 400 12px/1.3 var(--font-mono, monospace); color: var(--muted); }
</style>
