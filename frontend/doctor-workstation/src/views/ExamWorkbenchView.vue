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

    <el-table class="exam-orders-table" :data="filteredOrders" stripe v-loading="loading" style="width:100%">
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
            @click="onStart(row)"
          >选择设备并开始</el-button>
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

    <div class="exam-order-cards" aria-label="检查订单列表">
      <article v-for="row in filteredOrders" :key="`mobile-${row.orderId}`" class="exam-order-card">
        <header class="exam-order-card__head"><div><strong>{{ row.patientName || '未命名患者' }}</strong><code>{{ row.orderNo || '无订单号' }}</code></div><el-tag :type="statusType(row.status)" size="small" effect="plain">{{ statusLabel(row.status) }}</el-tag></header>
        <dl class="exam-order-card__details">
          <div><dt>检查项目</dt><dd>{{ row.itemName || '未注明' }}</dd></div>
          <div><dt>申请科室</dt><dd>{{ row.departmentName || '—' }}</dd></div>
          <div><dt>临床诊断</dt><dd>{{ row.clinicalDiagnosis || '—' }}</dd></div>
          <div><dt>开单时间</dt><dd>{{ fmtTime(row.createdAt) || '未记录' }}</dd></div>
        </dl>
        <footer><el-button v-if="row.status === 'PENDING'" size="small" type="primary" @click="onStart(row)">选择设备并开始</el-button><el-button v-else-if="row.status === 'PROCESSING'" size="small" type="warning" plain @click="goResult(row.orderId)">录入结果</el-button><el-button v-else-if="row.status === 'COMPLETED'" size="small" link @click="goResult(row.orderId)">查看报告</el-button></footer>
      </article>
    </div>

    <el-empty v-if="!loading && filteredOrders.length === 0" :description="emptyDesc" />
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useExamOrderList } from '@/composables/useExamOrderList'
import type { ExamDoctorOrder } from '@/types'

const router = useRouter()

const {
  loading, keyword, activeTab,
  countTabs, filteredOrders, emptyDesc,
  refresh, switchTab, onSearchInput,
} = useExamOrderList()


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

function onStart(row: ExamDoctorOrder) {
  goResult(row.orderId)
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
.exam-order-cards { display: none; }

@media (max-width: 760px) {
  .page-header { margin-bottom: 14px; }
  .page-header h2 { font-size: 19px; }
  .page-subtitle { font-size: 11px; }
  .filter-bar__row { display: block; margin-bottom: 9px; }
  .filter-bar__row :deep(.el-input) { width: 100% !important; }
  .filter-bar__count { display: block; margin: 7px 0 0; }
  .filter-bar__tabs { gap: 6px; flex-wrap: nowrap; overflow-x: auto; padding: 2px 1px 6px; scrollbar-width: thin; }
  .filter-tab { flex: 0 0 auto; padding: 7px 11px; font-size: 12px; white-space: nowrap; }
  .exam-orders-table { display: none; }
  .exam-order-cards { display: grid; gap: 9px; }
  .exam-order-card { padding: 12px; border: 1px solid var(--border, #dbe6df); border-radius: 10px; background: var(--surface, #fff); }
  .exam-order-card__head { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
  .exam-order-card__head strong, .exam-order-card__head code { display: block; }
  .exam-order-card__head strong { font-size: 14px; }
  .exam-order-card__head code { margin-top: 3px; color: var(--muted, #718579); font: 10px/1.3 var(--font-mono, monospace); overflow-wrap: anywhere; }
  .exam-order-card__details { display: grid; grid-template-columns: 1fr 1fr; gap: 9px 12px; margin: 12px 0; }
  .exam-order-card__details div { min-width: 0; }
  .exam-order-card__details dt { color: var(--muted, #718579); font-size: 10px; }
  .exam-order-card__details dd { margin-top: 2px; color: var(--fg, #203d31); font-size: 12px; line-height: 1.4; overflow-wrap: anywhere; }
  .exam-order-card footer { display: flex; justify-content: flex-end; padding-top: 9px; border-top: 1px solid var(--border, #dbe6df); }
}

@media (max-width: 390px) {
  .exam-order-card__details { grid-template-columns: 1fr; gap: 7px; }
}
</style>
