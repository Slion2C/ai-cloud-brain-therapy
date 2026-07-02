<template>
  <div>
    <div class="page-header">
      <h2>{{ isLabMode ? '检验结果录入' : '检查结果录入' }}</h2>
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
          <span class="item-name">{{ row.itemName || row.category }}</span>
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
          >开始{{ isLabMode ? '检验' : '检查' }}</el-button>
          <el-button
            v-else-if="row.status === 'PROCESSING'"
            size="small" type="warning" plain
            @click="$router.push('/orders/' + row.orderId + '/result')"
          >继续录入</el-button>
          <el-button
            v-else-if="row.status === 'COMPLETED'"
            size="small" link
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
import { getDoctorInfo } from '@/api/client'
import type { ExamDoctorOrder, LabDoctorOrder } from '@/types'

const {
  fetchExamDoctorOrders, fetchLabDoctorOrders,
  startExamOrder, startLabOrder,
} = useDoctorOrder()

const doctorInfo = getDoctorInfo()
const isLabMode = computed(() => doctorInfo?.roleId === 'lab')

const loading = ref(false)
const keyword = ref('')
const activeTab = ref('PENDING')

// Per-tab cache: each tab fetches its own data with status filter
const tabData = reactive<Record<string, (ExamDoctorOrder | LabDoctorOrder)[]>>({
  PENDING: [],
  PROCESSING: [],
  COMPLETED: [],
  ALL: [],
})

const countTabs = computed(() => [
  { key: 'PENDING',    label: '待检查',  count: tabData.PENDING.length },
  { key: 'PROCESSING', label: '检查中',   count: tabData.PROCESSING.length },
  { key: 'COMPLETED',  label: '已完成',   count: tabData.COMPLETED.length },
  { key: 'ALL',        label: '全部',     count: tabData.ALL.length },
])

// Filtered result applies keyword search on current tab's data
const filteredOrders = computed(() => {
  let list = tabData[activeTab.value]
  if (keyword.value.trim()) {
    const kw = keyword.value.trim().toLowerCase()
    list = list.filter(o =>
      (o.patientName || '').toLowerCase().includes(kw) ||
      ((o as ExamDoctorOrder).itemName || (o as LabDoctorOrder).itemName || '').toLowerCase().includes(kw) ||
      (o.orderNo || '').toLowerCase().includes(kw)
    )
  }
  return list
})

const emptyDesc = computed(() => {
  if (keyword.value.trim()) return '未找到匹配的申请，请尝试其他关键词'
  const map: Record<string, string> = {
    PENDING: isLabMode.value ? '暂无待处理的检验申请' : '暂无待处理的检查申请',
    PROCESSING: isLabMode.value ? '暂无进行中的检验' : '暂无进行中的检查',
    COMPLETED: '暂无已完成记录',
    ALL: isLabMode.value ? '暂无检验申请记录' : '暂无检查申请记录',
  }
  return map[activeTab.value] || '暂无数据'
})

function statusType(s: string): string {
  const map: Record<string, string> = { PENDING: 'info', PROCESSING: 'warning', COMPLETED: 'success' }
  return map[s] || 'info'
}

function statusLabel(s: string): string {
  const map: Record<string, string> = {
    PENDING: isLabMode.value ? '待检验' : '待检查',
    PROCESSING: isLabMode.value ? '检验中' : '检查中',
    COMPLETED: '已完成',
  }
  return map[s] || s
}

function fmtTime(t: string): string {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

let searchTimer: ReturnType<typeof setTimeout> | null = null
function onSearchInput() {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => loadOrders(), 300)
}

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
  const fetcher = isLabMode.value ? fetchLabDoctorOrders : fetchExamDoctorOrders
  return fetcher(params)
    .then(res => { tabData[status] = res })
    .catch(e => { console.error('加载申请失败', e); tabData[status] = [] })
    .finally(() => { loading.value = false })
}

function loadOrders() {
  const kw = keyword.value.trim()
  if (kw) {
    loadTab(activeTab.value, kw)
  } else {
    // Fetch each status separately, then compose ALL from merge
    loading.value = true
    const fetcher = isLabMode.value ? fetchLabDoctorOrders : fetchExamDoctorOrders
    Promise.all([
      fetcher({ status: 'PENDING' }),
      fetcher({ status: 'PROCESSING' }),
      fetcher({ status: 'COMPLETED' }),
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

async function handleStart(order: ExamDoctorOrder | LabDoctorOrder) {
  try {
    if (isLabMode.value) {
      await startLabOrder(order.orderId)
    } else {
      await startExamOrder(order.orderId)
    }
    ElMessage.success(isLabMode.value ? '已开始检验' : '已开始检查')
    order.status = 'PROCESSING'
    // After status change, refresh affected tabs
    loadTab('PENDING')
    loadTab('PROCESSING')
    loadTab('ALL').then(() => fillTabsFromAll())
  } catch (e: any) {
    ElMessage.error(e.message || '操作失败')
  }
}

onMounted(loadOrders)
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

/* ── Table misc ── */
.time-text {
  font-size: 12px;
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
}
.patient-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.patient-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--el-color-primary-light-8, #e8f4f8);
  color: var(--el-color-primary, #409eff);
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
  color: var(--el-text-color-secondary, #909399);
  background: var(--el-fill-color-light, #f5f7fa);
  padding: 2px 6px;
  border-radius: 4px;
}
.dept-text {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
}
.diagnosis-text {
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  display: block;
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
}
.action-col :deep(.cell) {
  padding-left: 0;
  display: flex;
  gap: 8px;
}
</style>
