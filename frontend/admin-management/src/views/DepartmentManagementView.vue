<template>
  <div>
    <div class="content-header fade-in">
      <h2>科室管理</h2>
      <p>管理全院科室信息与启用状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索科室名称…" />
        </div>
        <select class="form-control filter-select" v-model="statusFilter">
          <option value="all">全部状态</option>
          <option value="active">启用</option>
          <option value="inactive">禁用</option>
        </select>
        <span class="record-count">共 {{ filteredDepts.length }} 个科室</span>
        <button class="btn btn-primary btn-sm" @click="openAddModal">+ 新增科室</button>
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>科室 ID</th>
              <th>科室名称</th>
              <th>上级科室</th>
              <th>科室介绍</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="dept in filteredDepts" :key="dept.id">
              <td>{{ dept.id }}</td>
              <td><strong>{{ dept.name }}</strong></td>
              <td>{{ dept.parent }}</td>
              <td class="truncate" :title="dept.intro" style="max-width:300px;">{{ dept.intro }}</td>
              <td><span class="status-tag" :class="dept.status === 'active' ? 'active' : 'inactive'">{{ dept.status === 'active' ? '启用' : '禁用' }}</span></td>
              <td>
                <div class="table-actions">
                  <button class="btn btn-sm btn-ghost" @click="openEditModal(dept)">编辑</button>
                  <button v-if="dept.status === 'active'" class="btn btn-sm btn-ghost" style="color:var(--warning);" @click="toggleDeptStatus(dept)">禁用</button>
                  <button v-else class="btn btn-sm btn-ghost" style="color:var(--success);" @click="toggleDeptStatus(dept)">启用</button>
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
          <h3>{{ editingDept ? '编辑科室' : '新增科室' }}</h3>
          <button class="modal-close" @click="closeModal">&times;</button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label class="required">科室名称</label>
            <input type="text" class="form-control" v-model="form.name" placeholder="如：神经内科" />
          </div>
          <div class="form-group">
            <label>上级科室分类</label>
            <select class="form-control" v-model="form.parent">
              <option value="内科">内科</option>
              <option value="外科">外科</option>
              <option value="临床科室">临床科室</option>
              <option value="医技科室">医技科室</option>
            </select>
          </div>
          <div class="form-group">
            <label>科室介绍</label>
            <textarea class="form-control" v-model="form.intro" placeholder="简要介绍科室职能和诊疗范围" rows="3"></textarea>
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" @click="closeModal">取消</button>
          <button class="btn btn-primary" @click="saveDept">{{ editingDept ? '保存' : '创建' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockDepartments } from '@/data/mockData'

const searchQuery = ref('')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingDept = ref(null)

const form = ref({ name: '', parent: '内科', intro: '' })

const filteredDepts = computed(() => {
  return mockDepartments.filter((d: any) => {
    if (searchQuery.value && !d.name.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all' && d.status !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingDept.value = null
  form.value = { name: '', parent: '内科', intro: '' }
  modalOpen.value = true
}

function openEditModal(dept: any) {
  editingDept.value = dept
  form.value = { name: dept.name, parent: dept.parent, intro: dept.intro }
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
    mockDepartments.unshift({
      id: 'dept-' + String(mockDepartments.length + 1).padStart(3, '0'),
      name: form.value.name,
      parent: form.value.parent,
      intro: form.value.intro,
      status: 'active',
    })
  }
  closeModal()
}

function toggleDeptStatus(dept: any) {
  dept.status = dept.status === 'active' ? 'inactive' : 'active'
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 110px; padding: 7px 28px 7px 10px; font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 4px; }
</style>
