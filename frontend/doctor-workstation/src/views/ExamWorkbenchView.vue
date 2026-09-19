<template>
  <div>
    <div class="page-header">
      <h2>检查工作台</h2>
      <p class="page-subtitle">按状态处理检查订单：开始、录入、查看</p>
    </div>

    <div class="filter-bar">
      <div class="filter-bar__row">
        <el-input
          v-model="keyword"
          placeholder="搜索患者姓名 / 项目名称 / 订单号"
          clearable
          style="width:280px"
          @input="onSearchInput"
        />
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
      <el-table-column label="检查项目" min-width="140">
        <template #default="{ row }">
          <span class="item-name">{{ row.itemName || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="订单号" width="150">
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
      <el-table-column label="操作" width="120" class-name="action-col">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PENDING'"
            size="small" type="primary"
            :loading="startingId === row.orderId"
            @click="onStart(row)"
          >开始检查</el-button>
          <el-button
            v-else-if="row.status === 'PROCESSING'"
            size="small" type="warning" plain
            @click="goResult(row.orderId)"
          >录入结果</el-button>
          <el-button
            v-else-if="row.status === 'COMPLETED'"
            size="small" link
            @click="goResult(row.orderId)"
          >查看报告</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!loading && filteredOrders.length === 0" :description="emptyDesc" />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useExamOrderList } from '@/composables/useExamOrderList'
import type { ExamDoctorOrder } from '@/types'

const router = useRouter()

const {
  loading, keyword, activeTab,
  countTabs, filteredOrders, emptyDesc,
  refresh, switchTab, onSearchInput, handleStart,
} = useExamOrderList()

const startingId = ref<number | null>(null)

function statusType(s: string): 'info' | 'warning' | 'success' {
  const map: Record<string, 'info' | 'warning' | 'success'> = {
    PENDING: 'info', PROCESSING: 'warning', COMPLETED: 'success',
  }
  return map[s] || 'info'
}

function statusLabel(s: string): string {
  const map: Record<string, string> = {
    PENDING: '待检查', PROCESSING: '检查中', COMPLETED: '已完成',
  }
  return map[s] || s
}

function fmtTime(t: string): string {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

async function onStart(row: ExamDoctorOrder) {
  startingId.value = row.orderId
  try {
    const ok = await handleStart(row)
    if (ok) goResult(row.orderId)
  } finally {
    startingId.value = null
  }
}

function goResult(orderId: number) {
  router.push(`/orders/${orderId}/result`)
}

onMounted(refresh)
</script>

<style scoped>
.page-header { margin-bottom: 20px; }
.page-header h2 { font: 600 20px/1.3 var(--font-body, system-ui, sans-serif); margin: 0; }
.page-subtitle { font: 400 12px/1.4 var(--font-body); color: var(--el-text-color-secondary, oklch(48% 0.01 160)); margin: 4px 0 0; }

.filter-bar { margin-bottom: 16px; }
.filter-bar__row { display: flex; align-items: center; gap: 12px; margin-bottom: 10px; }
.filter-bar__count { font: 400 12px/1 var(--font-body); color: var(--el-text-color-secondary, oklch(48% 0.01 160)); margin-left: auto; white-space: nowrap; }
.filter-bar__tabs { display: flex; gap: 8px; flex-wrap: wrap; }

.filter-tab {
  display: inline-flex; align-items: center; gap: 6px;
  padding: 5px 14px; border-radius: 999px;
  font: 500 13px/1 var(--font-body); border: 1px solid var(--el-border-color, oklch(89% 0.007 160));
  background: transparent; color: var(--el-text-color-secondary, oklch(48% 0.01 160));
  cursor: pointer; transition: all 0.15s ease; outline: none;
}
.filter-tab:hover { border-color: var(--el-color-primary, oklch(54% 0.12 160)); color: var(--el-color-primary, oklch(54% 0.12 160)); }
.filter-tab.active {
  background: var(--el-color-primary-light-8, color-mix(in oklch, oklch(54% 0.12 160) 14%, transparent));
  color: var(--el-color-primary, oklch(54% 0.12 160)); border-color: transparent;
}
.filter-tab__badge {
  display: inline-flex; align-items: center; justify-content: center;
  min-width: 18px; height: 16px; padding: 0 5px; border-radius: 8px;
  font: 600 10px/1 var(--font-mono, monospace);
  background: var(--el-color-primary-light-7, color-mix(in oklch, oklch(54% 0.12 160) 8%, transparent));
  color: var(--el-color-primary, oklch(54% 0.12 160));
}
.filter-tab:not(.active) .filter-tab__badge {
  background: var(--el-fill-color-light, oklch(93% 0.008 160));
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
}

.time-text { font-size: 12px; color: var(--el-text-color-secondary, oklch(48% 0.01 160)); }
.patient-cell { display: flex; align-items: center; gap: 8px; }
.patient-avatar {
  width: 28px; height: 28px; border-radius: 50%;
  background: var(--el-color-primary-light-8, #e8f4f8);
  color: var(--el-color-primary, #409eff);
  display: grid; place-items: center;
  font: 600 12px/1 system-ui, sans-serif; flex-shrink: 0;
}
.item-name { font-weight: 500; }
.order-no {
  font: 400 11px/1.3 var(--font-mono, monospace);
  color: var(--el-text-color-secondary, #909399);
  background: var(--el-fill-color-light, #f5f7fa);
  padding: 2px 6px; border-radius: 4px;
}
.dept-text { font-size: 12px; color: var(--el-text-color-secondary, #909399); }
.diagnosis-text {
  max-width: 160px; overflow: hidden; text-overflow: ellipsis;
  white-space: nowrap; display: block;
  font-size: 12px; color: var(--el-text-color-secondary, #909399);
}
.action-col :deep(.cell) { padding-left: 0; display: flex; gap: 8px; }
</style>
