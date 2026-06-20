<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true">
            <circle cx="7" cy="7" r="5" />
            <path d="M11 11l3.5 3.5" />
          </svg>
          <label for="patient-search" class="visually-hidden">搜索患者</label>
          <input id="patient-search" type="text" class="search-input" v-model="searchQuery" placeholder="搜索患者姓名或主诉" />
        </div>
        <select class="form-control filter-select" v-model="riskFilter">
          <option value="all">全部风险</option>
          <option value="high">高风险</option>
          <option value="mid">中风险</option>
          <option value="low">低风险</option>
          <option value="unknown">未评估</option>
        </select>
        <select class="form-control filter-select" v-model="statusFilter">
          <option value="all">全部状态</option>
          <option value="PENDING">待就诊</option>
          <option value="IN_PROGRESS">就诊中</option>
          <option value="COMPLETED">已完成</option>
          <option value="CANCELLED">已取消</option>
        </select>
        <span class="patient-count">共 {{ filteredPatients.length }} 位患者</span>
      </div>

      <div v-if="errorMsg" class="alert alert-danger state-alert" role="alert">
        <span>!</span><span>{{ errorMsg }}</span>
      </div>

      <div v-if="loading" class="state-box">
        <div class="spinner"></div>
        <h3>加载中...</h3>
        <p>正在获取今日挂号患者列表</p>
      </div>

      <div v-else-if="filteredPatients.length === 0" class="state-box">
        <svg class="state-icon" viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5">
          <rect x="3" y="2" width="18" height="20" rx="2" />
          <path d="M9 10h6" />
          <path d="M9 14h6" />
          <path d="M9 18h3" />
        </svg>
        <h3>暂无匹配患者</h3>
        <p>尝试调整筛选条件</p>
        <button class="btn btn-primary mt-md" @click="resetFilters">重置筛选</button>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <caption class="visually-hidden">今日挂号患者列表</caption>
          <thead>
            <tr>
              <th v-for="col in columns" :key="col.key" class="sortable-th" :class="{ sorted: sortKey === col.key }" @click="toggleSort(col.key)">
                {{ col.label }}
                <span v-if="sortKey === col.key" class="sort-arrow">{{ sortDir === 'asc' ? '▲' : '▼' }}</span>
              </th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="patient in sortedPatients" :key="patient.registrationId" class="patient-row" :class="{ high: isHighRisk(patient.riskLevel) }">
              <td><strong>{{ patient.queueNo || '-' }}</strong></td>
              <td>
                <strong>{{ patient.patientName }}</strong>
                <span v-if="isHighRisk(patient.riskLevel)" class="high-dot" title="高风险"></span>
              </td>
              <td>{{ patient.age || '-' }}</td>
              <td>{{ patient.gender || '-' }}</td>
              <td class="complaint-cell truncate" :title="patient.chiefComplaint">{{ patient.chiefComplaint }}</td>
              <td><span :class="['badge', riskBadgeClass(patient.riskLevel)]">{{ patient.riskLevel || '未评估' }}</span></td>
              <td><span class="status-tag" :class="statusClass(patient.status)">{{ patient.statusLabel || patient.status }}</span></td>
              <td>
                <div class="table-actions">
                  <router-link :to="`/patient-detail?registrationId=${patient.registrationId}`" class="btn btn-sm btn-ghost" @click="rememberPatient(patient)">详情</router-link>
                  <router-link :to="`/medical-records?registrationId=${patient.registrationId}&patientId=${patient.patientId}`" class="btn btn-sm btn-ghost" @click="rememberPatient(patient)">病历</router-link>
                  <router-link v-if="patient.status === 'PENDING'" :to="`/consultation-record?registrationId=${patient.registrationId}&patientId=${patient.patientId}`" class="btn btn-sm btn-primary" @click="rememberPatient(patient)">问诊</router-link>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { fetchDoctorPatientQueue, saveCurrentPatientContext } from '@/api/client'

const loading = ref(true)
const errorMsg = ref('')
const searchQuery = ref('')
const riskFilter = ref('all')
const statusFilter = ref('all')
const sortKey = ref('queueNo')
const sortDir = ref('asc')
const allPatients = ref([])

const columns = [
  { key: 'queueNo', label: '排队号' },
  { key: 'patientName', label: '患者姓名' },
  { key: 'age', label: '年龄' },
  { key: 'gender', label: '性别' },
  { key: 'chiefComplaint', label: '主诉摘要' },
  { key: 'riskLevel', label: '风险等级' },
  { key: 'status', label: '就诊状态' },
]

const filteredPatients = computed(() => {
  const keyword = searchQuery.value.trim()
  return allPatients.value.filter(patient => {
    if (keyword && !`${patient.patientName || ''}${patient.chiefComplaint || ''}`.includes(keyword)) return false
    if (riskFilter.value !== 'all' && riskCategory(patient.riskLevel) !== riskFilter.value) return false
    if (statusFilter.value !== 'all' && patient.status !== statusFilter.value) return false
    return true
  })
})

const sortedPatients = computed(() => {
  const list = [...filteredPatients.value]
  const key = sortKey.value
  const direction = sortDir.value === 'asc' ? 1 : -1
  list.sort((a, b) => {
    let cmp
    if (key === 'riskLevel') {
      cmp = riskWeight(a.riskLevel) - riskWeight(b.riskLevel)
    } else if (key === 'status') {
      cmp = statusWeight(a.status) - statusWeight(b.status)
    } else {
      const va = a[key] ?? ''
      const vb = b[key] ?? ''
      cmp = typeof va === 'number' ? va - vb : String(va).localeCompare(String(vb), 'zh-CN')
    }
    return cmp * direction
  })
  return list
})

function toggleSort(key) {
  if (sortKey.value === key) {
    sortDir.value = sortDir.value === 'asc' ? 'desc' : 'asc'
  } else {
    sortKey.value = key
    sortDir.value = 'asc'
  }
}

function riskCategory(riskLevel) {
  if (!riskLevel) return 'unknown'
  if (riskLevel.includes('高')) return 'high'
  if (riskLevel.includes('中')) return 'mid'
  if (riskLevel.includes('低')) return 'low'
  return 'unknown'
}

function riskWeight(riskLevel) {
  return { high: 3, mid: 2, low: 1, unknown: 0 }[riskCategory(riskLevel)]
}

function statusWeight(status) {
  return { PENDING: 1, IN_PROGRESS: 2, COMPLETED: 3, CANCELLED: 4 }[status] || 9
}

function isHighRisk(riskLevel) {
  return riskCategory(riskLevel) === 'high'
}

function riskBadgeClass(riskLevel) {
  const category = riskCategory(riskLevel)
  if (category === 'high') return 'badge-danger'
  if (category === 'mid') return 'badge-warning'
  if (category === 'low') return 'badge-success'
  return 'badge-info'
}

function statusClass(status) {
  return {
    PENDING: 'wait',
    IN_PROGRESS: 'treating',
    COMPLETED: 'done',
    CANCELLED: 'cancelled',
  }[status] || 'wait'
}

function resetFilters() {
  searchQuery.value = ''
  riskFilter.value = 'all'
  statusFilter.value = 'all'
}

function rememberPatient(patient) {
  saveCurrentPatientContext({
    registrationId: patient.registrationId,
    patientId: patient.patientId,
    patientName: patient.patientName,
    registrationNo: patient.registrationNo,
  })
}

async function loadPatients() {
  loading.value = true
  errorMsg.value = ''
  try {
    allPatients.value = await fetchDoctorPatientQueue()
  } catch (error) {
    errorMsg.value = error.message || '患者队列加载失败'
    allPatients.value = []
  } finally {
    loading.value = false
  }
}

onMounted(loadPatients)
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); transition: border-color 0.15s; }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 100px; padding: 7px 28px 7px 10px; font-size: 13px; }
.patient-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.state-alert { margin: 14px 20px 0; }
.patient-row.high td { background: color-mix(in oklch, var(--danger) 5%, transparent); }
.table-actions { display: flex; gap: 6px; }
.complaint-cell { max-width: 320px; }
.sortable-th { cursor: pointer; user-select: none; white-space: nowrap; }
.sortable-th:hover, .sortable-th.sorted { color: var(--accent); }
.sort-arrow { font-size: 9px; margin-left: 2px; }
.high-dot { display: inline-block; width: 7px; height: 7px; border-radius: 50%; background: var(--danger); margin-left: 6px; vertical-align: middle; }
.status-tag.cancelled { background: var(--border); color: var(--muted); }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
</style>
