<template>
  <div>
    <div class="content-header fade-in">
      <h2>管理员账号</h2>
      <p>管理系统管理员与运营人员账号</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索姓名或账号…" clearable style="width:200px" />
        <el-select v-model="roleFilter" style="width:130px">
          <el-option value="all" label="全部角色" />
          <el-option value="SUPER_ADMIN" label="超级管理员" />
          <el-option value="SYSTEM_ADMIN" label="系统管理员" />
          <el-option value="OPS_ADMIN" label="运营管理员" />
          <el-option value="AUDIT_ADMIN" label="审计管理员" />
          <el-option value="DEVICE_ADMIN" label="设备管理员" />
          <el-option value="TEACHING_ADMIN" label="教学管理员" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option :value="'all'" label="全部状态" />
          <el-option :value="true" label="启用" />
          <el-option :value="false" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredAccounts.length }} 条记录</span>
        <el-button v-if="canManage" type="primary" size="small" @click="openAddModal">+ 新增管理员</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredAccounts" stripe style="width:100%">
          <el-table-column prop="adminAccountId" label="ID" width="60" />
          <el-table-column prop="name" label="姓名" width="100">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="username" label="账号" width="120" />
          <el-table-column prop="phone" label="手机号" width="130" />
          <el-table-column label="角色" width="100">
            <template #default="{ row }"><el-tag type="primary" size="small">{{ row.roleName || row.roleCode || '管理员' }}</el-tag></template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <template v-if="canManage">
                <el-button size="small" @click="openEditModal(row)">编辑</el-button>
                <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
                <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑管理员' : '新增管理员'" width="500px">
      <el-form label-position="top">
        <el-form-item label="姓名" required>
          <el-input v-model="form.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="账号" required>
              <el-input v-model="form.username" placeholder="登录账号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号">
              <el-input v-model="form.phone" placeholder="手机号码" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item v-if="!editingItem" label="密码" required>
          <el-input v-model="form.password" type="password" placeholder="设置登录密码" show-password />
        </el-form-item>
        <el-form-item v-else label="密码">
          <el-input v-model="form.password" type="password" placeholder="留空则不修改密码" show-password />
        </el-form-item>
        <el-form-item label="角色" required>
          <el-select v-model="form.roleCode" style="width:100%">
            <el-option value="SYSTEM_ADMIN" label="系统管理员" />
            <el-option value="OPS_ADMIN" label="运营管理员" />
            <el-option value="AUDIT_ADMIN" label="审计管理员" />
            <el-option value="DEVICE_ADMIN" label="设备管理员" />
            <el-option value="TEACHING_ADMIN" label="教学管理员" />
            <el-option value="SUPER_ADMIN" label="超级管理员" />
          </el-select>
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
import { useAdminAccounts } from '@/composables/useUsers'
import { post } from '@/api/client'
import { hasAdminPermission } from '@/auth/access'
import { ElMessage } from 'element-plus'
import { get } from '@/api/client'

interface AccountItem {
  adminAccountId: number
  name: string
  username: string
  phone: string
  roleCode: string
  roleName: string
  enabled: boolean
}

const searchQuery = ref('')
const roleFilter = ref('all')
const statusFilter = ref<string | boolean>('all')
const { accounts, fetchAccounts, saveAccount, toggleAccountStatus } = useAdminAccounts()
const localAccounts = ref<AccountItem[]>([])
const roleOptions = ref<Array<{ roleId: number; roleCode: string; roleName: string; enabled: boolean }>>([])
const modalOpen = ref(false)
const editingItem = ref<AccountItem | null>(null)
const form = ref<Partial<AccountItem & { password: string }>>({ password: '' })
const canManage = hasAdminPermission('admin:accounts:manage', true)

onMounted(async () => {
  const rolesResponse = await get<any>('/api/admin/rbac/roles')
  roleOptions.value = (rolesResponse.items || rolesResponse.data?.items || []).filter((role: any) => role.enabled !== false)
  await fetchAccounts()
  syncAccounts()
})

function syncAccounts() {
  localAccounts.value = (accounts.value || []).map((a: any) => ({
    adminAccountId: a.adminAccountId,
    name: a.name || '',
    username: a.username || '',
    phone: a.phone || '',
    roleCode: a.roleCode || a.roleId || '',
    roleName: a.roleName || '管理员',
    enabled: a.enabled !== false,
  }))
}

const filteredAccounts = computed(() => {
  return localAccounts.value.filter(a => {
    const q = searchQuery.value?.toLowerCase() || ''
    const matchSearch = !q || a.name.toLowerCase().includes(q) || a.username.toLowerCase().includes(q)
    const matchRole = roleFilter.value === 'all' || a.roleName === roleFilter.value
    const matchStatus = statusFilter.value === 'all' || a.enabled === statusFilter.value
    return matchSearch && matchRole && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { name: '', username: '', phone: '', roleName: '系统管理员', roleCode: 'SYSTEM_ADMIN', password: '' }
  modalOpen.value = true
}

function openEditModal(item: AccountItem) {
  editingItem.value = item
  form.value = { ...item, password: '', roleCode: item.roleCode || 'SYSTEM_ADMIN' }
  modalOpen.value = true
}

async function saveItem() {
  if (!form.value.name || !form.value.username) {
    ElMessage.warning('姓名和账号为必填项')
    return
  }
  if (!editingItem.value && !form.value.password) {
    ElMessage.warning('新增账号必须设置密码')
    return
  }
  try {
    await post('/api/admin/admin-accounts/save', { adminAccountId: editingItem.value?.adminAccountId, ...form.value })
    await fetchAccounts()
    localAccounts.value = (accounts.value || []).map((a: any) => ({ ...a, roleCode: a.roleId || 'SYSTEM_ADMIN', roleName: a.roleName || '系统管理员' }))
    modalOpen.value = false
    ElMessage.success(editingItem.value ? '管理员账号更新成功' : '管理员账号新增成功')
  } catch (error) { ElMessage.error((error as Error).message || '保存失败') }
}

async function toggleStatus(item: AccountItem) {
  try {
    await post('/api/admin/admin-accounts/status', { adminAccountId: item.adminAccountId, enabled: !item.enabled })
    item.enabled = !item.enabled
    ElMessage.success('账号状态已更新')
  } catch (error) { ElMessage.error((error as Error).message || '状态更新失败') }
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
