<template>
  <div class="records-root">
    <!-- 顶部筛选 -->
    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="patient-search" class="visually-hidden">搜索患者</label>
          <input id="patient-search" type="text" v-model="searchQuery" placeholder="按患者姓名 / 排队号搜索…" class="search-input" />
        </div>
        <div v-if="selectedPatient" class="filter-status">
          当前患者：<strong>{{ selectedPatient.name }}</strong> · {{ selectedPatient.queNo }} 号
          <button type="button" class="btn-link" @click="clearSelection">清除</button>
        </div>
      </div>
    </div>

    <!-- 主体：患者列表 → 选择后展示病历 -->
    <div v-if="!selectedPatient" class="patient-pick-layout">
      <section class="patient-pick">
        <div class="pick-header-row">
          <div class="pick-header">最近 7 天就诊患者</div>
          <span class="pick-count">{{ allPatients.length }} 位</span>
        </div>
        <p class="history-range">病历时间范围：最近 7 个自然日</p>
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
          <div v-if="allPatients.length === 0" class="empty-patients">最近 7 天没有已完成的就诊记录</div>
        </div>
      </section>

      <aside class="history-overview" aria-label="病历工作区说明">
        <span class="overview-kicker">病历工作区</span>
        <h2>从患者开始查看</h2>
        <p class="overview-copy">选择左侧患者后，右侧会展示最近 7 天的病历、诊断和问诊内容。</p>
        <div class="overview-metrics">
          <div class="overview-metric"><strong>{{ allPatients.length }}</strong><span>近 7 天患者</span></div>
          <div class="overview-metric"><strong>7 天</strong><span>病历范围</span></div>
        </div>
        <ol class="overview-steps">
          <li><span>01</span><div><strong>选择患者</strong><small>从近期就诊记录进入</small></div></li>
          <li><span>02</span><div><strong>查看病历</strong><small>按时间选择具体记录</small></div></li>
          <li><span>03</span><div><strong>转换实训</strong><small>仅当前挂号病历可转换</small></div></li>
        </ol>
      </aside>
    </div>

    <div v-else class="records-grid">
      <!-- 左侧：病历列表 -->
      <aside class="records-list-pane">
        <div class="list-header">
          <h3>{{ selectedPatient.name }} 的病历</h3>
          <span class="list-count">{{ patientRecords.length }} 条</span>
        </div>
        <div v-if="patientRecords.length === 0" class="empty-hint">最近 7 天内没有可显示的病历</div>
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
              <span class="record-scope" :class="isCurrentVisitRecord(r) ? 'record-scope-current' : 'record-scope-history'">
                {{ isCurrentVisitRecord(r) ? '当前挂号' : '历史挂号' }}
              </span>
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
                {{ formatDateTime(selectedRecord.createdAt) }} · {{ selectedRecord.doctorName }}
                · {{ isCurrentVisitRecord(selectedRecord) ? '当前挂号' : '历史挂号，仅供查看' }}
              </div>
            </div>
            <span class="badge badge-success">已确认</span>
          </header>

          <section class="training-convert" aria-labelledby="training-convert-title">
            <div class="training-convert-copy">
              <h3 id="training-convert-title">转换为实训病例</h3>
              <p>将这次已完成就诊的问诊、分诊、影像和检验交给服务器扫描并生成脱敏草稿，之后由医生复核、患者授权和医学审核。</p>
            </div>
            <button
              type="button"
              class="convert-button"
              :disabled="!canCaptureSelectedRecord || captureLoading || captureRunning || captureJob?.status === 'READY_FOR_REVIEW'"
              :aria-describedby="captureBlockReason ? 'capture-block-note' : undefined"
              :title="captureJob?.status === 'READY_FOR_REVIEW' ? '该挂号已生成脱敏实训草稿' : (captureBlockReason || '生成当前挂号的脱敏实训草稿')"
              @click="captureSelectedRecord"
            >
              {{ captureRunning ? '正在生成…' : captureJob?.status === 'READY_FOR_REVIEW' ? '已生成实训草稿' : '生成实训草稿' }}
            </button>
            <p v-if="captureBlockReason" id="capture-block-note" class="capture-note capture-block" role="note">
              <span>{{ captureBlockReason }}</span>
              <router-link
                v-if="selectedPatient?.registrationId"
                class="capture-open-visit"
                :to="`/patient-detail?registrationId=${selectedPatient.registrationId}`"
              >打开当前挂号</router-link>
            </p>
            <p v-else-if="captureJob?.status === 'READY_FOR_REVIEW'" class="capture-note">这条当前挂号已经生成脱敏草稿，请从下方链接进入实训管理完成医生复核。</p>
            <p v-else class="capture-note">当前挂号病历可以提交采集。服务器还会检查分诊、问诊、影像和检验是否齐全，缺少任一阶段时会说明原因。</p>
            <div v-if="captureJob" class="capture-progress" role="status" aria-live="polite">
              <div class="capture-progress-head"><strong>{{ captureStatusLabel[captureJob.status] || captureJob.status }}</strong><span>{{ captureJob.progress }}%</span></div>
              <p>{{ captureJob.currentStage }}</p>
              <progress :value="captureJob.progress" max="100" aria-label="实训草稿生成进度" />
              <p v-if="captureJob.status === 'FAILED'" class="capture-error">{{ captureJob.failureReason || '采集失败，请稍后重试。' }}</p>
              <button v-if="captureJob.status === 'FAILED'" type="button" :disabled="captureLoading" @click="retryCapture">重新生成</button>
              <div v-if="captureJob.status === 'READY_FOR_REVIEW'" class="capture-ready"><span>脱敏草稿已生成，完成医生复核、患者授权和医学审核后才能发布。</span><router-link to="/training-manage">前往实训管理</router-link></div>
            </div>
            <p v-if="captureRestoring" class="capture-note" role="status">正在查找这条病历已有的实训草稿…</p>
            <p v-if="captureError" class="capture-error" role="alert">{{ captureError }}</p>
          </section>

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
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { startTrainingCapture, fetchTrainingCapture, fetchTrainingCaptureForRegistration, retryTrainingCapture, formatTrainingCaptureError } from '@/composables/useTraining'

const { fetchDoctorPatientHistory } = useDoctorPatient()
const { fetchDoctorMedicalRecords } = useDoctorConsultation()

const searchQuery = ref('')
const selectedPatientId = ref(null)
const selectedRecordId = ref(null)
const queuePatients = ref([])
const records = ref([])
const captureJob = ref(null)
const captureLoading = ref(false)
const captureRestoring = ref(false)
const captureError = ref('')
let captureTimer
let capturePollDelay = 1000
let captureMounted = true
let captureLookupVersion = 0
const captureStatusLabel = { QUEUED: '排队中', COLLECTING: '采集中', REDACTING: '隐私扫描', AI_PROCESSING: 'AI 脱敏', READY_FOR_REVIEW: '待医生复核', FAILED: '失败' }

onMounted(async () => {
  try {
    const data = await fetchDoctorPatientHistory(7)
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
    // The history endpoint authorizes the selected registration first, then
    // returns this patient's recent records. Passing the registration keeps
    // the server-side scope tied to the doctor who owns the selected visit.
    const data = await fetchDoctorMedicalRecords(patient.id, patient.registrationId)
    records.value = (data || []).map(r => ({
      id: 'rec-' + r.recordId,
      // Do not infer a source registration from the selected patient. A
      // shared history record may belong to another visit; without the
      // server-provided registrationId it must remain view-only.
      registrationId: r.registrationId ?? null,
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
  captureJob.value = null
  captureLookupVersion += 1
  captureError.value = ''
  loadPatientRecords(p)
}

function clearSelection() {
  selectedPatientId.value = null
  selectedRecordId.value = null
  searchQuery.value = ''
  records.value = []
  captureJob.value = null
  captureLookupVersion += 1
  captureError.value = ''
}

function selectRecord(id) {
  selectedRecordId.value = id
  captureJob.value = null
  captureError.value = ''
  const record = records.value.find(r => r.id === id)
  void restoreCaptureForRecord(record)
}

/** Restore a task created from this visit, so switching away and back does not
 * make an existing draft appear to have disappeared. */
async function restoreCaptureForRecord(record) {
  const version = ++captureLookupVersion
  captureRestoring.value = false
  if (!record?.registrationId || !selectedPatient.value?.registrationId
    || String(record.registrationId) !== String(selectedPatient.value.registrationId)) return
  captureRestoring.value = true
  try {
    const job = await fetchTrainingCaptureForRegistration(Number(record.registrationId))
    if (!captureMounted || version !== captureLookupVersion) return
    captureJob.value = job || null
    capturePollDelay = 1000
    if (captureJob.value && !['READY_FOR_REVIEW', 'FAILED'].includes(captureJob.value.status)) pollCapture()
  } catch (e) {
    // A missing task is represented by null. Other errors should not hide the
    // medical record; the doctor can still start a new capture manually.
    if (captureMounted && version === captureLookupVersion && !String(e?.message || '').includes('404')) {
      captureError.value = formatTrainingCaptureError(e)
    }
  } finally {
    if (captureMounted && version === captureLookupVersion) captureRestoring.value = false
  }
}

const captureRunning = computed(() => !!captureJob.value && !['READY_FOR_REVIEW', 'FAILED'].includes(captureJob.value.status))
const canCaptureSelectedRecord = computed(() => {
  const record = selectedRecord.value
  const visit = selectedPatient.value
  return Boolean(record?.registrationId && visit?.registrationId
    && String(record.registrationId) === String(visit.registrationId))
})
const captureBlockReason = computed(() => {
  const record = selectedRecord.value
  const visit = selectedPatient.value
  if (!record) return '请先从左侧选择一条病历。'
  if (!visit?.registrationId) return '当前患者没有可用的本次挂号，暂时不能生成实训草稿。'
  if (!record.registrationId) return '这条历史病历没有关联挂号，系统无法确认就诊来源，暂时只能查看。'
  if (String(record.registrationId) !== String(visit.registrationId)) {
    const author = record.doctorName ? `（创建医生：${record.doctorName}）` : ''
    return `这条病历属于其他就诊挂号${author}，当前选中的挂号还没有对应病历。它可以继续查看，但不能从当前挂号生成实训草稿；请先完成当前挂号的问诊并确认病历。`
  }
  return ''
})
function isCurrentVisitRecord(record) {
  return Boolean(record?.registrationId && selectedPatient.value?.registrationId
    && String(record.registrationId) === String(selectedPatient.value.registrationId))
}

async function captureSelectedRecord() {
  const record = selectedRecord.value
  if (!canCaptureSelectedRecord.value || captureLoading.value || captureRunning.value) return
  captureLoading.value = true
  captureError.value = ''
  capturePollDelay = 1000
  try {
    captureJob.value = await startTrainingCapture(record.registrationId)
    pollCapture()
  } catch (e) {
    captureError.value = formatTrainingCaptureError(e)
  } finally {
    captureLoading.value = false
  }
}

function pollCapture() {
  if (captureTimer) window.clearTimeout(captureTimer)
  if (!captureMounted || !captureJob.value) return
  if (['READY_FOR_REVIEW', 'FAILED'].includes(captureJob.value.status)) return
  const jobId = captureJob.value.captureJobId
  captureTimer = window.setTimeout(async () => {
    if (!captureMounted || !captureJob.value || captureJob.value.captureJobId !== jobId) return
    try {
      captureJob.value = await fetchTrainingCapture(jobId)
      capturePollDelay = Math.min(8000, Math.round(capturePollDelay * 1.5))
    } catch (e) {
      captureError.value = formatTrainingCaptureError(e)
      capturePollDelay = Math.min(8000, capturePollDelay * 2)
    }
    if (captureMounted) pollCapture()
  }, capturePollDelay)
}

async function retryCapture() {
  if (!captureJob.value || captureLoading.value) return
  captureLoading.value = true
  captureError.value = ''
  capturePollDelay = 1000
  try {
    captureJob.value = await retryTrainingCapture(captureJob.value.captureJobId)
    pollCapture()
  } catch (e) {
    captureError.value = formatTrainingCaptureError(e)
  } finally {
    captureLoading.value = false
  }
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

onBeforeUnmount(() => {
  captureMounted = false
  if (captureTimer) window.clearTimeout(captureTimer)
})
</script>

<style scoped>
.records-root { display: flex; flex-direction: column; gap: 14px; }
.history-range { margin: 0; padding: 0 20px 12px; color: var(--muted); font: 400 12px/1.5 var(--font-body); border-bottom: 1px solid var(--border); }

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
.record-scope { padding: 2px 6px; border-radius: 999px; font: 500 10px/1 var(--font-mono); }
.record-scope-current { background: var(--accent-soft); color: var(--accent); }
.record-scope-history { background: var(--surface-muted, #f2f4f3); color: var(--muted); }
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
.training-convert { margin: 0 22px; padding: 14px 16px; border: 1px solid var(--accent-soft); border-radius: var(--radius-sm); background: color-mix(in srgb, var(--accent-soft) 46%, var(--surface)); display: grid; grid-template-columns: 1fr auto; gap: 8px 16px; align-items: center; }
.training-convert-copy h3 { margin: 0 0 4px; font: 600 14px/1.3 var(--font-display); color: var(--fg); }
.training-convert-copy p { margin: 0; font: 400 12px/1.5 var(--font-body); color: var(--muted); max-width: 720px; }
.convert-button { border: 0; border-radius: 7px; background: var(--accent); color: var(--surface); padding: 9px 14px; font: 600 12px/1.2 var(--font-body); cursor: pointer; white-space: nowrap; }
.convert-button:disabled { border: 1px solid var(--border); background: var(--surface-muted, #f2f4f3); color: var(--muted); opacity: 1; cursor: not-allowed; }
.capture-note, .capture-error { grid-column: 1 / -1; margin: 0; font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.capture-note.capture-block { padding: 8px 10px; border-left: 3px solid var(--warning, #c47b12); border-radius: 4px; background: var(--warning-soft, #fff7e8); color: var(--fg); }
.capture-open-visit { margin-left: 10px; color: var(--accent); font-weight: 600; white-space: nowrap; }
.capture-error { color: var(--danger); }
.capture-progress { grid-column: 1 / -1; padding-top: 4px; }
.capture-progress-head { display: flex; justify-content: space-between; font: 500 12px/1.3 var(--font-body); }
.capture-progress p { margin: 4px 0; font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.capture-progress progress { display: block; width: 100%; height: 7px; accent-color: var(--accent); }
.capture-progress button { margin-top: 6px; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); padding: 6px 10px; cursor: pointer; font: 500 12px/1.2 var(--font-body); }
.capture-ready { display: flex; align-items: center; gap: 10px; margin-top: 6px; font: 400 12px/1.4 var(--font-body); color: var(--muted); flex-wrap: wrap; }
.capture-ready a { color: var(--accent); font-weight: 600; }
/* 患者选择列表 */
.patient-pick-layout { display: grid; grid-template-columns: minmax(0, 1.45fr) minmax(300px, .75fr); gap: 14px; align-items: stretch; }
.patient-pick { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); overflow: hidden; }
.pick-header-row { display: flex; align-items: center; justify-content: space-between; }
.pick-header { font: 500 11px/1.4 var(--font-mono); color: var(--muted); text-transform: uppercase; letter-spacing: 0.08em; padding: 14px 20px 8px; }
.pick-count { margin-right: 20px; color: var(--muted); font: 400 11px/1 var(--font-mono); }
.pick-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 10px; padding: 14px; align-content: start; }
.pick-item { display: flex; align-items: center; gap: 12px; width: 100%; min-height: 78px; padding: 12px 14px; border: 1px solid var(--border); border-radius: 10px; background: var(--surface); text-align: left; cursor: pointer; transition: border-color 0.12s, background 0.12s, transform 0.12s; font: inherit; color: inherit; }
.pick-item:hover { background: var(--fg-soft); border-color: var(--accent); transform: translateY(-1px); }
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
.empty-patients { grid-column: 1 / -1; padding: 42px 20px; color: var(--muted); text-align: center; font: 400 12px/1.5 var(--font-body); }

.history-overview { display: flex; flex-direction: column; min-height: 100%; padding: 24px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: linear-gradient(145deg, var(--surface), var(--accent-soft)); }
.overview-kicker { color: var(--accent); font: 500 10px/1 var(--font-mono); letter-spacing: .1em; text-transform: uppercase; }
.history-overview h2 { margin: 12px 0 8px; color: var(--fg); font: 600 22px/1.2 var(--font-display); }
.overview-copy { max-width: 330px; margin: 0; color: var(--muted); font: 400 13px/1.6 var(--font-body); }
.overview-metrics { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin: 26px 0 24px; }
.overview-metric { padding: 13px; border: 1px solid color-mix(in srgb, var(--accent) 18%, var(--border)); border-radius: 10px; background: color-mix(in srgb, var(--surface) 70%, transparent); }
.overview-metric strong { display: block; color: var(--fg); font: 600 20px/1.1 var(--font-display); }
.overview-metric span { display: block; margin-top: 5px; color: var(--muted); font: 400 11px/1.3 var(--font-body); }
.overview-steps { display: flex; flex-direction: column; gap: 15px; padding: 0; margin: 0; list-style: none; }
.overview-steps li { display: flex; align-items: flex-start; gap: 10px; }
.overview-steps li > span { display: grid; width: 27px; height: 27px; flex-shrink: 0; place-items: center; border-radius: 8px; background: var(--surface); color: var(--accent); font: 500 10px/1 var(--font-mono); }
.overview-steps strong, .overview-steps small { display: block; }
.overview-steps strong { color: var(--fg); font: 500 12px/1.3 var(--font-body); }
.overview-steps small { margin-top: 2px; color: var(--muted); font: 400 11px/1.4 var(--font-body); }

.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
@media (max-width: 980px) { .patient-pick-layout { grid-template-columns: 1fr; } .history-overview { min-height: auto; } }
@media (max-width: 720px) { .records-grid { grid-template-columns: 1fr; } .training-convert { grid-template-columns: 1fr; margin: 0 14px; } .convert-button { justify-self: start; } .pick-list { grid-template-columns: 1fr; padding: 10px; } .history-overview { padding: 18px; } }
</style>
