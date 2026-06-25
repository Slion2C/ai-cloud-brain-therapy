<template>
  <div>
    <div class="content-header fade-in">
      <h2>检验项目管理</h2>
      <p>管理临床检验项目</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索项目名称…" clearable style="width:200px" />
        <el-select v-model="departmentFilter" style="width:140px">
          <el-option value="all" label="全部科室" />
          <el-option value="检验科" label="检验科" />
          <el-option value="其他" label="其他" />
        </el-select>
        <el-select v-model="categoryFilter" style="width:120px">
          <el-option value="all" label="全部分类" />
          <el-option value="血液学" label="血液学" />
          <el-option value="生化" label="生化" />
          <el-option value="免疫" label="免疫" />
          <el-option value="尿液学" label="尿液学" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="active" label="启用" />
          <el-option value="inactive" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增检验项目</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredItems" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column prop="departmentName" label="科室" width="100" />
          <el-table-column prop="category" label="分类" width="80" />
          <el-table-column prop="sampleType" label="样本类型" width="100" />
          <el-table-column prop="turnaroundTime" label="出报告时间(min)" width="130" />
          <el-table-column prop="price" label="价格(元)" width="100" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">{{ row.status === 'active' ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.status === 'active'" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑检验项目' : '新增检验项目'" width="500px">
      <el-form label-position="top">
        <el-form-item label="项目名称" required>
          <el-input v-model="form.name" placeholder="请输入项目名称" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="所属科室" required>
              <el-select v-model="form.departmentId" style="width:100%" placeholder="选择科室">
                <el-option value="dept-007" label="检验科" />
                <el-option value="dept-006" label="其他" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="form.category" style="width:100%" placeholder="选择分类">
                <el-option value="血液学" label="血液学" />
                <el-option value="生化" label="生化" />
                <el-option value="免疫" label="免疫" />
                <el-option value="尿液学" label="尿液学" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="样本类型" required>
              <el-input v-model="form.sampleType" placeholder="eg. 全血" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="出报告时间(分钟)" required>
              <el-input v-model="form.turnaroundTime" type="number" placeholder="eg. 60" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="价格(元)" required>
              <el-input v-model="form.price" type="number" placeholder="eg. 25" />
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
import { ref, computed } from 'vue'
import { mockLabItems } from '@/data/mockData'
import type { LabItem } from '@/types'

const searchQuery = ref('')
const departmentFilter = ref('all')
const categoryFilter = ref('all')
const statusFilter = ref('all')
const items = ref<LabItem[]>(JSON.parse(JSON.stringify(mockLabItems)))
const modalOpen = ref(false)
const editingItem = ref<LabItem | null>(null)
const form = ref<Partial<LabItem>>({})

const filteredItems = computed(() => {
  return items.value.filter(a => {
    const matchSearch = !searchQuery.value || a.name.includes(searchQuery.value)
    const matchDept = departmentFilter.value === 'all' || a.departmentName === departmentFilter.value
    const matchCategory = categoryFilter.value === 'all' || a.category === categoryFilter.value
    const matchStatus = statusFilter.value === 'all' || a.status === statusFilter.value
    return matchSearch && matchDept && matchCategory && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { name: '', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '', turnaroundTime: 60, price: 0 }
  modalOpen.value = true
}

function openEditModal(item: LabItem) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

function saveItem() {
  if (editingItem.value) {
    Object.assign(editingItem.value, form.value)
    if (form.value.departmentId === 'dept-007') editingItem.value.departmentName = '检验科'
    else if (form.value.departmentId === 'dept-006') editingItem.value.departmentName = '其他'
  } else {
    const maxId = Math.max(...items.value.map(a => a.id), 0)
    const deptName = form.value.departmentId === 'dept-007' ? '检验科' : '其他'
    items.value.push({ ...form.value as LabItem, id: maxId + 1, departmentName: deptName, status: 'active', createdAt: new Date().toISOString().slice(0, 10) })
  }
  modalOpen.value = false
}

function toggleStatus(item: LabItem) {
  item.status = item.status === 'active' ? 'inactive' : 'active'
}
</script>
