<template>
  <div>
    <div class="content-header fade-in">
      <h2>排班管理</h2>
      <p>管理医生出诊排班与号源</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索医生或科室…" clearable style="width:200px" />
        <el-select v-model="statusFilter" style="width:130px">
          <el-option value="all" label="全部状态" />
          <el-option value="active" label="生效" />
          <el-option value="inactive" label="停用" />
        </el-select>
        <span class="record-count">共 {{ filteredSchedules.length }} 条排班</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增排班</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredSchedules" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column prop="dept" label="科室" width="120" />
          <el-table-column prop="doctor" label="医生" width="120">
            <template #default="{ row }"><strong>{{ row.doctor }}</strong></template>
          </el-table-column>
          <el-table-column prop="date" label="日期" width="120" />
          <el-table-column prop="timeSlot" label="时段" width="150" />
          <el-table-column prop="maxCount" label="号源" width="70" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">{{ row.status === 'active' ? '生效' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button size="small" type="danger" plain @click="deleteSchedule(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingSchedule ? '编辑排班' : '新增排班'" width="560px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="科室" required>
              <el-select v-model="form.dept" style="width:100%">
                <el-option v-for="d in departments" :key="d" :value="d" :label="d" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="医生" required>
              <el-input v-model="form.doctor" placeholder="医生姓名" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="日期" required>
              <el-date-picker v-model="form.date" type="date" placeholder="选择日期" style="width:100%" value-format="YYYY-MM-DD" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="时段" required>
              <el-select v-model="form.timeSlot" style="width:100%">
                <el-option value="08:00-12:00" label="08:00-12:00" />
                <el-option value="13:00-17:00" label="13:00-17:00" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="号源数量" required>
          <el-input-number v-model="form.maxCount" :min="1" :max="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeModal">取消</el-button>
        <el-button type="primary" @click="saveSchedule">{{ editingSchedule ? '保存' : '创建' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockSchedules, mockDepartments } from '@/data/mockData'

const searchQuery = ref('')
const statusFilter = ref('all')
const modalOpen = ref(false)
const editingSchedule = ref<any>(null)

const departments = computed(() => [...new Set(mockDepartments.map((d: any) => d.name))])
const form = ref({ dept: '神经内科', doctor: '', date: '', timeSlot: '08:00-12:00', maxCount: 20 })

const filteredSchedules = computed(() => {
  return mockSchedules.filter((s: any) => {
    if (searchQuery.value && !s.doctor.includes(searchQuery.value) && !s.dept.includes(searchQuery.value)) return false
    if (statusFilter.value !== 'all' && s.status !== statusFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingSchedule.value = null
  form.value = { dept: '神经内科', doctor: '', date: '', timeSlot: '08:00-12:00', maxCount: 20 }
  modalOpen.value = true
}

function openEditModal(sch: any) {
  editingSchedule.value = sch
  form.value = { dept: sch.dept, doctor: sch.doctor, date: sch.date, timeSlot: sch.timeSlot, maxCount: sch.maxCount }
  modalOpen.value = true
}

function closeModal() {
  modalOpen.value = false
  editingSchedule.value = null
}

function saveSchedule() {
  if (!form.value.doctor || !form.value.date) return
  if (editingSchedule.value) {
    Object.assign(editingSchedule.value, form.value)
  } else {
    mockSchedules.unshift({ id: 'sch-' + Date.now(), ...form.value, status: 'active' })
  }
  closeModal()
}

function deleteSchedule(sch: any) {
  const idx = mockSchedules.indexOf(sch)
  if (idx > -1) mockSchedules.splice(idx, 1)
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
