<template>
  <div>
    <div class="content-header fade-in">
      <h2>用户管理</h2>
      <p>管理系统管理员与运营人员账号</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索用户姓名或账号…" />
        </div>
        <select class="form-control filter-select" v-model="roleFilter">
          <option value="all">全部角色</option>
          <option value="超级管理员">超级管理员</option>
          <option value="系统管理员">系统管理员</option>
          <option value="运营管理员">运营管理员</option>
          <option value="审计管理员">审计管理员</option>
        </select>
        <select class="form-control filter-select" v-model="statusFilter">
          <option value="all">全部状态</option>
          <option value="active">启用</option>
          <option value="inactive">禁用</option>
        </select>
        <span class="record-count">共 {{ filteredUsers.length }} 条记录</span>
        <button class="btn btn-primary btn-sm" @click="openAddModal">+ 新增用户</button>
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th v-for="col in columns" :key="col.key">{{ col.label }}</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in filteredUsers" :key="user.id">
              <td>{{ user.id }}</td>
              <td><strong>{{ user.name }}</strong></td>
              <td>{{ user.account }}</td>
              <td><span class="badge badge-accent">{{ user.role }}</span></td>
              <td>{{ user.phone }}</td>
              <td><span class="status-tag" :class="user.status === 'active' ? 'active' : 'inactive'">{{ user.status === 'active' ? '启用' : '禁用' }}</span></td>
              <td>{{ user.createdAt }}</td>
              <td>
                <div class="table-actions">
                  <button class="btn btn-sm btn-ghost" @click="openEditModal(user)">编辑</button>
                  <button v-if="user.status === 'active'" class="btn btn-sm btn-ghost" style="color:var(--warning);" @click="toggleUserStatus(user)">禁用</button>
                  <button v-else class="btn btn-sm btn-ghost" style="color:var(--success);" @click="toggleUserStatus(user)">启用</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- Add/Edit Modal -->
    <div class="modal-overlay" :class="modalOpen ? 'open' : ''" @click.self="closeModal">
      <div class="modal">
        <div class="modal-header">
          <h3>{{ editingUser ? '编辑用户' : '新增用户' }}</h3>
          <button class="modal-close" @click="closeModal">&times;</button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label class="required">用户姓名</label>
            <input type="text" class="form-control" v-model="form.name" placeholder="请输入姓名" />
          </div>
          <div class="form-row">
            <div class="form-group">
              <label class="required">账号</label>
              <input type="text" class="form-control" v-model="form.account" placeholder="登录账号" />
            </div>
            <div class="form-group">
              <label>手机号</label>
              <input type="text" class="form-control" v-model="form.phone" placeholder="手机号码" />
            </div>
          </div>
          <div class="form-group">
            <label class="required">角色</label>
            <select class="form-control" v-model="form.role">
              <option value="超级管理员">超级管理员</option>
              <option value="系统管理员">系统管理员</option>
              <option value="运营管理员">运营管理员</option>
              <option value="审计管理员">审计管理员</option>
            </select>
          </div>
          <div v-if="!editingUser" class="form-group">
            <label class="required">初始密码</label>
            <input type="password" class="form-control" v-model="form.password" placeholder="设置初始密码" />
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" @click="closeModal">取消</button>
          <button class="btn btn-primary" @click="saveUser">{{ editingUser ? '保存' : '创建' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockUsers } from '@/data/mockData'

const searchQuery = ref('')
const roleFilter = ref('all')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingUser = ref(null)

const columns = [
  { key: 'id', label: '用户 ID' },
  { key: 'name', label: '用户姓名' },
  { key: 'account', label: '账号' },
  { key: 'role', label: '角色' },
  { key: 'phone', label: '手机号' },
  { key: 'status', label: '状态' },
  { key: 'createdAt', label: '创建时间' },
]

const form = ref({ name: '', account: '', phone: '', role: '运营管理员', password: '' })

const filteredUsers = computed(() => {
  return mockUsers.filter((u: any) => {
    if (searchQuery.value && !u.name.includes(searchQuery.value) && !u.account.includes(searchQuery.value)) return false
    if (roleFilter.value !== 'all' && u.role !== roleFilter.value) return false
    if (statusFilter.value !== 'all' && u.status !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingUser.value = null
  form.value = { name: '', account: '', phone: '', role: '运营管理员', password: '' }
  modalOpen.value = true
}

function openEditModal(user: any) {
  editingUser.value = user
  form.value = { name: user.name, account: user.account, phone: user.phone, role: user.role, password: '' }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingUser.value = null
}

function saveUser() {
  if (!form.value.name || !form.value.account) return
  if (editingUser.value) {
    Object.assign(editingUser.value, { name: form.value.name, account: form.value.account, phone: form.value.phone, role: form.value.role })
  } else {
    mockUsers.unshift({
      id: mockUsers.length + 1,
      name: form.value.name,
      account: form.value.account,
      role: form.value.role,
      phone: form.value.phone || '-',
      status: 'active',
      createdAt: new Date().toISOString().slice(0, 10),
    })
  }
  closeModal()
}

function toggleUserStatus(user: any) {
  user.status = user.status === 'active' ? 'inactive' : 'active'
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); transition: border-color 0.15s; }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 110px; padding: 7px 28px 7px 10px; font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 4px; }
</style>
