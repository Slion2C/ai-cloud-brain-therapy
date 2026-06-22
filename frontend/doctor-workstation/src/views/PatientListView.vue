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
        <el-table :data="sortedPatients" stripe style="width: 100%" @row-click="(row) => rememberPatient(row)" empty-text="暂无匹配患者">
          <el-table-column prop="queueNo" label="排队号" width="90" sortable />
          <el-table-column label="患者姓名" width="140" sortable>
            <template #default="{ row }">
              <strong>{{ row.patientName || '-' }}</strong>
              <span v-if="isHighRisk(row.riskLevel)" class="high-dot" title="高风险"></span>
            </template>
          </el-table-column>
          <el-table-column prop="age" label="年龄" width="70" sortable />
          <el-table-column prop="gender" label="性别" width="70" sortable />
          <el-table-column label="主诉摘要" min-width="200">
            <template #default="{ row }">
              <span class="truncate" :title="row.chiefComplaint">{{ row.chiefComplaint }}</span>
            </template>
          </el-table-column>
          <el-table-column label="风险等级" width="100" sortable prop="riskLevel">
            <template #default="{ row }">
              <el-tag :type="riskTagType(row.riskLevel)" size="small">{{ row.riskLevel || '未评估' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="就诊状态" width="100" sortable prop="status">
            <template #default="{ row }">
              <el-tag :type="statusTagType(row.status)" size="small" effect="plain">{{ row.statusLabel || row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="navigateTo(`/patient-detail?registrationId=${row.registrationId}`, row)">详情</el-button>
              <el-button size="small" @click="navigateTo(`/medical-records?registrationId=${row.registrationId}&patientId=${row.patientId}`, row)">病历</el-button>
              <el-button v-if="row.status === 'PENDING'" type="primary" size="small" @click="navigateTo(`/consultation-record?registrationId=${row.registrationId}&patientId=${row.patientId}`, row)">问诊</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
const { fetchDoctorPatientQueue, saveCurrentPatientContext } = useDoctorPatient()

const router = useRouter()
const loading = ref(true)
const errorMsg = ref('')
const searchQuery = ref('')
const riskFilter = ref('all')
const statusFilter = ref('all')
const allPatients = ref([])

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
  return filteredPatients.value
})

function riskCategory(riskLevel) {
  if (!riskLevel) return 'unknown'
  if (riskLevel.includes('高')) return 'high'
  if (riskLevel.includes('中')) return 'mid'
  if (riskLevel.includes('低')) return 'low'
  return 'unknown'
}

function isHighRisk(riskLevel) {
  return riskCategory(riskLevel) === 'high'
}

function riskTagType(riskLevel) {
  const category = riskCategory(riskLevel)
  if (category === 'high') return 'danger'
  if (category === 'mid') return 'warning'
  if (category === 'low') return 'success'
  return 'info'
}

function statusTagType(status) {
  return {
    PENDING: 'info',
    IN_PROGRESS: 'primary',
    COMPLETED: 'success',
    CANCELLED: 'info',
  }[status] || 'info'
}

function navigateTo(path, patient) {
  rememberPatient(patient)
  router.push(path)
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
.high-dot { display: inline-block; width: 7px; height: 7px; border-radius: 50%; background: var(--danger); margin-left: 6px; vertical-align: middle; }
</style>
