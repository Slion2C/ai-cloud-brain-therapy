<template>
  <div>
    <div class="page-header">
      <h2>检验管理</h2>
    </div>

    <div class="filter-bar">
      <div class="filter-bar__row">
        <el-input v-model="searchQuery" placeholder="搜索患者姓名" clearable style="width:240px" @input="onSearchInput" />
        <span class="filter-bar__count">{{ filteredOrders.length }} 项</span>
      </div>
      <div class="filter-bar__tabs">
        <button
          class="filter-tab"
          :class="{ active: activeTab === 'all' }"
          @click="activeTab = 'all'"
        >全部</button>
        <button
          v-for="t in countTabs"
          :key="t.key"
          class="filter-tab"
          :class="{ active: activeTab === t.key }"
          @click="activeTab = t.key"
        >
          {{ t.label }}
          <span class="filter-tab__badge">{{ t.count }}</span>
        </button>
      </div>
    </div>

    <el-table :data="filteredOrders" stripe v-loading="loading" style="width:100%">
      <el-table-column prop="patientName" label="患者" min-width="120" />
      <el-table-column prop="itemName" label="项目" min-width="140" />
      <el-table-column label="类型" width="80">
        <template #default>
          <el-tag size="small" effect="plain" type="primary">检验</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small" effect="plain">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="开单时间" width="150">
        <template #default="{ row }">
          <span class="time-cell">{{ fmtTime(row.createdAt) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130" class-name="action-col">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PENDING'"
            size="small" type="primary"
            @click="$router.push('/orders/' + row.orderId + '/result')"
          >录入结果</el-button>
          <el-button
            v-else-if="row.status === 'PROCESSING'"
            size="small" type="warning" plain
            @click="$router.push('/orders/' + row.orderId + '/result')"
          >继续录入</el-button>
          <el-button
            v-else size="small" link
            @click="$router.push('/lab-test-detail/' + row.orderId)"
          >查看详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!loading && filteredOrders.length === 0" description="暂无检验记录" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const { fetchLabDoctorOrders } = useDoctorOrder()

const searchQuery = ref('')
const activeTab = ref('all')
const orders = ref([])
const loading = ref(false)

const countTabs = computed(() => [
  { key: 'pending',    label: '待录入',  count: orders.value.filter(o => o.status === 'PENDING').length },
  { key: 'processing', label: '检验中',   count: orders.value.filter(o => o.status === 'PROCESSING').length },
  { key: 'completed',  label: '已录入',   count: orders.value.filter(o => o.status === 'COMPLETED').length },
])

const filteredOrders = computed(() => {
  let list = orders.value
  if (activeTab.value !== 'all') {
    list = list.filter(o => o.status === activeTab.value.toUpperCase())
  }
  if (searchQuery.value) {
    const q = searchQuery.value.toLowerCase()
    list = list.filter(o => (o.patientName || '').toLowerCase().includes(q))
  }
  return list
})

let searchTimer
function onSearchInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    loading.value = true
    fetchLabDoctorOrders()
      .then(res => { orders.value = res })
      .catch(e => { console.error('加载失败', e) })
      .finally(() => { loading.value = false })
  }, 200)
}

onMounted(async () => {
  loading.value = true
  try {
    orders.value = await fetchLabDoctorOrders()
  } catch (e) {
    console.error('加载检验记录失败', e)
  } finally {
    loading.value = false
  }
})

function statusType(s) {
  const map = { PENDING: 'info', PROCESSING: 'warning', COMPLETED: 'success' }
  return map[s] || 'info'
}
function statusLabel(s) {
  const map = { PENDING: '待检验', PROCESSING: '检验中', COMPLETED: '已录入' }
  return map[s] || s
}
function fmtTime(t) {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
</script>

<style scoped>
.page-header {
  margin-bottom: 20px;
}
.page-header h2 {
  font: 600 20px/1.3 var(--font-body, system-ui, sans-serif);
  margin: 0;
}

/* ── Filter bar ── */
.filter-bar {
  margin-bottom: 16px;
}
.filter-bar__row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}
.filter-bar__count {
  font: 400 12px/1 var(--font-body, system-ui, sans-serif);
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
  margin-left: auto;
  white-space: nowrap;
}
.filter-bar__tabs {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

/* ── Filter pill tabs ── */
.filter-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 14px;
  border-radius: 999px;
  font: 500 13px/1 var(--font-body, system-ui, sans-serif);
  border: 1px solid var(--el-border-color, oklch(89% 0.007 160));
  background: transparent;
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
  cursor: pointer;
  transition: all 0.15s ease;
  outline: none;
}
.filter-tab:hover {
  border-color: var(--el-color-primary, oklch(54% 0.12 160));
  color: var(--el-color-primary, oklch(54% 0.12 160));
}
.filter-tab.active {
  background: var(--el-color-primary-light-8, color-mix(in oklch, oklch(54% 0.12 160) 14%, transparent));
  color: var(--el-color-primary, oklch(54% 0.12 160));
  border-color: transparent;
}

/* ── Badge inside tab ── */
.filter-tab__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 16px;
  padding: 0 5px;
  border-radius: 8px;
  font: 600 10px/1 var(--font-mono, monospace);
  background: var(--el-color-primary-light-7, color-mix(in oklch, oklch(54% 0.12 160) 8%, transparent));
  color: var(--el-color-primary, oklch(54% 0.12 160));
}
.filter-tab:not(.active) .filter-tab__badge {
  background: var(--el-fill-color-light, oklch(93% 0.008 160));
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
}

/* ── Table cells ── */
.time-cell {
  font: 400 12px/1.3 var(--font-mono, monospace);
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
  white-space: nowrap;
}
.action-col :deep(.cell) {
  padding-left: 0;
  display: flex;
  gap: 8px;
}
</style>
