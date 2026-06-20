<template>
  <div>
    <div class="content-header fade-in">
      <h2>医生管理</h2>
      <p>管理全院医生信息与出诊状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索医生姓名…" />
        </div>
        <select class="form-control filter-select" v-model="deptFilter">
          <option value="all">全部科室</option>
          <option v-for="d in departments" :key="d" :value="d">{{ d }}</option>
        </select>
        <select class="form-control filter-select" v-model="titleFilter">
          <option value="all">全部职称</option>
          <option value="主任医师">主任医师</option>
          <option value="副主任医师">副主任医师</option>
          <option value="主治医师">主治医师</option>
          <option value="主管检验师">主管检验师</option>
        </select>
        <span class="record-count">共 {{ filteredDoctors.length }} 位医生</span>
        <button class="btn btn-primary btn-sm" @click="openAddModal">+ 新增医生</button>
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>医生 ID</th>
              <th>医生姓名</th>
              <th>所属科室</th>
              <th>职称</th>
              <th>擅长方向</th>
              <th>出诊状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="doc in filteredDoctors" :key="doc.id">
              <td>{{ doc.id }}</td>
              <td><strong>{{ doc.name }}</strong></td>
              <td>{{ doc.dept }}</td>
              <td>{{ doc.title }}</td>
              <td class="truncate" :title="doc.specialty" style="max-width:200px;">{{ doc.specialty }}</td>
              <td><span class="status-tag" :class="doc.status === 'active' ? 'active' : 'inactive'">{{ doc.status === 'active' ? '出诊中' : '停诊' }}</span></td>
              <td>
                <div class="table-actions">
                  <button class="btn btn-sm btn-ghost" @click="openEditModal(doc)">编辑</button>
                  <button v-if="doc.status === 'active'" class="btn btn-sm btn-ghost" style="color:var(--warning);" @click="toggleDoctorStatus(doc)">停用</button>
                  <button v-else class="btn btn-sm btn-ghost" style="color:var(--success);" @click="toggleDoctorStatus(doc)">启用</button>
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
          <h3>{{ editingDoctor ? '编辑医生' : '新增医生' }}</h3>
          <button class="modal-close" @click="closeModal">&times;</button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label class="required">医生姓名</label>
            <input type="text" class="form-control" v-model="form.name" placeholder="请输入姓名" />
          </div>
          <div class="form-row">
            <div class="form-group">
              <label class="required">所属科室</label>
              <select class="form-control" v-model="form.dept">
                <option v-for="d in departments" :key="d" :value="d">{{ d }}</option>
              </select>
            </div>
            <div class="form-group">
              <label class="required">职称</label>
              <select class="form-control" v-model="form.title">
                <option value="主任医师">主任医师</option>
                <option value="副主任医师">副主任医师</option>
                <option value="主治医师">主治医师</option>
                <option value="住院医师">住院医师</option>
                <option value="主管检验师">主管检验师</option>
              </select>
            </div>
          </div>
          <div class="form-group">
            <label>擅长方向</label>
            <input type="text" class="form-control" v-model="form.specialty" placeholder="如：脑血管病、癫痫" />
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" @click="closeModal">取消</button>
          <button class="btn btn-primary" @click="saveDoctor">{{ editingDoctor ? '保存' : '创建' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockDoctors, mockDepartments } from '@/data/mockData'

const searchQuery = ref('')
const deptFilter = ref('all')
const titleFilter = ref('all')
const modalOpen = ref(false)
const editingDoctor = ref(null)

const departments = computed(() => [...new Set(mockDepartments.map((d: any) => d.name))])

const form = ref({ name: '', dept: '神经内科', title: '主治医师', specialty: '' })

const filteredDoctors = computed(() => {
  return mockDoctors.filter((d: any) => {
    if (searchQuery.value && !d.name.includes(searchQuery.value)) return false
    if (deptFilter.value !== 'all' && d.dept !== deptFilter.value) return false
    if (titleFilter.value !== 'all' && d.title !== titleFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingDoctor.value = null
  form.value = { name: '', dept: '神经内科', title: '主治医师', specialty: '' }
  modalOpen.value = true
}

function openEditModal(doc: any) {
  editingDoctor.value = doc
  form.value = { name: doc.name, dept: doc.dept, title: doc.title, specialty: doc.specialty }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingDoctor.value = null
}

function saveDoctor() {
  if (!form.value.name) return
  if (editingDoctor.value) {
    Object.assign(editingDoctor.value, { name: form.value.name, dept: form.value.dept, title: form.value.title, specialty: form.value.specialty })
  } else {
    mockDoctors.unshift({
      id: 'd-' + String(mockDoctors.length + 1).padStart(3, '0'),
      name: form.value.name,
      dept: form.value.dept,
      title: form.value.title,
      specialty: form.value.specialty,
      status: 'active',
    })
  }
  closeModal()
}

function toggleDoctorStatus(doc: any) {
  doc.status = doc.status === 'active' ? 'inactive' : 'active'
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
