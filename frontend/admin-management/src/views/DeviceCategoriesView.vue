<template>
  <div>
    <div class="content-header fade-in">
      <h2>设备分类</h2>
      <p>管理设备分类信息</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索分类名称…" clearable style="width:200px" />
        <span class="record-count">共 {{ filteredCategories.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增分类</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredCategories" stripe style="width:100%">
          <el-table-column prop="categoryId" label="分类ID" width="80" />
          <el-table-column prop="categoryName" label="分类名称" width="120">
            <template #default="{ row }"><strong>{{ row.categoryName }}</strong></template>
          </el-table-column>
          <el-table-column prop="categoryCode" label="分类编码" width="120" />
          <el-table-column prop="deviceCount" label="设备数" width="80" />
          <el-table-column prop="remark" label="备注" min-width="180" />
          <el-table-column label="启用状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button
                v-if="row.enabled"
                size="small"
                type="warning"
                plain
                @click="confirmToggleStatus(row)"
              >停用</el-button>
              <el-button
                v-else
                size="small"
                type="success"
                plain
                @click="confirmToggleStatus(row)"
              >启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑分类' : '新增分类'" width="500px">
      <el-form label-position="top">
        <el-form-item label="分类名称" required>
          <el-input v-model="form.categoryName" placeholder="请输入分类名称" />
        </el-form-item>
        <el-form-item label="分类编码" required>
          <el-input v-model="form.categoryCode" placeholder="如：IMG、LAB" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="备注信息" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" active-text="启用" inactive-text="停用" />
        </el-form-item>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import { useDeviceCategories } from '@/composables/useDevices'
import type { DeviceCategory } from '@/types'

const searchQuery = ref('')
const { items: categories, fetch: fetchCategories, save: saveCategory, toggleStatus } = useDeviceCategories()
const modalOpen = ref(false)
const editingItem = ref<DeviceCategory | null>(null)
const form = ref<Partial<DeviceCategory>>({})

onMounted(() => fetchCategories())

const filteredCategories = computed(() => {
  return categories.value.filter(c => {
    if (!searchQuery.value) return true
    return c.categoryName.includes(searchQuery.value)
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { categoryName: '', categoryCode: '', remark: '', enabled: true }
  modalOpen.value = true
}

function openEditModal(item: DeviceCategory) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

async function saveItem() {
  try {
    await saveCategory({
      categoryId: editingItem.value?.categoryId,
      categoryName: form.value.categoryName,
      categoryCode: form.value.categoryCode,
      enabled: form.value.enabled,
      remark: form.value.remark || '',
    })
    await fetchCategories()
    modalOpen.value = false
    ElMessage.success(editingItem.value ? '分类已更新' : '分类已创建')
  } catch (error: any) {
    ElMessage.error(error?.message || '分类保存失败')
  }
}

function confirmToggleStatus(item: DeviceCategory) {
  const action = item.enabled ? '停用' : '启用'
  ElMessageBox.confirm(`确定${action}分类「${item.categoryName}」吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  }).then(() => {
    toggleStatus({ categoryId: item.categoryId, enabled: !item.enabled })
      .then(() => fetchCategories())
      .then(() => ElMessage.success('分类状态已更新'))
      .catch((error: any) => ElMessage.error(error?.message || '分类状态更新失败'))
  }).catch(() => {
    // cancelled
  })
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
