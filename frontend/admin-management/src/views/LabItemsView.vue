<template>
  <div>
    <div class="page-header">
      <h2>检验项目</h2>
      <span class="header-actions">
        <router-link to="/lab-items/critical-rules" class="el-button el-button--default">危急值规则</router-link>
        <el-button type="primary" size="default" @click="startAdd">新增</el-button>
      </span>
    </div>

    <div class="search-bar">
      <el-input v-model="searchQuery" placeholder="搜索名称" clearable style="width:200px" />
      <el-select v-model="statusFilter" style="width:100px">
        <el-option value="all" label="全部" />
        <el-option :value="true" label="启用" />
        <el-option :value="false" label="禁用" />
      </el-select>
      <span class="record-count">{{ filteredItems.length }} 项</span>
    </div>

    <el-table :data="filteredItems" stripe style="width:100%">
      <el-table-column prop="itemId" label="ID" width="60" />
      <el-table-column label="名称" min-width="160">
        <template #default="{ row }">
          <el-input
            v-if="editingId === row.itemId"
            v-model="editForm.name"
            size="small"
            placeholder="项目名称"
          />
          <span v-else>{{ row.name }}</span>
        </template>
      </el-table-column>
      <el-table-column label="样本类型" width="140">
        <template #default="{ row }">
          <el-input
            v-if="editingId === row.itemId"
            v-model="editForm.sampleType"
            size="small"
            placeholder="eg. 静脉血"
          />
          <span v-else>{{ row.sampleType }}</span>
        </template>
      </el-table-column>
      <el-table-column label="分类" width="120">
        <template #default="{ row }">
          <el-select
            v-if="editingId === row.itemId"
            v-model="editForm.category"
            size="small"
            style="width:100px"
          >
            <el-option value="血液" label="血液" />
            <el-option value="生化" label="生化" />
            <el-option value="免疫" label="免疫" />
            <el-option value="炎症" label="炎症" />
            <el-option value="肿瘤标志物" label="肿瘤标志物" />
            <el-option value="尿液" label="尿液" />
            <el-option value="粪便" label="粪便" />
            <el-option value="微生物" label="微生物" />
            <el-option value="病理" label="病理" />
            <el-option value="其他" label="其他" />
          </el-select>
          <span v-else>{{ row.category || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="价格" width="120">
        <template #default="{ row }">
          <el-input
            v-if="editingId === row.itemId"
            v-model="editForm.price"
            type="number"
            size="small"
            placeholder="0"
            style="width:90px"
          />
          <span v-else>&yen;{{ row.price }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="70">
        <template #default="{ row }">
          <el-switch
            :model-value="row.enabled"
            size="small"
            @change="toggleStatus(row)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" class-name="action-col">
        <template #default="{ row }">
          <template v-if="editingId === row.itemId">
            <el-button size="small" type="primary" @click="saveEdit(row)">保存</el-button>
            <el-button size="small" @click="cancelEdit">取消</el-button>
          </template>
          <el-button v-else size="small" link @click="startEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useLabItems } from '@/composables/useExamLab'

const searchQuery = ref('')
const statusFilter = ref<'all' | boolean>('all')
const { items, fetch } = useLabItems()
onMounted(() => fetch())

const editingId = ref<number | null>(null)
const editForm = ref({ name: '', sampleType: '', category: '血液', price: '' })

function resetForm() {
  editForm.value = { name: '', sampleType: '', category: '血液', price: '' }
}

const filteredItems = computed(() =>
  items.value.filter((a: any) => {
    const q = searchQuery.value.toLowerCase()
    const matchSearch = !q || (a.name || '').toLowerCase().includes(q)
    const matchStatus = statusFilter.value === 'all' || a.enabled === statusFilter.value
    return matchSearch && matchStatus
  })
)

function startAdd() {
  const newId = Math.max(...items.value.map((a: any) => a.itemId), 0) + 1
  items.value.unshift({ itemId: newId, name: '', sampleType: '', price: 0, enabled: true })
  editingId.value = newId
  editForm.value = { name: '', sampleType: '', category: '血液', price: '' }
}

function startEdit(row: any) {
  editingId.value = row.itemId
  editForm.value = {
    name: row.name,
    sampleType: row.sampleType,
    category: row.category || '血液',
    price: String(row.price ?? ''),
  }
}

function saveEdit(row: any) {
  if (!editForm.value.name.trim()) return
  row.name = editForm.value.name
  row.sampleType = editForm.value.sampleType
  row.category = editForm.value.category
  row.price = Number(editForm.value.price) || 0
  editingId.value = null
}

function cancelEdit() {
  const i = items.value.findIndex((a: any) => a.itemId === editingId.value)
  if (i >= 0 && !items.value[i].name) items.value.splice(i, 1)
  editingId.value = null
}

function toggleStatus(row: any) {
  row.enabled = !row.enabled
}
</script>

<style scoped>
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.page-header h2 {
  font: 600 18px/1.3 var(--font-heading, system-ui, sans-serif);
  margin: 0;
}
.search-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}
.record-count {
  font-size: 13px;
  color: var(--el-text-color-secondary, #909399);
  margin-left: auto;
  white-space: nowrap;
}
.action-col :deep(.cell) {
  padding-left: 0;
  display: flex;
  gap: 8px;
}
</style>
