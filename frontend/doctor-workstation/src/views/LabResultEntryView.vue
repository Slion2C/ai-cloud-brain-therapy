<template>
  <div>
    <div class="page-header">
      <h2>检验结果录入</h2>
    </div>

    <div class="filter-bar">
      <div class="filter-bar__row">
        <el-input v-model="keyword" placeholder="搜索患者姓名 / 项目名称" clearable style="width:240px" @input="onSearchInput" />
        <span class="filter-bar__count">{{ filteredOrders.length }} 项</span>
      </div>
      <div class="filter-bar__tabs">
        <button
          v-for="t in countTabs"
          :key="t.key"
          class="filter-tab"
          :class="{ active: activeTab === t.key }"
          @click="switchTab(t.key)"
        >
          {{ t.label }}
          <span class="filter-tab__badge">{{ t.count }}</span>
        </button>
      </div>
    </div>

    <el-table :data="filteredOrders" stripe v-loading="loading" style="width:100%">
      <el-table-column label="患者" min-width="120">
        <template #default="{ row }">
          <div class="patient-cell">
            <span class="patient-avatar">{{ (row.patientName || '?')[0] }}</span>
            <span>{{ row.patientName }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="项目" min-width="140">
        <template #default="{ row }">
          <span class="item-name">{{ row.itemName }}</span>
        </template>
      </el-table-column>
      <el-table-column label="编号" width="150">
        <template #default="{ row }">
          <code class="order-no">{{ row.orderNo || '—' }}</code>
        </template>
      </el-table-column>
      <el-table-column label="科室" width="100">
        <template #default="{ row }">
          <span class="dept-text">{{ row.departmentName || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="临床诊断" min-width="140">
        <template #default="{ row }">
          <span class="diagnosis-text" :title="row.clinicalDiagnosis">{{ row.clinicalDiagnosis || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small" effect="plain">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="开单时间" width="150">
        <template #default="{ row }">
          <span class="time-text">{{ fmtTime(row.createdAt) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130" class-name="action-col">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PENDING'"
            size="small" type="primary"
            @click="handleStart(row)"
          >开始检验</el-button>
          <el-button
            v-else-if="row.status === 'PROCESSING'"
            size="small" type="warning" plain
            @click="$router.push('/orders/' + row.orderId + '/result')"
          >继续录入</el-button>
          <el-button
            v-else size="small" link
            @click="$router.push('/orders/' + row.orderId + '/result')"
          >查看详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!loading && filteredOrders.length === 0" :description="emptyDesc" />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import type { LabDoctorOrder } from '@/types'

const { fetchLabDoctorOrders, startLabOrder } = useDoctorOrder()

const loading = ref(false)
const keyword = ref('')
const activeTab = ref('PENDING')

const tabData = reactive<Record<string, LabDoctorOrder[]>>({
  PENDING: [],
  PROCESSING: [],
  COMPLETED: [],
  ALL: [],
})

const countTabs = computed(() => [
  { key: 'PENDING',    label: '待检验',  count: tabData.PENDING.length },
  { key: 'PROCESSING', label: '检验中',   count: tabData.PROCESSING.length },
  { key: 'COMPLETED',  label: '已完成',   count: tabData.COMPLETED.length },
  { key: 'ALL',        label: '全部',     count: tabData.ALL.length },
])

const filteredOrders = computed(() => {
  let list = tabData[activeTab.value]
  if (keyword.value.trim()) {
    const kw = keyword.value.trim().toLowerCase()
    list = list.filter(o =>
      (o.patientName || '').toLowerCase().includes(kw) ||
      (o.itemName || '').toLowerCase().includes(kw) ||
      (o.orderNo || '').toLowerCase().includes(kw)
    )
  }
  return list
})

const emptyDesc = computed(() => {
  if (keyword.value.trim()) return '未找到匹配的申请，请尝试其他关键词'
  const map: Record<string, string> = {
    PENDING: '暂无待处理的检验申请',
    PROCESSING: '暂无进行中的检验',
    COMPLETED: '暂无已完成记录',
    ALL: '暂无检验申请记录',
  }
  return map[activeTab.value] || '暂无数据'
})

function switchTab(key: string) {
  activeTab.value = key
  if (tabData[key].length === 0 && !keyword.value.trim()) {
    loadTab(key)
  }
}

function loadTab(status: string, kw?: string) {
  const params: { status?: string; keyword?: string } = {}
  if (status !== 'ALL') params.status = status
  if (kw?.trim()) params.keyword = kw.trim()
  loading.value = true
  return fetchLabDoctorOrders(params)
    .then(res => { tabData[status] = res })
    .catch(e => { console.error('加载申请失败', e); tabData[status] = [] })
    .finally(() => { loading.value = false })
}

function loadOrders() {
  const kw = keyword.value.trim()
  if (kw) {
    loadTab(activeTab.value, kw)
  } else {
    loading.value = true
    Promise.all([
      fetchLabDoctorOrders({ status: 'PENDING' }),
      fetchLabDoctorOrders({ status: 'PROCESSING' }),
      fetchLabDoctorOrders({ status: 'COMPLETED' }),
    ]).then(([pending, processing, completed]) => {
      tabData.PENDING = pending || []
      tabData.PROCESSING = processing || []
      tabData.COMPLETED = completed || []
      tabData.ALL = [...tabData.PENDING, ...tabData.PROCESSING, ...tabData.COMPLETED]
    }).catch(e => {
      console.error('加载申请失败', e)
    }).finally(() => {
      loading.value = false
    })
  }
}

async function handleStart(order: LabDoctorOrder) {
  try {
    await startLabOrder(order.orderId)
    ElMessage.success('已开始检验')
    order.status = 'PROCESSING'
    loadTab('PENDING')
    loadTab('PROCESSING')
    Promise.all([
      fetchLabDoctorOrders({ status: 'PENDING' }),
      fetchLabDoctorOrders({ status: 'PROCESSING' }),
      fetchLabDoctorOrders({ status: 'COMPLETED' }),
    ]).then(([pending, processing, completed]) => {
      tabData.PENDING = pending || []
      tabData.PROCESSING = processing || []
      tabData.COMPLETED = completed || []
      tabData.ALL = [...tabData.PENDING, ...tabData.PROCESSING, ...tabData.COMPLETED]
    })
  } catch (e: any) {
    ElMessage.error(e.message || '操作失败')
  }
}

let searchTimer: ReturnType<typeof setTimeout> | null = null
function onSearchInput() {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => loadOrders(), 300)
}

onMounted(loadOrders)

function statusType(s: string): string {
  const map: Record<string, string> = { PENDING: 'info', PROCESSING: 'warning', COMPLETED: 'success' }
  return map[s] || 'info'
}
function statusLabel(s: string): string {
  const map: Record<string, string> = { PENDING: '待检验', PROCESSING: '检验中', COMPLETED: '已完成' }
  return map[s] || s
}
function fmtTime(t: string): string {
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
.patient-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.patient-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--el-color-primary-light-8);
  color: var(--el-color-primary);
  display: grid;
  place-items: center;
  font: 600 12px/1 system-ui, sans-serif;
  flex-shrink: 0;
}
.item-name {
  font-weight: 500;
}
.order-no {
  font: 400 11px/1.3 var(--font-mono, monospace);
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  padding: 2px 6px;
  border-radius: 4px;
}
.dept-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.diagnosis-text {
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  display: block;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.time-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.action-col :deep(.cell) {
  padding-left: 0;
  display: flex;
  gap: 8px;
}
</style>
