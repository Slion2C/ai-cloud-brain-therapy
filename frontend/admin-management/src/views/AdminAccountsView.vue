<template>
  <div>
    <div class="content-header fade-in">
      <h2>管理员账号</h2>
      <p>管理系统管理员与运营人员账号</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索姓名或账号…" clearable style="width:200px" />
        <el-select v-model="roleFilter" style="width:140px">
          <el-option value="all" label="全部角色" />
          <el-option value="超级管理员" label="超级管理员" />
          <el-option value="系统管理员" label="系统管理员" />
          <el-option value="运营管理员" label="运营管理员" />
          <el-option value="审计管理员" label="审计管理员" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="active" label="启用" />
          <el-option value="inactive" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredAccounts.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增管理员</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredAccounts" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="name" label="姓名" width="100">
            <template #default="{ row }"><strong>{{ row.name }}</strong></template>
          </el-table-column>
          <el-table-column prop="account" label="账号" width="120" />
          <el-table-column label="角色" width="120">
            <template #default="{ row }"><el-tag type="primary" size="small">{{ row.role }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="phone" label="手机号" width="130" />
          <el-table-column prop="email" label="邮箱" width="180" />
          <el-table-column prop="lastLoginAt" label="最后登录" width="150" />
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

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑管理员' : '新增管理员'" width="500px">
      <el-form label-position="top">
        <el-form-item label="姓名" required>
          <el-input v-model="form.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="账号" required>
              <el-input v-model="form.account" placeholder="登录账号" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号">
              <el-input v-model="form.phone" placeholder="手机号码" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" placeholder="电子邮箱" />
        </el-form-item>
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
        <el-button @click="modalOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockAdminAccounts } from '@/data/mockData'
import type { AdminAccount } from '@/types'

const searchQuery = ref('')
const roleFilter = ref('all')
const statusFilter = ref('all')
const accounts = ref<AdminAccount[]>(JSON.parse(JSON.stringify(mockAdminAccounts)))
const modalOpen = ref(false)
const editingItem = ref<AdminAccount | null>(null)
const form = ref<Partial<AdminAccount>>({})

const filteredAccounts = computed(() => {
  return accounts.value.filter(a => {
    const matchSearch = !searchQuery.value || a.name.includes(searchQuery.value) || a.account.includes(searchQuery.value)
    const matchRole = roleFilter.value === 'all' || a.role === roleFilter.value
    const matchStatus = statusFilter.value === 'all' || a.status === statusFilter.value
    return matchSearch && matchRole && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { name: '', account: '', role: '系统管理员', phone: '', email: '' }
  modalOpen.value = true
}

function openEditModal(item: AdminAccount) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

function saveItem() {
  if (editingItem.value) {
    Object.assign(editingItem.value, form.value)
  } else {
    const maxId = Math.max(...accounts.value.map(a => a.id), 0)
    accounts.value.push({ ...form.value as AdminAccount, id: maxId + 1, status: 'active', lastLoginAt: '', createdAt: new Date().toISOString().slice(0, 10) })
  }
  modalOpen.value = false
}

function toggleStatus(item: AdminAccount) {
  item.status = item.status === 'active' ? 'inactive' : 'active'
}
</script>
