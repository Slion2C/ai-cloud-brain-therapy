<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="rx-count">共 {{ filteredRx.length }} 项</span>
      </div>

      <div v-if="loading" class="state-box">
        <div class="spinner"></div>
        <h3>加载中...</h3>
        <p>正在获取处方列表</p>
      </div>

      <div v-else-if="filteredRx.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>
        <h3>暂无待处理处方</h3>
        <p>所有处方已处理完毕</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>药品</th>
              <th>开单医生</th>
              <th>开单时间</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="rx in filteredRx" :key="rx.id">
              <td><strong>{{ rx.patient }}</strong></td>
              <td>{{ rx.drug }}</td>
              <td>{{ rx.doctor }}</td>
              <td>{{ rx.date }}</td>
              <td><span class="status-tag" :class="statusClass(rx)">{{ statusLabel(rx) }}</span></td>
              <td>
                <button v-if="rx.status === 'approved'" class="btn btn-sm btn-primary" @click="dispenseRx(rx.id)">确认发药</button>
                <span v-else class="btn btn-sm btn-ghost" style="color:var(--muted);cursor:default;">{{ rx.status === 'dispensed' ? '已发药' : '待审核' }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

const { fetchPharmacyDispenseList, confirmPharmacyDispense } = useDoctorPharmacy()

const loading = ref(false)
const allRx = ref([])
const activeTab = ref('approved')
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

const tabs = [
  { key: 'approved', label: '待发药' },
  { key: 'dispensed', label: '已发药' },
  { key: 'all', label: '全部' },
]

const filteredRx = computed(() => {
  if (activeTab.value === 'all') return allRx.value
  return allRx.value.filter(r => r.status === activeTab.value)
})

function statusClass(rx) {
  return rx.status === 'dispensed' ? 'done' : (rx.status === 'approved' ? 'wait' : '')
}

function statusLabel(rx) {
  const map = { approved: '待发药', dispensed: '已发药' }
  return map[rx.status] || rx.status
}

function showToastMsg(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function mapApiStatus(apiStatus) {
  if (apiStatus === 'PENDING_DISPENSE') return 'approved'
  if (apiStatus === 'DISPENSED') return 'dispensed'
  return apiStatus
}

onMounted(async () => {
  loading.value = true
  try {
    const data = await fetchPharmacyDispenseList()
    allRx.value = data.map(rx => ({
      id: rx.prescriptionId,
      patient: rx.patientName,
      drug: (rx.items || []).map(i => i.drugName).join('、') || rx.diagnosis,
      doctor: '',
      date: '',
      status: mapApiStatus(rx.status),
    }))
  } catch (e) {
    console.error('获取发药列表失败', e)
    allRx.value = []
  } finally {
    loading.value = false
  }
})

async function dispenseRx(id) {
  try {
    await confirmPharmacyDispense({ prescriptionId: id })
    const rx = allRx.value.find(r => r.id === id)
    if (rx) rx.status = 'dispensed'
    showToastMsg('发药成功', 'success')
  } catch (e) {
    console.error('发药失败', e)
    showToastMsg('发药失败，请重试', 'danger')
  }
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.rx-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
