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

      <!-- 患者候选下拉 -->
      <div v-if="searchQuery && matchedPatients.length > 0 && !selectedPatient" class="patient-suggest">
        <button
          v-for="p in matchedPatients.slice(0, 5)"
          :key="p.id"
          type="button"
          class="patient-suggest-item"
          @click="selectPatient(p)"
        >
          <span class="suggest-avatar">{{ p.name[0] }}</span>
          <span>{{ p.name }}</span>
          <span class="muted">{{ p.queNo }} 号 · {{ p.gender }}/{{ p.age }}</span>
        </button>
      </div>
    </div>

    <!-- 主体：列表 + 详情 -->
    <div v-if="!selectedPatient" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="3" y="2" width="18" height="20" rx="2"/><path d="M9 10h6"/><path d="M9 14h6"/><path d="M9 18h3"/></svg>
      <h3>请选择患者</h3>
      <p>在上方搜索框输入姓名、排队号或患者 ID</p>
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
import { ref, computed } from 'vue'
import { mockPatients } from '@/data/mockData'
import { useMedicalRecord } from '@/composables/useMedicalRecord'

const { records, getByPatient } = useMedicalRecord()

const searchQuery = ref('')
const selectedPatientId = ref(null)
const selectedRecordId = ref(null)

const matchedPatients = computed(() => {
  if (!searchQuery.value) return []
  const q = searchQuery.value.trim()
  return mockPatients.filter(p =>
    p.name.includes(q) ||
    p.queNo.includes(q) ||
    String(p.id).includes(q)
  )
})

const selectedPatient = computed(() =>
  selectedPatientId.value
    ? mockPatients.find(p => p.id === selectedPatientId.value)
    : null
)

const patientRecords = computed(() =>
  selectedPatient.value ? getByPatient(selectedPatient.value.id) : []
)

const selectedRecord = computed(() =>
  selectedRecordId.value
    ? records.value.find(r => r.id === selectedRecordId.value)
    : null
)

function selectPatient(p) {
  selectedPatientId.value = p.id
  searchQuery.value = ''
  selectedRecordId.value = null
}

function clearSelection() {
  selectedPatientId.value = null
  selectedRecordId.value = null
  searchQuery.value = ''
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

.patient-suggest { display: flex; flex-direction: column; border-top: 1px solid var(--border); padding: 4px 0; }
.patient-suggest-item { display: flex; align-items: center; gap: 10px; padding: 8px 20px; border: 0; background: transparent; text-align: left; cursor: pointer; font: 400 13px/1.4 var(--font-body); }
.patient-suggest-item:hover { background: var(--fg-soft); }
.suggest-avatar { width: 24px; height: 24px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 11px/1 var(--font-display); }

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
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
</style>