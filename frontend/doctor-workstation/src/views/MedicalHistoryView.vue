<template>
  <div class="records-root">
    <!-- 顶部筛选 -->
    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="patient-search" class="visually-hidden">搜索患者</label>
          <input id="patient-search" type="text" v-model="searchQuery" placeholder="按患者姓名 / 排队号 / ID 搜索…" class="search-input" />
        </div>
        <div v-if="selectedPatient" class="filter-status">
          当前患者：<strong>{{ selectedPatient.name }}</strong> · {{ selectedPatient.queNo }} 号
          <button type="button" class="btn-link" @click="clearSelection">清除</button>
        </div>
      </div>
    </div>

    <!-- 主体：患者列表 → 选择后展示病历 -->
    <div v-if="!selectedPatient" class="patient-pick">
      <div class="pick-header">候诊患者</div>
      <div class="pick-list">
        <button
          v-for="p in allPatients"
          :key="p.id"
          type="button"
          class="pick-item"
          :class="'risk-' + p.risk"
          @click="selectPatient(p)"
        >
          <div class="pick-avatar" :class="'risk-' + p.risk">{{ p.name[0] }}</div>
          <div class="pick-info">
            <div class="pick-line1">
              <strong>{{ p.name }}</strong>
              <span class="pick-no">{{ p.queNo }} 号</span>
              <span v-if="p.risk === 'high'" class="pick-risk">高风险</span>
            </div>
            <div class="pick-line2">{{ p.complaint }}</div>
          </div>
          <span class="pick-arrow" aria-hidden="true">→</span>
        </button>
      </div>
    </div>

    <div v-else class="records-grid">
      <!-- 左侧：病历列表 -->
      <aside class="records-list-pane">
        <div class="list-header">
          <h3>{{ selectedPatient.name }} 的病历</h3>
          <span class="list-count">{{ patientRecords.length }} 条</span>
        </div>
        <div v-if="patientRecords.length === 0" class="empty-hint">该患者尚无病历</div>
        <ul v-else class="record-list" role="listbox" aria-label="病历列表">
          <li
            v-for="(r, idx) in patientRecords"
            :key="r.id"
            class="record-item"
            :class="{ active: selectedRecordId === r.id }"
            role="option"
            :aria-selected="selectedRecordId === r.id"
            @click="selectRecord(r.id)"
          >
            <div class="record-item-header">
              <span class="record-id">{{ patientRecords.length - idx }} 次就诊</span>
              <span class="record-date">{{ formatDate(r.createdAt) }}</span>
            </div>
            <div class="record-diagnosis">{{ r.fields.diagnosis || '(无诊断)' }}</div>
            <div class="record-meta">
              <span class="badge badge-success">已确认</span>
              <span class="muted">{{ r.doctorName }}</span>
            </div>
          </li>
        </ul>
      </aside>

      <!-- 右侧：病历详情 -->
      <main class="records-detail-pane">
        <div v-if="!selectedRecord" class="state-box">
          <p class="muted">从左侧选择一条病历查看详情</p>
        </div>
        <div v-else class="detail-card">
          <header class="detail-header">
            <div>
              <h2>{{ selectedRecord.patientName }} · {{ selectedRecord.queNo }} 号</h2>
              <div class="detail-meta">
                病历 ID: {{ selectedRecord.id }} · {{ formatDateTime(selectedRecord.createdAt) }} · {{ selectedRecord.doctorName }}
              </div>
            </div>
            <span class="badge badge-success">已确认</span>
          </header>

          <div class="detail-body">
            <div class="field">
              <div class="field-label">主诉</div>
              <div class="field-value">{{ selectedRecord.fields.chiefComplaint || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">现病史</div>
              <div class="field-value">{{ selectedRecord.fields.presentHistory || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">既往史</div>
              <div class="field-value">{{ selectedRecord.fields.pastHistory || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">体格检查</div>
              <div class="field-value">{{ selectedRecord.fields.physicalExam || '—' }}</div>
            </div>
            <div class="field">
              <div class="field-label">初步诊断</div>
              <div class="field-value diagnosis">{{ selectedRecord.fields.diagnosis || '—' }}</div>
            </div>
          </div>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'

const { fetchDoctorPatientQueue } = useDoctorPatient()
const { fetchDoctorMedicalRecords } = useDoctorConsultation()

const searchQuery = ref('')
const selectedPatientId = ref(null)
const selectedRecordId = ref(null)
const queuePatients = ref([])
const records = ref([])

onMounted(async () => {
  try {
    const data = await fetchDoctorPatientQueue()
    queuePatients.value = (data || []).map(p => ({
      id: p.patientId,
      name: p.patientName,
      queNo: p.queueNo,
      risk: p.riskLevel,
      complaint: p.chiefComplaint,
      patientId: p.patientId,
      registrationId: p.registrationId,
    }))
  } catch {
    // API failure — keep empty list
  }
})

const allPatients = computed(() => {
  const q = (searchQuery.value || '').trim()
  const riskWeight = { high: 3, mid: 2, low: 1 }
  const list = q
    ? queuePatients.value.filter(p => p.name.includes(q) || p.queNo.includes(q) || String(p.id).includes(q))
    : [...queuePatients.value]
  return list.sort((a, b) => riskWeight[b.risk] - riskWeight[a.risk] || a.queNo.localeCompare(b.queNo))
})

const selectedPatient = computed(() =>
  selectedPatientId.value
    ? queuePatients.value.find(p => p.id === selectedPatientId.value)
    : null
)

const patientRecords = computed(() =>
  selectedPatient.value ? records.value : []
)

const selectedRecord = computed(() =>
  selectedRecordId.value
    ? records.value.find(r => r.id === selectedRecordId.value)
    : null
)

async function loadPatientRecords(patient) {
  try {
    const data = await fetchDoctorMedicalRecords(patient.id)
    records.value = (data || []).map(r => ({
      id: 'rec-' + r.recordId,
      patientId: patient.id,
      patientName: patient.name,
      queNo: patient.queNo,
      doctorId: 0,
      doctorName: r.doctorName || '',
      createdAt: r.visitTime || '',
      status: 'confirmed',
      fields: {
        chiefComplaint: r.chiefComplaint || '',
        presentHistory: r.presentIllness || '',
        pastHistory: r.pastHistory || '',
        physicalExam: r.physicalExam || '',
        diagnosis: r.diagnosis || '',
      },
    }))
  } catch {
    records.value = []
  }
}

function selectPatient(p) {
  selectedPatientId.value = p.id
  searchQuery.value = ''
  selectedRecordId.value = null
  loadPatientRecords(p)
}

function clearSelection() {
  selectedPatientId.value = null
  selectedRecordId.value = null
  searchQuery.value = ''
  records.value = []
}

function selectRecord(id) {
  selectedRecordId.value = id
}

function formatDate(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

function formatDateTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
</script>

<style scoped>
.records-root { display: flex; flex-direction: column; gap: 14px; }

.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 240px; }
.search-icon { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 7px 10px 7px 30px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-status { display: flex; align-items: center; gap: 8px; font: 400 13px/1.4 var(--font-body); color: var(--muted); }
.btn-link { background: transparent; border: 0; color: var(--accent); cursor: pointer; font: 500 12px/1 var(--font-body); padding: 2px 4px; }
.btn-link:hover { text-decoration: underline; }

.records-grid { display: grid; grid-template-columns: 360px 1fr; gap: 14px; min-height: 480px; }

.records-list-pane { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 14px 0; overflow: hidden; display: flex; flex-direction: column; }
.list-header { display: flex; align-items: baseline; justify-content: space-between; padding: 0 18px 10px; border-bottom: 1px solid var(--border); }
.list-header h3 { font: 600 14px/1 var(--font-display); margin: 0; }
.list-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }

.record-list { list-style: none; padding: 0; margin: 0; overflow-y: auto; flex: 1; }
.record-item { padding: 10px 18px; border-bottom: 1px solid var(--border); cursor: pointer; transition: background 0.12s; }
.record-item:hover { background: var(--fg-soft); }
.record-item.active { background: var(--accent-soft); }
.record-item-header { display: flex; justify-content: space-between; align-items: baseline; }
.record-id { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.record-date { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.record-diagnosis { font: 500 13px/1.4 var(--font-body); margin: 4px 0; }
.record-meta { display: flex; gap: 8px; align-items: center; font: 400 11px/1 var(--font-body); }
.muted { color: var(--muted); }

.records-detail-pane { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 0; }
.detail-card { display: flex; flex-direction: column; height: 100%; }
.detail-header { display: flex; justify-content: space-between; align-items: flex-start; padding: 18px 22px; border-bottom: 1px solid var(--border); gap: 12px; }
.detail-header h2 { font: 600 18px/1.3 var(--font-display); margin: 0 0 4px; }
.detail-meta { font: 400 12px/1.5 var(--font-body); color: var(--muted); }

.detail-body { padding: 18px 22px; display: flex; flex-direction: column; gap: 16px; }
.field { display: flex; flex-direction: column; gap: 4px; }
.field-label { font: 500 12px/1.3 var(--font-body); color: var(--muted); }
.field-value { font: 400 13px/1.6 var(--font-body); color: var(--fg); white-space: pre-wrap; }
.field-value.diagnosis { font-weight: 500; color: var(--accent); }

.state-box { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 60px 20px; gap: 8px; text-align: center; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); }
.state-box h3 { font: 600 14px/1.3 var(--font-body); margin: 0; }
.state-box p { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 24px 18px; text-align: center; }
/* 患者选择列表 */
.patient-pick { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); overflow: hidden; }
.pick-header { font: 500 11px/1 var(--font-mono); color: var(--muted); text-transform: uppercase; letter-spacing: 0.08em; padding: 12px 20px 8px; border-bottom: 1px solid var(--border); }
.pick-list { display: flex; flex-direction: column; }
.pick-item { display: flex; align-items: center; gap: 12px; width: 100%; padding: 12px 20px; border: 0; border-bottom: 1px solid var(--border); background: transparent; text-align: left; cursor: pointer; transition: background 0.12s; font: inherit; color: inherit; }
.pick-item:last-child { border-bottom: 0; }
.pick-item:hover { background: var(--fg-soft); }
.pick-item.risk-high { box-shadow: inset 4px 0 0 var(--danger); }
.pick-item.risk-mid { box-shadow: inset 4px 0 0 var(--warning); }
.pick-avatar { width: 36px; height: 36px; border-radius: 50%; display: grid; place-items: center; font: 600 13px/1 var(--font-display); flex-shrink: 0; }
.pick-avatar.risk-high { background: var(--danger-soft); color: var(--danger); }
.pick-avatar.risk-mid { background: var(--warning-soft); color: var(--warning); }
.pick-avatar.risk-low { background: var(--accent-soft); color: var(--accent); }
.pick-info { flex: 1; min-width: 0; }
.pick-line1 { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.pick-line1 strong { font: 600 14px/1.3 var(--font-display); }
.pick-no { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.pick-risk { font: 500 10px/1 var(--font-mono); padding: 1px 6px; border-radius: 999px; background: var(--danger-soft); color: var(--danger); }
.pick-line2 { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pick-records { font: 400 11px/1 var(--font-mono); color: var(--accent); background: var(--accent-soft); padding: 2px 8px; border-radius: 999px; flex-shrink: 0; }
.pick-arrow { color: var(--muted); flex-shrink: 0; font-size: 14px; }

.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
</style>