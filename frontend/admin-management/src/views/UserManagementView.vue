<template>
  <div>
    <div class="content-header fade-in">
      <h2>用户管理</h2>
      <p>管理系统管理员与运营人员账号</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索用户姓名或账号…" clearable style="width:200px" />
        <el-select v-model="roleFilter" style="width:140px">
          <el-option value="all" label="全部角色" />
          <el-option value="超级管理员" label="超级管理员" />
          <el-option value="系统管理员" label="系统管理员" />
          <el-option value="运营管理员" label="运营管理员" />
          <el-option value="审计管理员" label="审计管理员" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option :value="true" label="启用" />
          <el-option :value="false" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredUsers.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增用户</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredUsers" stripe style="width:100%">
          <el-table-column prop="patientId" label="ID" width="60" />
          <el-table-column prop="name" label="姓名" width="100">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="username" label="账号" width="120" />
          <el-table-column label="角色" width="120">
            <template #default="{ row }"><el-tag type="primary" size="small">{{ row.role }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="phone" label="手机号" width="130" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="创建时间" width="110" />
          <el-table-column label="操作" width="160" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleUserStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleUserStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingUser ? '编辑用户' : '新增用户'" width="500px">
      <el-form label-position="top">
        <el-form-item label="用户姓名" required>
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
        <el-form-item label="角色" required>
          <el-select v-model="form.role" style="width:100%">
            <el-option value="超级管理员" label="超级管理员" />
            <el-option value="系统管理员" label="系统管理员" />
            <el-option value="运营管理员" label="运营管理员" />
            <el-option value="审计管理员" label="审计管理员" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeModal">取消</el-button>
        <el-button type="primary" @click="saveUser">{{ editingUser ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useUsers } from '@/composables/useUsers'

const { users, fetchUsers } = useUsers()
onMounted(() => fetchUsers())

const searchQuery = ref('')
const roleFilter = ref('all')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingUser = ref<any>(null)

const form = ref({ name: '', username: '', phone: '', role: '系统管理员' })

const filteredUsers = computed(() => {
  return users.value.filter((u: any) => {
    if (searchQuery.value && !u.name.includes(searchQuery.value) && !u.username.includes(searchQuery.value)) return false
    if (roleFilter.value !== 'all' && u.role !== roleFilter.value) return false
    if (statusFilter.value !== 'all' && u.enabled !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingUser.value = null
  form.value = { name: '', username: '', phone: '', role: '系统管理员' }
  modalOpen.value = true
}

function openEditModal(user: any) {
  editingUser.value = user
  form.value = { name: user.name, username: user.username, phone: user.phone, role: user.role }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingUser.value = null
}

function saveUser() {
  if (!form.value.name || !form.value.username) return
  if (editingUser.value) {
    Object.assign(editingUser.value, form.value)
  } else {
    users.value.unshift({
      patientId: users.value.length + 1,
      name: form.value.name,
      username: form.value.username,
      role: form.value.role,
      phone: form.value.phone,
      enabled: true,
      createdAt: new Date().toISOString().slice(0, 10),
    })
  }
  closeModal()
}

function toggleUserStatus(user: any) {
  user.enabled = !user.enabled
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
