<template>
  <div>
    <div class="content-header fade-in">
      <h2>检验管理</h2>
      <p>检验录入结果列表</p>
    </div>

    <div class="section-card mb-md">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="lt-search" class="visually-hidden">搜索患者</label>
          <input id="lt-search" type="text" class="search-input" v-model="searchQuery" placeholder="搜索患者姓名…" />
        </div>
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="order-count">共 {{ filteredOrders.length }} 项</span>
      </div>
    </div>

    <div v-if="filteredOrders.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>
      <h3>暂无检验记录</h3>
      <p>尚无检验录入结果</p>
    </div>

    <div v-else v-for="o in filteredOrders" :key="o.orderId" class="section-card mb-sm">
      <div class="lt-header">
        <div class="lt-info">
          <strong class="lt-patient">{{ o.patientName }}</strong>
          <span class="badge badge-info">检验</span>
          <span>{{ o.labItemName }}</span>
        </div>
        <div class="lt-meta">
          <span class="lt-date">{{ formatTime(o.createdAt) }}</span>
          <span class="status-tag" :class="labStatusClass(o.status)">{{ labStatusLabel(o.status) }}</span>
        </div>
      </div>
      <div v-if="o.status === 'COMPLETED'" class="lt-result">
        <p>已完成</p>
      </div>
      <div v-else-if="o.status === 'PROCESSING'" class="lt-no-result">
        <span>检验进行中</span>
        <router-link :to="'/orders/' + o.orderId + '/result'" class="btn btn-sm btn-primary">继续录入</router-link>
      </div>
      <div v-else class="lt-no-result">
        <span>未录入结果</span>
        <button class="btn btn-sm btn-outline" @click="markCompleted(o.orderId)">标记完成</button>
      </div>
      <div class="lt-actions">
        <router-link v-if="o.status === 'PENDING'" :to="'/orders/' + o.orderId + '/result'" class="btn btn-sm btn-primary">录入结果</router-link>
        <router-link v-else-if="o.status === 'PROCESSING'" :to="'/orders/' + o.orderId + '/result'" class="btn btn-sm btn-outline">继续录入</router-link>
        <router-link v-else :to="'/lab-test-detail/' + o.orderId" class="btn btn-sm btn-ghost">查看详情</router-link>
      </div>
      <div v-if="o.remark" class="lt-notes">备注：{{ o.remark }}</div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const { fetchLabDoctorOrders, completeLabOrder } = useDoctorOrder()

const searchQuery = ref('')
const activeTab = ref('all')
const orders = ref([])

const tabs = [
  { key: 'all', label: '全部' },
  { key: 'completed', label: '已录入' },
  { key: 'pending', label: '待录入' },
]

onMounted(async () => {
  try {
    const res = await fetchLabDoctorOrders()
    orders.value = res
  } catch (e) {
    console.error('加载检验记录失败', e)
  }
})

const filteredOrders = computed(() => {
  let list = orders.value
  if (activeTab.value !== 'all') {
    list = list.filter(o => o.status === activeTab.value.toUpperCase())
  }
  if (searchQuery.value) {
    const q = searchQuery.value
    list = list.filter(o => o.patientName.includes(q))
  }
  return list
})

function labStatusClass(s) {
  const map = { PENDING: 'wait', PROCESSING: 'treating', COMPLETED: 'done' }
  return map[s] || ''
}
function labStatusLabel(s) {
  const map = { PENDING: '待检验', PROCESSING: '检验中', COMPLETED: '已录入' }
  return map[s] || s
}

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getMonth()+1}/${d.getDate()} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}

async function markCompleted(id) {
  try {
    await completeLabOrder({
      orderId: id,
      resultSummary: '已完成（未填写详情）',
      abnormalFlags: '',
      doctorInterpretation: '',
      aiInterpretation: '',
    })
    const res = await fetchLabDoctorOrders()
    orders.value = res
  } catch (e) {
    console.error('标记完成失败', e)
  }
}
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.mb-sm { margin-bottom: 8px; }

.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 160px; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 4px 12px; border-radius: 999px; font: 500 11px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }

.lt-header { display: flex; justify-content: space-between; align-items: center; padding: 12px 20px; flex-wrap: wrap; gap: 6px; }
.lt-info { display: flex; align-items: center; gap: 8px; font-size: 13px; flex-wrap: wrap; }
.lt-patient { font-size: 14px; }
.lt-meta { display: flex; align-items: center; gap: 10px; }
.lt-date { font: 400 11px/1 var(--font-body); color: var(--muted); }
.lt-result { padding: 0 20px 8px; }
.lt-result p { font: 400 13px/1.5 var(--font-body); background: var(--bg); padding: 10px 14px; border-radius: 8px; margin: 0; white-space: pre-wrap; }
.lt-no-result { padding: 0 20px 8px; font: 400 12px/1.4 var(--font-body); color: var(--muted); display: flex; align-items: center; gap: 10px; }
.lt-actions { padding: 0 20px 12px; }
.lt-notes { font: 400 11px/1.4 var(--font-body); color: var(--muted); padding: 0 20px 10px; }
</style>
