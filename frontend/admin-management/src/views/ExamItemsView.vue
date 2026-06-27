<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查项目管理</h2>
      <p>管理影像检查与检验项目</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索项目名称…" clearable style="width:200px" />
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="true" label="启用" />
          <el-option value="false" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增检查项目</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredItems" stripe style="width:100%">
          <el-table-column prop="itemId" label="ID" width="60" />
          <el-table-column prop="itemName" label="项目名称" min-width="140" />
          <el-table-column prop="category" label="分类" width="80" />
          <el-table-column prop="price" label="价格(元)" width="100" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑检查项目' : '新增检查项目'" width="500px">
      <el-form label-position="top">
        <el-form-item label="项目名称" required>
          <el-input v-model="form.itemName" placeholder="请输入项目名称" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="form.category" style="width:100%" placeholder="选择分类">
                <el-option value="CT" label="CT" />
                <el-option value="MRI" label="MRI" />
                <el-option value="超声" label="超声" />
                <el-option value="X 线" label="X 线" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="价格(元)" required>
              <el-input v-model="form.price" type="number" placeholder="eg. 280" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="modalOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import type { ExamItem } from '@/types'
import { useExamItems } from '@/composables/useExamLab'

const searchQuery = ref('')
const statusFilter = ref('all')
const { items, fetch } = useExamItems()
onMounted(() => fetch())
const modalOpen = ref(false)
const editingItem = ref<ExamItem | null>(null)
const form = ref<Partial<ExamItem>>({})

const filteredItems = computed(() => {
  return items.value.filter(a => {
    const matchSearch = !searchQuery.value || a.itemName.includes(searchQuery.value)
    const matchStatus = statusFilter.value === 'all'
      || (statusFilter.value === 'true' && a.enabled)
      || (statusFilter.value === 'false' && !a.enabled)
    return matchSearch && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { itemName: '', category: 'CT', price: 0 }
  modalOpen.value = true
}

function openEditModal(item: ExamItem) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

function saveItem() {
  if (editingItem.value) {
    Object.assign(editingItem.value, form.value)
  } else {
    const maxId = Math.max(...items.value.map(a => a.itemId), 0)
    items.value.push({ ...form.value as ExamItem, itemId: maxId + 1, enabled: true })
  }
  modalOpen.value = false
}

function toggleStatus(item: ExamItem) {
  item.enabled = !item.enabled
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
