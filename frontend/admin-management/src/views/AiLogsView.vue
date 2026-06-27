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
        <el-table :data="filteredLogs" stripe style="width:100%">
          <el-table-column prop="id" label="日志 ID" width="90" />
          <el-table-column label="模型名称" width="120">
            <template #default="{ row }"><el-tag size="small">{{ row.modelName || '-' }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="scene" label="场景" width="100" />
          <el-table-column prop="requestContent" label="请求内容" min-width="200">
            <template #default="{ row }"><span :title="row.requestContent || ''" class="truncate">{{ row.requestContent || '' }}</span></template>
          </el-table-column>
          <el-table-column label="响应状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.success ? 'success' : 'danger'" size="small">{{ row.success ? '成功' : '失败' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="durationMs" label="耗时(ms)" width="80" />
          <el-table-column label="Mock" width="70">
            <template #default="{ row }">
              <el-tag v-if="row.mockUsed" type="warning" size="small">Mock</el-tag>
              <el-tag v-else type="info" size="small">真实</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="错误信息" min-width="160">
            <template #default="{ row }">
              <span v-if="row.errorMessage && row.errorMessage !== '-'" style="color:var(--el-color-danger);font-size:12px;">{{ row.errorMessage }}</span>
              <span v-else style="color:var(--el-text-color-secondary);font-size:12px;">-</span>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="调用时间" width="150" />
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useAiLogs } from '@/composables/useAiLogs'

const { items, fetch } = useAiLogs()
onMounted(() => fetch())

const searchQuery = ref('')
const modelFilter = ref('all')
const statusFilter = ref('all')
const mockFilter = ref('all')

const models = computed(() => [...new Set(items.value.map((l: any) => l.modelName))] as string[])

const filteredLogs = computed(() => {
  return items.value.filter((log: any) => {
    if (searchQuery.value && !(log.scene || '').includes(searchQuery.value)) return false
    if (modelFilter.value !== 'all' && (log.modelName || '') !== modelFilter.value) return false
    if (statusFilter.value !== 'all') {
      const wantSuccess = statusFilter.value === 'success'
      if (log.success !== wantSuccess) return false
    }
    if (mockFilter.value !== 'all' && String(log.mockUsed) !== mockFilter.value) return false
    return true
  })
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
