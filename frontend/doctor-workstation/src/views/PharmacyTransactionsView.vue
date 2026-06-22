<template>
  <div>
    <div class="content-header fade-in">
      <h2>交易记录</h2>
      <p>查看发药、退药和库存调整流水。</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button
            v-for="tab in filterTabs"
            :key="tab.key"
            class="filter-tab"
            :class="{ active: activeTab === tab.key }"
            @click="changeTab(tab.key)"
          >
            {{ tab.label }}
          </button>
        </div>
        <span class="tx-count">共 {{ transactions.length }} 条</span>
      </div>

      <div v-if="error" class="state-box error-box">
        <h3>加载失败</h3>
        <p>{{ error }}</p>
      </div>

      <div v-else-if="transactions.length === 0" class="state-box">
        <h3>暂无交易记录</h3>
      </div>

      <div v-else class="table-wrapper">
        <el-table :data="transactions" stripe style="width: 100%">
          <el-table-column label="时间" width="150">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="类型" width="100">
            <template #default="{ row }">
              <el-tag :type="txTagType(row.transactionType)" size="small">{{ txLabel(row.transactionType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="药品" min-width="200">
            <template #default="{ row }">{{ row.drugName }} · {{ row.specification }}</template>
          </el-table-column>
          <el-table-column prop="quantity" label="数量" width="70" />
          <el-table-column label="库存变化" width="140">
            <template #default="{ row }">{{ row.beforeStock }} → {{ row.afterStock }}</template>
          </el-table-column>
          <el-table-column prop="patientName" label="患者" width="100" />
          <el-table-column prop="operatorName" label="操作人" width="100" />
          <el-table-column prop="remark" label="备注" min-width="120" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { onMounted, ref } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'
const { fetchPharmacyTransactions } = useDoctorPharmacy()

const activeTab = ref('ALL')
const transactions = ref([])
const error = ref('')

const filterTabs = [
  { key: 'ALL', label: '全部' },
  { key: 'DISPENSE', label: '发药' },
  { key: 'RETURN', label: '退药' },
  { key: 'ADJUST', label: '库存调整' },
]

async function loadTransactions() {
  error.value = ''
  try {
    transactions.value = await fetchPharmacyTransactions(activeTab.value)
  } catch (err) {
    error.value = err.message || '交易记录加载失败'
  }
}

function changeTab(type) {
  activeTab.value = type
  loadTransactions()
}

function txTagType(type) {
  return { DISPENSE: 'success', RETURN: 'warning', ADJUST: 'info' }[type] || 'info'
}

function txLabel(type) {
  return { DISPENSE: '发药', RETURN: '退药', ADJUST: '库存调整' }[type] || type
}

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

onMounted(loadTransactions)
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.tx-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.time-cell { font: 400 12px/1.3 var(--font-mono, monospace); color: var(--muted); white-space: nowrap; }
.error-box { border-color: var(--danger-soft); }
</style>
