<template>
  <div>
    <div class="content-header fade-in">
      <h2>排班管理</h2>
      <p>管理医生排班、出诊时间与接诊量</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap" style="max-width:160px;">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><rect x="3" y="4" width="10" height="10" rx="1.5"/><path d="M3 7h10M6 4V2M10 4V2"/></svg>
          <input type="date" class="search-input" v-model="dateFilter" placeholder="选择日期" style="padding-left:30px;" />
        </div>
        <select class="form-control filter-select" v-model="deptFilter">
          <option value="all">全部科室</option>
          <option v-for="d in departments" :key="d" :value="d">{{ d }}</option>
        </select>
        <select class="form-control filter-select" v-model="doctorFilter">
          <option value="all">全部医生</option>
          <option v-for="doc in doctors" :key="doc.id" :value="doc.name">{{ doc.name }}</option>
        </select>
        <span class="record-count">共 {{ filteredSchedules.length }} 条排班</span>
        <button class="btn btn-primary btn-sm" @click="openAddModal">+ 新增排班</button>
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>排班 ID</th>
              <th>科室</th>
              <th>医生</th>
              <th>出诊日期</th>
              <th>出诊时间段</th>
              <th>最大接诊量</th>
              <th>排班状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="sch in filteredSchedules" :key="sch.id">
              <td>{{ sch.id }}</td>
              <td>{{ sch.dept }}</td>
              <td><strong>{{ sch.doctor }}</strong></td>
              <td>{{ sch.date }}</td>
              <td>{{ sch.timeSlot }}</td>
              <td>{{ sch.maxCount }} 人</td>
              <td><span class="status-tag" :class="sch.status === 'active' ? 'active' : 'inactive'">{{ sch.status === 'active' ? '正常' : '已取消' }}</span></td>
              <td>
                <div class="table-actions">
                  <button class="btn btn-sm btn-ghost" @click="openEditModal(sch)">编辑</button>
                  <button class="btn btn-sm btn-ghost" style="color:var(--danger);" @click="deleteSchedule(sch)">删除</button>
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
          <h3>{{ editingSchedule ? '编辑排班' : '新增排班' }}</h3>
          <button class="modal-close" @click="closeModal">&times;</button>
        </div>
        <div class="modal-body">
          <div class="form-row">
            <div class="form-group">
              <label class="required">科室</label>
              <select class="form-control" v-model="form.dept">
                <option v-for="d in departments" :key="d" :value="d">{{ d }}</option>
              </select>
            </div>
            <div class="form-group">
              <label class="required">医生</label>
              <select class="form-control" v-model="form.doctor">
                <option v-for="doc in doctors" :key="doc.id" :value="doc.name">{{ doc.name }}</option>
              </select>
            </div>
          </div>
          <div class="form-row">
            <div class="form-group">
              <label class="required">出诊日期</label>
              <input type="date" class="form-control" v-model="form.date" />
            </div>
            <div class="form-group">
              <label class="required">出诊时间段</label>
              <select class="form-control" v-model="form.timeSlot">
                <option value="08:00-12:00">08:00-12:00（上午）</option>
                <option value="13:00-17:00">13:00-17:00（下午）</option>
                <option value="08:00-17:00">08:00-17:00（全天）</option>
                <option value="18:00-21:00">18:00-21:00（晚间）</option>
              </select>
            </div>
          </div>
          <div class="form-group">
            <label>最大接诊量</label>
            <input type="number" class="form-control" v-model.number="form.maxCount" min="1" max="50" />
          </div>
        </div>
        <div class="modal-footer">
          <button class="btn btn-secondary" @click="closeModal">取消</button>
          <button class="btn btn-primary" @click="saveSchedule">{{ editingSchedule ? '保存' : '创建' }}</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockSchedules, mockDepartments, mockDoctors } from '@/data/mockData'

const dateFilter = ref('')
const deptFilter = ref('all')
const doctorFilter = ref('all')
const modalOpen = ref(false)
const editingSchedule = ref(null)

const departments = computed(() => [...new Set(mockDepartments.map((d: any) => d.name))])
const doctors = computed(() => mockDoctors.filter((d: any) => d.status === 'active'))

const form = ref({ dept: '神经内科', doctor: '', date: '', timeSlot: '08:00-12:00', maxCount: 20 })

const filteredSchedules = computed(() => {
  return mockSchedules.filter((s: any) => {
    if (dateFilter.value && s.date !== dateFilter.value) return false
    if (deptFilter.value !== 'all' && s.dept !== deptFilter.value) return false
    if (doctorFilter.value !== 'all' && s.doctor !== doctorFilter.value) return false
    return true
  })
})

function openAddModal() {
  editingSchedule.value = null
  form.value = { dept: '神经内科', doctor: doctors.value[0]?.name || '', date: '', timeSlot: '08:00-12:00', maxCount: 20 }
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
    mockSchedules.unshift({
      id: 'sch-' + String(mockSchedules.length + 1).padStart(3, '0'),
      ...form.value,
      status: 'active',
    })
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
.search-wrap { position: relative; flex: 1; min-width: 140px; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 110px; padding: 7px 28px 7px 10px; font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 4px; }
</style>
