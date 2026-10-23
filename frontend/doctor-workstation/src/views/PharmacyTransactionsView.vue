<template>
  <div>
    <div class="content-header fade-in">
      <h2>交易记录</h2>
      <p>药品出入库与发药退药记录</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in filterTabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="tx-count">共 {{ filteredTransactions.length }} 条</span>
      </div>

      <div v-if="loading" class="state-box">
        <div class="spinner"></div>
        <h3>加载中...</h3>
        <p>正在获取交易记录</p>
      </div>

      <div v-else-if="filteredTransactions.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><path d="M3 5h14M3 12h14M3 19h10"/><circle cx="17" cy="17" r="3"/><path d="M19 17h-4"/></svg>
        <h3>暂无交易记录</h3>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>时间</th>
              <th>类型</th>
              <th>药品</th>
              <th>数量</th>
              <th>患者</th>
              <th>操作人</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="tx in filteredTransactions" :key="tx.id">
              <td class="time-cell">{{ formatTime(tx.time) }}</td>
              <td><span class="badge" :class="txClass(tx.type)">{{ tx.type }}</span></td>
              <td>{{ tx.drug }}</td>
              <td>{{ tx.qty }}</td>
              <td>{{ tx.patient }}</td>
              <td>{{ tx.operator }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

const { fetchPharmacyTransactions } = useDoctorPharmacy()

const loading = ref(false)
const transactions = ref([])
const activeTab = ref('all')

const filterTabs = [
  { key: 'all', label: '全部' },
  { key: '发药', label: '发药' },
  { key: '退药', label: '退药' },
  { key: '入库', label: '入库' },
]

const filteredTransactions = computed(() => {
  if (activeTab.value === 'all') return transactions.value
  return transactions.value.filter(tx => tx.type === activeTab.value)
})

function txClass(type) {
  return { 发药: 'badge-success', 退药: 'badge-warning', 入库: 'badge-info' }[type] || ''
}

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getMonth()+1}/${d.getDate()} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}

function mapTxType(apiType) {
  const map = { DISPENSE: '发药', RETURN: '退药', ADJUST: '入库' }
  return map[apiType] || apiType
}

onMounted(async () => {
  loading.value = true
  try {
    const data = await fetchPharmacyTransactions()
    transactions.value = (data || []).map(tx => ({
      id: tx.transactionId,
      type: mapTxType(tx.transactionType),
      drug: tx.drugName,
      qty: tx.quantity,
      patient: tx.patientName,
      operator: tx.operatorName,
      time: tx.createdAt,
    }))
  } catch (e) {
    console.error('获取交易记录失败', e)
    transactions.value = []
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.tx-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.time-cell { font: 400 12px/1.3 var(--font-mono, monospace); color: var(--muted); white-space: nowrap; }
</style>
