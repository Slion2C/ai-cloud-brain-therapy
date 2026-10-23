<template>
  <div>
    <div class="content-header fade-in">
      <h2>权限点管理</h2>
      <p>管理系统所有权限节点</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索权限名称或编码…" clearable style="width:220px" />
        <el-select v-model="moduleFilter" style="width:130px" placeholder="所属模块" clearable>
          <el-option
            v-for="mod in modules"
            :key="mod"
            :value="mod"
            :label="mod"
          />
        </el-select>
        <el-select v-model="methodFilter" style="width:110px" placeholder="请求方法" clearable>
          <el-option value="GET" label="GET" />
          <el-option value="POST" label="POST" />
          <el-option value="PUT" label="PUT" />
          <el-option value="DELETE" label="DELETE" />
          <el-option value="*" label="* (任意)" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
      </div>

      <el-table :data="filteredItems" stripe style="width:100%">
        <el-table-column prop="permissionId" label="权限ID" width="70" />
        <el-table-column prop="permissionName" label="权限名称" min-width="140" />
        <el-table-column prop="permissionCode" label="权限编码" width="150" />
        <el-table-column prop="module" label="所属模块" width="100" />
        <el-table-column label="请求方法" width="100">
          <template #default="{ row }">
            <el-tag :type="methodTagType(row.method)" size="small">{{ row.method }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="path" label="路径" min-width="200" />
        <el-table-column label="状态" width="70">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEditModal(row)">编辑</el-button>
            <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
            <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 编辑 Dialog -->
    <el-dialog v-model="dialogOpen" title="编辑权限点" width="550px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="权限名称" required>
              <el-input v-model="form.permissionName" placeholder="请输入权限名称" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="权限编码" required>
              <el-input v-model="form.permissionCode" placeholder="eg. users:list" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="所属模块">
              <el-select v-model="form.module" style="width:100%" placeholder="选择模块" clearable>
                <el-option v-for="mod in modules" :key="mod" :value="mod" :label="mod" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="请求方法">
              <el-select v-model="form.method" style="width:100%">
                <el-option value="GET" label="GET" />
                <el-option value="POST" label="POST" />
                <el-option value="PUT" label="PUT" />
                <el-option value="DELETE" label="DELETE" />
                <el-option value="*" label="* (任意)" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="路径">
          <el-input v-model="form.path" placeholder="eg. /api/admin/users/**" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRbacPermissions } from '@/composables/useRbac'
import type { RbacPermission } from '@/types'
import { ElMessage } from 'element-plus'

const { items, fetch: fetchPermissions, save: savePermissionApi } = useRbacPermissions()

onMounted(() => {
  fetchPermissions()
})

const searchQuery = ref('')
const moduleFilter = ref('')
const methodFilter = ref('')
const dialogOpen = ref(false)
const form = ref<Partial<RbacPermission>>({})

const modules = computed(() => {
  const set = new Set(items.value.map(p => p.module))
  return Array.from(set).sort()
})

const filteredItems = computed(() => {
  return items.value.filter(p => {
    const matchSearch = !searchQuery.value
      || p.permissionName.includes(searchQuery.value)
      || p.permissionCode.includes(searchQuery.value)
    const matchModule = !moduleFilter.value || p.module === moduleFilter.value
    const matchMethod = !methodFilter.value || p.method === methodFilter.value
    return matchSearch && matchModule && matchMethod
  })
})

function methodTagType(method: string): string {
  switch (method) {
    case 'GET': return 'success'
    case 'POST': return 'primary'
    case 'PUT': return 'warning'
    case 'DELETE': return 'danger'
    default: return 'info'
  }
}

function openEditModal(item: RbacPermission) {
  form.value = { ...item }
  dialogOpen.value = true
}

async function saveItem() {
  try {
    await savePermissionApi(form.value)
    const item = items.value.find(p => p.permissionId === form.value.permissionId)
    if (item) {
      Object.assign(item, form.value)
      ElMessage.success('权限点已更新')
    }
    dialogOpen.value = false
  } catch {
    ElMessage.error('保存失败')
  }
}

function toggleStatus(item: RbacPermission) {
  item.enabled = !item.enabled
  ElMessage.success(`权限点已${item.enabled ? '启用' : '禁用'}`)
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
