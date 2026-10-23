<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 调用日志</h2>
      <p>查看 AI 服务调用记录、失败原因与 Mock 使用情况</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索场景…" clearable style="width:200px" />
        <el-select v-model="modelFilter" style="width:130px">
          <el-option value="all" label="全部模型" />
          <el-option v-for="m in models" :key="m" :value="m" :label="m" />
        </el-select>
        <el-select v-model="statusFilter" style="width:110px">
          <el-option value="all" label="全部状态" />
          <el-option value="success" label="成功" />
          <el-option value="failed" label="失败" />
        </el-select>
        <el-select v-model="mockFilter" style="width:130px">
          <el-option value="all" label="全部模式" />
          <el-option value="false" label="真实调用" />
          <el-option value="true" label="Mock 调用" />
        </el-select>
        <span class="record-count">共 {{ filteredLogs.length }} 条日志</span>
      </div>

      <div class="table-wrapper">
        <el-table :data="paginatedLogs" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column label="模型" width="180">
            <template #default="{ row }"><el-tag size="small">{{ row.model || '-' }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="scene" label="场景" width="120" />
          <el-table-column label="请求" min-width="180">
            <template #default="{ row }"><span :title="row.requestSummary || ''" class="truncate">{{ row.requestSummary || '-' }}</span></template>
          </el-table-column>
          <el-table-column label="响应" min-width="180">
            <template #default="{ row }"><span :title="row.responseSummary || ''" class="truncate">{{ row.responseSummary || '-' }}</span></template>
          </el-table-column>
          <el-table-column label="状态" width="70">
            <template #default="{ row }">
              <el-tag :type="row.errorMessage ? 'danger' : 'success'" size="small">{{ row.errorMessage ? '失败' : '成功' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="durationMillis" label="耗时(ms)" width="80" />
          <el-table-column label="错误信息" min-width="140">
            <template #default="{ row }">
              <span v-if="row.errorMessage" style="color:var(--el-color-danger);font-size:12px;">{{ row.errorMessage }}</span>
              <span v-else style="color:var(--el-text-color-secondary);font-size:12px;">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="调用时间" width="150" />
        </el-table>
        <div class="pagination-wrap">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="pageSize"
            :total="filteredLogs.length"
            :page-sizes="[15, 30, 50, 100]"
            layout="total, sizes, prev, pager, next"
            background
            size="small"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useAiLogs } from '@/composables/useAiLogs'
import type { AiLog } from '@/types'

const { items, fetch } = useAiLogs()
onMounted(() => fetch())

const searchQuery = ref('')
const modelFilter = ref('all')
const statusFilter = ref('all')
const mockFilter = ref('all')
const page = ref(1)
const pageSize = ref(15)

const models = computed(() => [...new Set(items.value.map((l: AiLog) => l.model))] as string[])

const filteredLogs = computed(() => {
  return items.value.filter((log: AiLog) => {
    if (searchQuery.value && !(log.scene || '').includes(searchQuery.value)) return false
    if (modelFilter.value !== 'all' && (log.model || '') !== modelFilter.value) return false
    if (statusFilter.value !== 'all') {
      const wantSuccess = statusFilter.value === 'success'
      const isSuccess = !log.errorMessage
      if (isSuccess !== wantSuccess) return false
    }
    if (mockFilter.value !== 'all' && String(log.mockUsed) !== mockFilter.value) return false
    return true
  })
})

// 筛选变化时重置到第一页
const paginatedLogs = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredLogs.value.slice(start, start + pageSize.value)
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.pagination-wrap { display: flex; justify-content: flex-end; padding: 14px 20px; }
</style>
