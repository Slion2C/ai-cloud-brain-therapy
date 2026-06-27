<template>
  <div>
    <div class="content-header fade-in">
      <h2>知识库管理</h2>
      <p>管理医学知识库文档及分类</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索文档标题…" clearable style="width:240px" />
        <el-select v-model="statusFilter" style="width:130px">
          <el-option value="all" label="全部状态" />
          <el-option value="true" label="已发布" />
          <el-option value="false" label="草稿" />
        </el-select>
        <span class="record-count">共 {{ filteredDocs.length }} 篇文档</span>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredDocs" stripe style="width:100%">
          <el-table-column prop="title" label="标题" min-width="260">
            <template #default="{ row }"><strong>{{ row.title }}</strong></template>
          </el-table-column>
          <el-table-column prop="docType" label="文档类型" width="140" />
          <el-table-column label="摘要" min-width="200">
            <template #default="{ row }"><span :title="(row.title || '').slice(0, 200)" class="truncate">{{ (row.title || '').slice(0, 100) }}{{ row.title && row.title.length > 100 ? '...' : '' }}</span></template>
          </el-table-column>
          <el-table-column prop="vectorSyncedAt" label="向量同步时间" width="140" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '已发布' : '草稿' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="handleEdit(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useDocuments } from '@/composables/useKnowledgeBase'

const { items, fetch } = useDocuments()
onMounted(() => fetch())

const searchQuery = ref('')
const statusFilter = ref('all')

const filteredDocs = computed(() => {
  return items.value.filter((d: any) => {
    if (searchQuery.value && !d.title.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all') {
      const wantEnabled = statusFilter.value === 'true'
      if (d.enabled !== wantEnabled) return false
    }
    return true
  })
})

function handleEdit(doc: any) {
  // Placeholder for edit action
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
