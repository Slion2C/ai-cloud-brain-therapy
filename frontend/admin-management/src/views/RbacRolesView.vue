<template>
  <div>
    <div class="content-header fade-in">
      <h2>角色管理</h2>
      <p>管理系统角色与权限分配</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索角色名称…" clearable style="width:200px" />
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="enabled" label="启用" />
          <el-option value="disabled" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增角色</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredItems" stripe style="width:100%">
          <el-table-column prop="roleId" label="角色ID" width="70" />
          <el-table-column prop="roleName" label="角色名称" min-width="120" />
          <el-table-column prop="roleCode" label="角色编码" width="130" />
          <el-table-column prop="description" label="描述" min-width="160" />
          <el-table-column prop="userCount" label="用户数" width="70" />
          <el-table-column label="启用状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="280" fixed="right">
            <template #default="{ row }">
              <div style="display:flex;gap:4px;flex-wrap:nowrap;">
                <el-button size="small" @click="openEditModal(row)">编辑</el-button>
                <el-button size="small" type="primary" plain @click="openMenuDialog(row)">菜单</el-button>
                <el-button size="small" type="primary" plain @click="openPermissionDialog(row)">权限</el-button>
                <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
                <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 新增/编辑角色 Dialog -->
    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑角色' : '新增角色'" width="500px">
      <el-form label-position="top">
        <el-form-item label="角色名称" required>
          <el-input v-model="form.roleName" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="角色编码" required>
          <el-input v-model="form.roleCode" placeholder="请输入角色编码" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入角色描述" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="modalOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>

    <!-- 分配菜单 Dialog -->
    <el-dialog v-model="menuDialogOpen" title="分配菜单权限" width="400px">
      <el-tree
        ref="menuTreeRef"
        :data="menus"
        show-checkbox
        node-key="menuId"
        :props="{ label: 'menuName', children: 'children' }"
        default-expand-all
      />
      <template #footer>
        <el-button @click="menuDialogOpen = false">取消</el-button>
        <el-button type="primary" @click="confirmMenuAssign">确认分配</el-button>
      </template>
    </el-dialog>

    <!-- 分配权限 Dialog -->
    <el-dialog v-model="permissionDialogOpen" title="分配权限" width="400px">
      <el-tree
        ref="permissionTreeRef"
        :data="permissions"
        show-checkbox
        node-key="permissionId"
        :props="{ label: 'permissionName', children: 'children' }"
        default-expand-all
      />
      <template #footer>
        <el-button @click="permissionDialogOpen = false">取消</el-button>
        <el-button type="primary" @click="confirmPermissionAssign">确认分配</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRbacRoles, useRbacMenus, useRbacPermissions } from '@/composables/useRbac'
import type { RbacRole } from '@/types'
import { ElMessage } from 'element-plus'
import { post } from '@/api/client'

const { items, fetch: fetchRoles, save: saveRoleApi, toggleStatus: toggleRoleStatusApi } = useRbacRoles()
const { items: menus, fetch: fetchMenus } = useRbacMenus()
const { items: permissions, fetch: fetchPermissions } = useRbacPermissions()

onMounted(() => {
  fetchRoles()
  fetchMenus()
  fetchPermissions()
})

const searchQuery = ref('')
const statusFilter = ref('all')
const modalOpen = ref(false)
const menuDialogOpen = ref(false)
const permissionDialogOpen = ref(false)
const editingItem = ref<RbacRole | null>(null)
const form = ref<Partial<RbacRole>>({})

const menuTreeRef = ref<any>(null)
const permissionTreeRef = ref<any>(null)

const filteredItems = computed(() => {
  return items.value.filter(r => {
    const matchSearch = !searchQuery.value || r.roleName.includes(searchQuery.value) || r.roleCode.includes(searchQuery.value)
    const matchStatus = statusFilter.value === 'all'
      || (statusFilter.value === 'enabled' && r.enabled)
      || (statusFilter.value === 'disabled' && !r.enabled)
    return matchSearch && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { roleName: '', roleCode: '', description: '', enabled: true }
  modalOpen.value = true
}

function openEditModal(item: RbacRole) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

async function saveItem() {
  try {
    await saveRoleApi(form.value)
    if (editingItem.value) {
      Object.assign(editingItem.value, form.value)
    } else {
      const maxId = Math.max(...items.value.map(r => r.roleId), 0)
      items.value.push({
        ...form.value as RbacRole,
        roleId: maxId + 1,
        userCount: 0,
        createdAt: new Date().toISOString().slice(0, 10),
      })
    }
    modalOpen.value = false
    ElMessage.success('保存成功')
  } catch {
    ElMessage.error('保存失败')
  }
}

async function toggleStatus(item: RbacRole) {
  try {
    await toggleRoleStatusApi({ roleId: item.roleId, enabled: !item.enabled })
    item.enabled = !item.enabled
    ElMessage.success(`角色已${item.enabled ? '启用' : '禁用'}`)
  } catch {
    ElMessage.error('状态切换失败')
  }
}

function openMenuDialog(item: RbacRole) {
  editingItem.value = item
  menuDialogOpen.value = true
}

function confirmMenuAssign() {
  const checkedKeys = menuTreeRef.value?.getCheckedKeys() ?? []
  post('/api/admin/rbac/role/assign-menus', { roleId: editingItem.value?.roleId, menuIds: checkedKeys }).then(() => {
    menuDialogOpen.value = false
    ElMessage.success('菜单权限已分配')
  }).catch((err: any) => {
    ElMessage.error(err.message || '菜单权限分配失败')
  })
}

function openPermissionDialog(item: RbacRole) {
  editingItem.value = item
  permissionDialogOpen.value = true
}

function confirmPermissionAssign() {
  const checkedKeys = permissionTreeRef.value?.getCheckedKeys() ?? []
  post('/api/admin/rbac/role/assign-permissions', { roleId: editingItem.value?.roleId, permissionIds: checkedKeys }).then(() => {
    permissionDialogOpen.value = false
    ElMessage.success('权限已分配')
  }).catch((err: any) => {
    ElMessage.error(err.message || '权限分配失败')
  })
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
