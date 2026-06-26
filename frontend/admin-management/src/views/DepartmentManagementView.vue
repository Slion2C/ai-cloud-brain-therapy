<template>
  <div>
    <div class="content-header fade-in">
      <h2>科室管理</h2>
      <p>管理全院科室信息与启用状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索科室名称…" clearable style="width:240px" />
        <el-select v-model="statusFilter" style="width:130px">
          <el-option value="all" label="全部状态" />
          <el-option :value="true" label="启用" />
          <el-option :value="false" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredDepts.length }} 个科室</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增科室</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredDepts" stripe style="width:100%">
          <el-table-column prop="departmentId" label="科室 ID" width="100" />
          <el-table-column prop="name" label="科室名称" width="140">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="description" label="科室描述" width="120" />
          <el-table-column label="科室介绍" min-width="250">
            <template #default="{ row }"><span :title="row.description" class="truncate">{{ row.description }}</span></template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleDeptStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleDeptStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingDept ? '编辑科室' : '新增科室'" width="500px">
      <el-form label-position="top">
        <el-form-item label="科室名称" required>
          <el-input v-model="form.name" placeholder="如：神经内科" />
        </el-form-item>
        <el-form-item label="上级科室分类">
          <el-select v-model="form.parent" style="width:100%">
            <el-option value="内科" label="内科" />
            <el-option value="外科" label="外科" />
            <el-option value="临床科室" label="临床科室" />
            <el-option value="医技科室" label="医技科室" />
          </el-select>
        </el-form-item>
        <el-form-item label="科室介绍">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="简要介绍科室职能和诊疗范围" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeModal">取消</el-button>
        <el-button type="primary" @click="saveDept">{{ editingDept ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useDepartments } from '@/composables/useDepartments'

const { items, fetch } = useDepartments()
onMounted(() => fetch())

const searchQuery = ref('')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingDept = ref<any>(null)

const form = ref({ name: '', parent: '内科', description: '' })

const filteredDepts = computed(() => {
  return items.value.filter((d: any) => {
    if (searchQuery.value && !d.name.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all' && d.enabled !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingDept.value = null
  form.value = { name: '', parent: '内科', description: '' }
  modalOpen.value = true
}

function openEditModal(dept: any) {
  editingDept.value = dept
  form.value = { name: dept.name, parent: dept.parent || '内科', description: dept.description }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingDept.value = null
}

function saveDept() {
  if (!form.value.name) return
  if (editingDept.value) {
    Object.assign(editingDept.value, form.value)
  } else {
    items.value.unshift({
      departmentId: 'dept-' + String(items.value.length + 1).padStart(3, '0'),
      name: form.value.name,
      description: form.value.description,
      enabled: true,
    })
  }
  closeModal()
}

function toggleDeptStatus(dept: any) {
  dept.enabled = !dept.enabled
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
