<template>
  <div class="copilot-workbench">
    <aside class="queue-panel" aria-label="候诊队列">
      <div class="queue-heading">
        <div>
          <span class="eyebrow">TODAY · OUTPATIENT</span>
          <h2>候诊队列</h2>
        </div>
        <span class="queue-total">{{ filteredPatients.length }}</span>
      </div>
      <div class="queue-metrics" aria-label="候诊概览">
        <div><strong>{{ waitingCount }}</strong><span>待接诊</span></div>
        <div><strong class="danger-text">{{ highRiskCount }}</strong><span>高风险</span></div>
        <div><strong class="accent-text">{{ draftCount }}</strong><span>待确认</span></div>
      </div>
      <div class="queue-toolbar">
        <label class="sr-only" for="queue-search">搜索患者</label>
        <input id="queue-search" v-model="searchQuery" class="queue-search" type="search" placeholder="姓名、主诉或排队号" />
        <label class="sr-only" for="queue-risk">风险筛选</label>
        <select id="queue-risk" v-model="riskFilter" class="queue-select">
          <option value="ALL">全部风险</option>
          <option value="高风险">高风险</option>
          <option value="中风险">中风险</option>
          <option value="低风险">低风险</option>
        </select>
      </div>
      <div v-if="loading" class="queue-empty"><span class="spinner" aria-hidden="true"></span><span>正在加载候诊队列</span></div>
      <div v-else-if="filteredPatients.length === 0" class="queue-empty"><strong>暂无匹配患者</strong><span>可以清除筛选后重试</span></div>
      <div v-else class="queue-list" role="listbox" aria-label="可接诊患者">
        <button v-for="patient in filteredPatients" :key="patient.registrationId" type="button" class="queue-card" :class="{ active: selectedRegistrationId === patient.registrationId }" role="option" :aria-selected="selectedRegistrationId === patient.registrationId" @click="selectPatient(patient)">
          <span class="queue-avatar" :class="riskClass(patient.riskLevel)">{{ patient.patientName.slice(0, 1) }}</span>
          <span class="queue-card-main">
            <span class="queue-card-top"><strong>{{ patient.patientName }}</strong><span class="queue-no">{{ patient.queueNo }}</span></span>
            <span class="queue-card-meta">{{ patient.gender }} · {{ patient.age }} 岁 · {{ patient.statusText }}</span>
            <span class="queue-card-complaint">{{ patient.chiefComplaint }}</span>
            <span class="queue-card-tags">
              <span class="status-tag" :class="statusClass(patient.status)">{{ patient.statusText }}</span>
              <span v-if="patient.riskLevel" class="risk-label" :class="riskClass(patient.riskLevel)">{{ patient.riskLevel }}</span>
              <span v-if="patientHasCritical(patient.registrationId)" class="mini-alert">AI {{ criticalCount(patient.registrationId) }}</span>
            </span>
          </span>
          <span v-if="patient.status === 'IN_PROGRESS'" class="queue-live" aria-label="正在接诊"></span>
        </button>
      </div>
      <div class="queue-footer"><router-link class="quiet-link" to="/patient-list">查看完整患者列表 →</router-link><span class="queue-sync">数据已同步 · {{ currentTime }}</span></div>
    </aside>

    <main class="encounter-panel">
      <div v-if="!currentPatient" class="encounter-empty"><div class="empty-symbol">＋</div><h2>从候诊队列选择患者</h2><p>问诊记录、病历草稿和 AI 提醒会在同一工作区同步。</p></div>
      <template v-else>
        <header class="patient-header">
          <div class="patient-heading">
            <div class="patient-avatar" :class="riskClass(currentPatient.riskLevel)">{{ currentPatient.patientName.slice(0, 1) }}</div>
            <div>
              <div class="patient-title-line"><h1>{{ currentPatient.patientName }}</h1><span class="risk-pill" :class="riskClass(currentPatient.riskLevel)">{{ currentPatient.riskLevel }}</span><span class="status-tag" :class="statusClass(currentPatient.status)">{{ currentPatient.statusText }}</span></div>
              <p>{{ currentPatient.gender }} · {{ currentPatient.age }} 岁 · 排队号 {{ currentPatient.queueNo }} · 就诊号 {{ currentPatient.registrationId }}</p>
              <p class="patient-complaint">主诉：{{ currentPatient.chiefComplaint }}</p>
            </div>
          </div>
          <div class="patient-actions"><router-link class="btn btn-secondary btn-sm" :to="'/patient-detail?registrationId=' + currentPatient.registrationId">查看档案</router-link><button class="btn btn-primary btn-sm" type="button" :disabled="completeDisabled" @click="completeVisit">{{ completing ? '提交中…' : '完成就诊' }}</button></div>
        </header>

        <nav class="visit-stepper" aria-label="接诊进度">
          <span class="step active"><b>1</b>记录</span><span class="step-connector"></span><span class="step" :class="{ active: !!session?.draft }"><b>2</b>核对</span><span class="step-connector"></span><span class="step" :class="{ active: session?.draft?.status === 'CONFIRMED' }"><b>3</b>处置</span><span class="step-connector"></span><span class="step" :class="{ active: session?.status === 'COMPLETED' }"><b>4</b>完成</span>
        </nav>

        <section class="transcript-section" aria-labelledby="transcript-heading">
          <div class="section-toolbar">
            <div><span class="eyebrow">VISIT NOTES</span><h2 id="transcript-heading">问诊记录</h2></div>
            <div class="toolbar-actions">
              <span v-if="session?.updatedAt" class="local-save-state" role="status">个人草稿已保存 {{ formatTime(session.updatedAt) }}</span>
              <span v-if="voiceError" class="voice-error" role="status">{{ voiceError }}</span>
              <button class="btn btn-secondary btn-sm" type="button" :class="{ recording: voiceRecording }" @click="toggleVoice"><span class="mic-dot" aria-hidden="true"></span>{{ voiceRecording ? '停止转写' : '语音转写' }}</button>
              <button class="btn btn-primary btn-sm" type="button" :disabled="generating" @click="generateDraft"><span v-if="generating" class="spinner spinner-sm" aria-hidden="true"></span>{{ generating ? 'AI 分析中…' : '生成病历草稿' }}</button>
            </div>
          </div>
          <div class="transcript-log" role="log" aria-live="polite" aria-label="问诊转写记录">
            <article v-for="segment in session?.transcript" :key="segment.id" class="transcript-row" :class="segment.speaker.toLowerCase()">
              <div class="speaker-avatar">{{ speakerLabel(segment.speaker).slice(0, 1) }}</div>
              <div class="transcript-body">
                <div class="transcript-meta"><button type="button" class="speaker-role-button" :class="segment.speaker.toLowerCase()" :title="segment.speaker === 'UNKNOWN' ? '点击归为医生，再次点击可切换为患者' : '点击切换为' + (segment.speaker === 'DOCTOR' ? '患者' : '医生')" :aria-label="'翻转为' + nextSpeakerLabel(segment.speaker)" @click="flipRole(segment.id)">{{ speakerLabel(segment.speaker) }}</button><span>{{ segment.source === 'ASR' ? '语音转写' : '手工记录' }}</span><span v-if="segment.confidence" class="confidence">置信度 {{ Math.round(segment.confidence * 100) }}%</span></div>
                <textarea class="transcript-text" :value="segment.text" rows="1" :aria-label="speakerLabel(segment.speaker) + '的问诊记录'" @input="updateTranscript(segment.id, ($event.target as HTMLTextAreaElement).value)"></textarea>
              </div>
            </article>
          </div>
          <form class="composer" @submit.prevent="sendMessage">
            <label class="sr-only" for="message-speaker">记录角色</label>
            <select id="message-speaker" v-model="messageSpeaker" class="speaker-select"><option value="DOCTOR">医生</option><option value="PATIENT">患者</option><option value="UNKNOWN">待归因</option></select>
            <label class="sr-only" for="message-input">添加问诊记录</label>
            <textarea id="message-input" v-model="messageDraft" rows="2" placeholder="输入本次问诊内容，回车发送，Shift + Enter 换行"></textarea>
            <button class="btn btn-primary btn-sm" type="submit" :disabled="!messageDraft.trim()">添加记录</button>
          </form>
        </section>

        <section class="draft-section" aria-labelledby="draft-heading">
          <div class="section-toolbar"><div><span class="eyebrow">门诊病历</span><h2 id="draft-heading">病历草稿</h2></div><div class="draft-status" :class="draftStatusClass"><span class="status-dot"></span>{{ draftStatusLabel }}</div></div>
          <div v-if="generating" class="draft-loading" role="status" aria-live="polite"><span class="spinner" aria-hidden="true"></span><div><strong>AI 正在整理问诊内容</strong><p>会话仍可继续记录，草稿生成后可逐字段编辑。</p></div></div>
          <div v-else-if="session?.draft" class="draft-content">
            <div class="draft-grid">
              <template v-for="field in draftFields" :key="field.key">
                <label v-if="field.key !== 'physicalExam'" class="draft-field" :class="{ required: field.required, missing: session.draft.missingFields.includes(field.key) }">
                  <span>{{ field.label }} <em v-if="field.required">必填</em></span>
                  <textarea :value="session.draft.sections[field.key]" rows="2" :aria-label="field.label" @focus="selectDraftText(field.key, $event)" @input="updateDraft(field.key, ($event.target as HTMLTextAreaElement).value)"></textarea>
                  <DiagnosisCodePicker v-if="field.key === 'diagnosis'" v-model="diagnosisCode" @click.prevent.stop />
                </label>
                <div v-else class="draft-field physical-exam-field" :class="{ missing: session.draft.missingFields.includes(field.key) }">
                  <div class="physical-exam-heading"><span>{{ field.label }}</span><small>未测量或未检查的项目请保留为空，不自动填写“正常”</small></div>
                  <div class="vitals-grid" aria-label="生命体征">
                    <label><span>体温</span><div class="unit-input"><input v-model="physicalExamForm.temperature" inputmode="decimal" placeholder="未测" aria-label="体温" @input="updatePhysicalExam"><em>℃</em></div></label>
                    <label><span>脉搏</span><div class="unit-input"><input v-model="physicalExamForm.pulse" inputmode="numeric" placeholder="未测" aria-label="脉搏" @input="updatePhysicalExam"><em>次/分</em></div></label>
                    <label><span>呼吸</span><div class="unit-input"><input v-model="physicalExamForm.respiration" inputmode="numeric" placeholder="未测" aria-label="呼吸" @input="updatePhysicalExam"><em>次/分</em></div></label>
                    <label><span>血压</span><div class="blood-pressure-input"><input v-model="physicalExamForm.systolic" inputmode="numeric" placeholder="收缩压" aria-label="收缩压" @input="updatePhysicalExam"><b>/</b><input v-model="physicalExamForm.diastolic" inputmode="numeric" placeholder="舒张压" aria-label="舒张压" @input="updatePhysicalExam"><em>mmHg</em></div></label>
                    <label><span>SpO₂</span><div class="unit-input"><input v-model="physicalExamForm.spo2" inputmode="numeric" placeholder="未测" aria-label="血氧饱和度" @input="updatePhysicalExam"><em>%</em></div></label>
                    <label><span>疼痛评分</span><div class="unit-input"><input v-model="physicalExamForm.pain" inputmode="numeric" placeholder="未评" aria-label="疼痛评分" @input="updatePhysicalExam"><em>/10</em></div></label>
                  </div>
                  <div class="exam-note-grid">
                    <label><span>一般情况</span><textarea v-model="physicalExamForm.general" rows="2" placeholder="意识、精神、营养、体位、步态、皮肤黏膜等；未检查请留空" aria-label="一般情况" @input="updatePhysicalExam"></textarea></label>
                    <label><span>重点查体</span><textarea v-model="physicalExamForm.focused" rows="2" placeholder="根据主诉记录相关专科查体，如心肺、腹部或神经系统；未检查请留空" aria-label="重点查体" @input="updatePhysicalExam"></textarea></label>
                  </div>
                  <details class="physical-exam-help"><summary>医院记录口径</summary><span>生命体征来自测量或分诊数据；一般情况和重点查体只记录实际完成的检查。检查 / 检验结果请写在右侧洞察，不混入体格检查。</span></details>
                </div>
              </template>
            </div>
            <div class="draft-footer"><details class="source-note"><summary>AI 辅助来源</summary><span>{{ session.draft.sourceRefs.slice(0, 3).join(' · ') }}<span v-if="session.draft.sourceRefs.length > 3"> 等 {{ session.draft.sourceRefs.length }} 项</span></span></details><button class="btn btn-secondary btn-sm" type="button" @click="generateDraft">重新生成</button><button class="btn btn-primary btn-sm" type="button" :disabled="session.draft.missingFields.some(field => requiredFields.includes(field))" @click="confirmDraft">{{ session.draft.status === 'CONFIRMED' ? '已确认病历' : '确认病历草稿' }}</button></div>
          </div>
          <div v-else class="draft-empty"><strong>尚未填写本次病历</strong><span>普通门诊可以直接手工填写，也可以调用真实 AI 生成草稿。</span><div class="draft-empty-actions"><button class="btn btn-outline btn-sm" type="button" @click="startManualDraft">开始手工填写</button><button class="btn btn-outline btn-sm" type="button" @click="generateDraft">使用 AI 生成草稿</button></div></div>
        </section>

        <section class="treatment-section" aria-labelledby="treatment-heading">
          <div class="section-toolbar">
            <div><span class="eyebrow">CARE PLAN</span><h2 id="treatment-heading">处置</h2></div>
            <span class="treatment-state" :class="{ ready: treatmentReady }">{{ treatmentReady ? '病历已确认' : '等待病历确认' }}</span>
          </div>
          <div v-if="!treatmentReady" class="treatment-locked" role="status">
            <span class="treatment-lock" aria-hidden="true">2</span>
            <div><strong>确认结构化病历后进入处置</strong><p>先按需申请检查 / 检验，核对结果后再评估是否开具处方。</p></div>
          </div>
          <div v-else class="treatment-actions">
            <router-link class="treatment-action" :to="treatmentHref('/orders/exam/create')">
              <span class="treatment-action-icon" aria-hidden="true">1</span>
              <span><strong>申请检查</strong><small>选择影像、功能或专科检查项目</small></span>
              <span class="treatment-arrow" aria-hidden="true">→</span>
            </router-link>
            <router-link class="treatment-action" :to="treatmentHref('/orders/lab/create')">
              <span class="treatment-action-icon" aria-hidden="true">2</span>
              <span><strong>申请检验</strong><small>选择血液、体液或其他检验项目</small></span>
              <span class="treatment-arrow" aria-hidden="true">→</span>
            </router-link>
            <router-link class="treatment-action" :to="treatmentHref('/prescription')">
              <span class="treatment-action-icon" aria-hidden="true">3</span>
              <span><strong>评估后开具处方</strong><small>结合检查结果录入药品并进行用药风险审核</small></span>
              <span class="treatment-arrow" aria-hidden="true">→</span>
            </router-link>
          </div>
          <p class="treatment-note">检查、检验和处方按需选择，不代表必须依次执行；开单和开方需要医生逐项确认。</p>
        </section>
      </template>
    </main>

    <aside v-if="currentPatient && session" class="assistant-panel" aria-label="AI 接诊副驾">
      <header class="assistant-header"><div class="assistant-mark" aria-hidden="true">✦</div><div><h2>AI 接诊副驾</h2><p>辅助决策 · 医生主导</p></div><span class="ai-badge">AI 辅助</span></header>
      <section class="assistant-section"><div class="assistant-section-title"><span>本次摘要</span><span class="section-state">实时</span></div><p class="summary-text">{{ session.draft?.sections.presentHistory || currentPatient.chiefComplaint }}</p><div class="summary-facts"><div><span>既往史</span><strong>{{ session.context.pastHistory }}</strong></div><div><span>过敏史</span><strong :class="{ 'danger-text': session.context.allergies.includes('过敏') }">{{ session.context.allergies }}</strong></div><div><span>当前用药</span><strong>{{ session.context.currentMedication }}</strong></div></div></section>
      <section class="assistant-section"><div class="assistant-section-title"><span>检查 / 检验洞察</span><router-link to="/orders" class="section-link">查看全部</router-link></div><div class="result-list"><div v-for="result in session.context.resultSummaries" :key="result.id" class="result-row"><span class="result-state" :class="result.status.toLowerCase()"></span><div><strong>{{ result.title }}</strong><p>{{ result.value }} · {{ result.detail }}</p></div></div></div></section>
      <section class="assistant-section risk-section"><div class="assistant-section-title"><span>风险与冲突</span><span class="count-badge" :class="{ danger: criticalCount(currentPatient.registrationId) }">{{ session.alerts.length }}</span></div><div v-if="session.alerts.length" class="alert-list"><article v-for="alert in session.alerts" :key="alert.id" class="assistant-alert" :class="[alert.severity.toLowerCase(), { acknowledged: alert.acknowledged }]"><div class="alert-heading"><span class="alert-severity">{{ alert.severity === 'CRITICAL' ? '高风险' : alert.severity === 'WARNING' ? '需关注' : '提示' }}</span><strong>{{ alert.kind }}</strong></div><p>{{ alert.message }}</p><div class="alert-footer"><span>来源：{{ alert.sourceRefs.join(' · ') }}</span><button type="button" @click="acknowledgeAlert(alert.id)">{{ alert.acknowledged ? '已确认' : alert.actionLabel || '确认' }}</button></div></article></div><p v-else class="assistant-empty">暂无 AI 风险提醒</p></section>
      <section class="assistant-section"><div class="assistant-section-title"><span>下一步待办</span><span class="count-badge">{{ suggestedActionCount }}</span></div><div class="action-list"><article v-for="action in session.actions" :key="action.id" class="assistant-action" :class="action.state.toLowerCase()"><div><strong>{{ action.label }}</strong><p>{{ action.detail }}</p></div><div class="action-buttons"><button v-if="action.state === 'SUGGESTED'" type="button" @click="setAction(action.id, 'ACCEPTED')">采纳</button><button v-if="action.state === 'SUGGESTED'" type="button" class="muted-action" @click="setAction(action.id, 'DISMISSED')">忽略</button><span v-else>{{ action.state === 'ACCEPTED' ? '已采纳' : '已忽略' }}</span></div></article></div></section>
      <section class="assistant-section timeline-section"><div class="assistant-section-title"><span>纵向病史</span><router-link :to="'/medical-history?patientId=' + currentPatient.patientId" class="section-link">打开病历</router-link></div><div class="timeline"><div v-for="item in session.context.timeline" :key="item.id" class="timeline-item"><span class="timeline-dot" :class="item.type.toLowerCase()"></span><div><span>{{ item.date }}</span><strong>{{ item.title }}</strong><p>{{ item.detail }}</p></div></div></div></section>
      <footer class="assistant-footer"><span><span class="status-dot"></span>本次 AI 结果仅供辅助</span><span>更新于 {{ formatTime(session.updatedAt) }}</span></footer>
    </aside>
    <div v-if="toast.message" class="copilot-toast" :class="toast.type" role="status" aria-live="polite">{{ toast.message }}</div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import type { QueuePatient } from '@/types'
import type { CopilotSession, CopilotSpeaker } from '@/types/consultationCopilot'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { useConsultationCopilot } from '@/composables/useConsultationCopilot'
import DiagnosisCodePicker from '@/components/consultation/DiagnosisCodePicker.vue'
import type { DiagnosisCode } from '@/api/client'

const router = useRouter()
const { fetchDoctorPatientQueue, completeDoctorVisit } = useDoctorPatient()
const { saveConsultation, saveMedicalRecord } = useDoctorConsultation()
const copilot = useConsultationCopilot()
const { generating, voiceRecording, voiceError, ensureSession, addSegment, updateSegment, flipSegmentRole, generateDraft: generateCopilotDraft, updateDraftSection, confirmDraft: confirmCopilotDraft, acknowledgeAlert: acknowledgeCopilotAlert, setActionState, startManualDraft: createManualDraft, complete: completeCopilot, clearPersistedSession, rememberRegistration, getRememberedRegistration, loadComposerDraft, saveComposerDraft, clearComposerDraft, toggleVoice: toggleCopilotVoice } = copilot
const loading = ref(true)
const completing = ref(false)
const patients = ref<QueuePatient[]>([])
const selectedRegistrationId = ref(0)
const searchQuery = ref('')
const riskFilter = ref('ALL')
const messageDraft = ref('')
const messageSpeaker = ref<CopilotSpeaker>('DOCTOR')
const session = ref<CopilotSession | null>(null)
type PhysicalExamForm = {
  temperature: string
  pulse: string
  respiration: string
  systolic: string
  diastolic: string
  spo2: string
  pain: string
  general: string
  focused: string
}
function emptyPhysicalExam(): PhysicalExamForm {
  return { temperature: '', pulse: '', respiration: '', systolic: '', diastolic: '', spo2: '', pain: '', general: '', focused: '' }
}
const physicalExamForm = ref<PhysicalExamForm>(emptyPhysicalExam())
const autoSelectedDraftFields = new Set<string>()
const currentTime = ref('刚刚')
const toast = ref({ message: '', type: 'info' })
const copilotEnabled = import.meta.env.VITE_COPILOT_ENABLED !== 'false'
const requiredFields = ['chiefComplaint', 'presentHistory', 'diagnosis', 'treatmentAdvice']
const draftFields = [
  { key: 'chiefComplaint', label: '主诉', required: true },
  { key: 'presentHistory', label: '现病史', required: true },
  { key: 'pastHistory', label: '既往史 / 过敏史', required: false },
  { key: 'physicalExam', label: '体格检查', required: false },
  { key: 'diagnosis', label: '初步诊断', required: true },
  { key: 'treatmentAdvice', label: '处理意见', required: true },
]
const currentPatient = computed(() => patients.value.find(patient => patient.registrationId === selectedRegistrationId.value) || null)
const filteredPatients = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  return patients.value.filter(patient => {
    const matchesQuery = !query || [patient.patientName, patient.chiefComplaint, patient.queueNo].some(value => value.toLowerCase().includes(query))
    return matchesQuery && (riskFilter.value === 'ALL' || patient.riskLevel === riskFilter.value)
  })
})
const waitingCount = computed(() => patients.value.filter(patient => ['PENDING', 'IN_PROGRESS'].includes(patient.status)).length)
const highRiskCount = computed(() => patients.value.filter(patient => patient.riskLevel.includes('高')).length)
const draftCount = computed(() => patients.value.filter(patient => !!copilot.sessions[patient.registrationId]?.draft && copilot.sessions[patient.registrationId].draft?.status !== 'CONFIRMED').length)
const criticalCountForSession = computed(() => session.value?.alerts.filter(alert => alert.severity === 'CRITICAL' && !alert.acknowledged).length || 0)
const suggestedActionCount = computed(() => session.value?.actions.filter(action => action.state === 'SUGGESTED').length || 0)
const treatmentReady = computed(() => session.value?.draft?.status === 'CONFIRMED')
const completeDisabled = computed(() => completing.value || !session.value || criticalCountForSession.value > 0 || !session.value.draft || session.value.draft.status !== 'CONFIRMED')
const draftStatusClass = computed(() => session.value?.draft?.status.toLowerCase() || 'empty')
const draftStatusLabel = computed(() => {
  if (generating.value) return '生成中'
  if (!session.value?.draft) return '待生成'
  if (session.value.draft.status === 'CONFIRMED') return '已确认'
  if (session.value.draft.status === 'STALE') return '已过期'
  if (session.value.draft.missingFields.length) return '待补充'
  return '待确认'
})
function parsePhysicalExam(value: string): PhysicalExamForm {
  const form = emptyPhysicalExam()
  const text = value || ''
  const take = (pattern: RegExp) => text.match(pattern)?.[1] || ''
  form.temperature = take(/(?:体温|T)\s*[:：]?\s*(\d+(?:\.\d+)?)/i)
  form.pulse = take(/(?:脉搏|心率|HR)\s*[:：]?\s*(\d+)/i)
  form.respiration = take(/(?:呼吸|RR)\s*[:：]?\s*(\d+)/i)
  const bp = text.match(/(?:血压|BP)\s*[:：]?\s*(\d{2,3})\s*\/\s*(\d{2,3})/i)
  if (bp) { form.systolic = bp[1]; form.diastolic = bp[2] }
  form.spo2 = take(/(?:SpO[₂2]|血氧(?:饱和度)?)\s*[:：]?\s*(\d{2,3})\s*%?/i)
  form.pain = take(/(?:疼痛评分|疼痛)\s*[:：]?\s*(\d{1,2})\s*(?:\/\s*10)?/i)
  if (text && !/^待补充/.test(text) && !/^生命体征：/.test(text)) form.focused = text
  const general = text.match(/一般情况(?:：|:)?\s*([^；;。]+)/)
  if (general) form.general = general[1].trim()
  const focused = text.match(/(?:重点查体|专科查体|神经系统查体)(?:：|:)?\s*([^；;。]+)/)
  if (focused) form.focused = focused[1].trim()
  return form
}
function serializePhysicalExam(form: PhysicalExamForm): string {
  const vitals = [
    form.temperature && `体温 ${form.temperature} ℃`,
    form.pulse && `脉搏 ${form.pulse} 次/分`,
    form.respiration && `呼吸 ${form.respiration} 次/分`,
    form.systolic && form.diastolic && `血压 ${form.systolic}/${form.diastolic} mmHg`,
    form.spo2 && `SpO₂ ${form.spo2}%`,
    form.pain && `疼痛评分 ${form.pain}/10`,
  ].filter(Boolean)
  const parts = []
  if (vitals.length) parts.push(`生命体征：${vitals.join('，')}`)
  if (form.general.trim()) parts.push(`一般情况：${form.general.trim()}`)
  if (form.focused.trim()) parts.push(`重点查体：${form.focused.trim()}`)
  return parts.join('；')
}
function selectDraftText(key: string, event: FocusEvent) {
  if (autoSelectedDraftFields.has(key)) return
  const target = event.target as HTMLTextAreaElement | null
  if (!target) return
  autoSelectedDraftFields.add(key)
  window.requestAnimationFrame(() => target.select())
}
function showToast(message: string, type = 'info') {
  toast.value = { message, type }
  window.setTimeout(() => { if (toast.value.message === message) toast.value = { message: '', type: 'info' } }, 3000)
}
function riskClass(value: string) { return value.includes('高') ? 'high' : value.includes('中') ? 'mid' : 'low' }
function statusClass(value: string) { return value.includes('IN_PROGRESS') || value.includes('就诊') ? 'treating' : value.includes('COMPLETED') || value.includes('完成') ? 'done' : 'wait' }
function speakerLabel(speaker: CopilotSpeaker) { return speaker === 'DOCTOR' ? '医生' : speaker === 'PATIENT' ? '患者' : '待归因' }
function patientHasCritical(registrationId: number) { return !!copilot.sessions[registrationId]?.alerts.some(alert => alert.severity === 'CRITICAL' && !alert.acknowledged) }
function criticalCount(registrationId: number) { return copilot.sessions[registrationId]?.alerts.filter(alert => alert.severity === 'CRITICAL' && !alert.acknowledged).length || 0 }
function formatTime(value: string) {
  if (!value) return '刚刚'
  const date = new Date(value)
  return date.getHours().toString().padStart(2, '0') + ':' + date.getMinutes().toString().padStart(2, '0')
}
function treatmentHref(path: string) {
  if (!currentPatient.value) return path
  const params = new URLSearchParams({
    patientId: String(currentPatient.value.patientId),
    registrationId: String(currentPatient.value.registrationId),
  })
  const diagnosis = session.value?.draft?.sections.diagnosis?.trim()
  if (diagnosis && diagnosis !== '待医生结合病史、查体及检查结果确认。') params.set('diagnosis', diagnosis)
  return `${path}?${params.toString()}`
}
function selectPatient(patient: QueuePatient) {
  rememberRegistration(patient.registrationId)
  selectedRegistrationId.value = patient.registrationId
}
function syncSession() {
  session.value = currentPatient.value ? copilot.sessions[currentPatient.value.registrationId] || null : null
  if (currentPatient.value) ensureSession(currentPatient.value)
  physicalExamForm.value = parsePhysicalExam(session.value?.draft?.sections.physicalExam || '')
  const composer = currentPatient.value ? loadComposerDraft(currentPatient.value.registrationId) : null
  messageDraft.value = composer?.text || ''
  messageSpeaker.value = composer?.speaker || 'DOCTOR'
  autoSelectedDraftFields.clear()
}
function startManualDraft() {
  if (!currentPatient.value) return
  const draft = createManualDraft(currentPatient.value.registrationId)
  physicalExamForm.value = parsePhysicalExam(draft?.sections.physicalExam || '')
}
function updatePhysicalExam() {
  if (!currentPatient.value) return
  updateDraftSection(currentPatient.value.registrationId, 'physicalExam', serializePhysicalExam(physicalExamForm.value))
}
function updateTranscript(segmentId: string, text: string) { if (currentPatient.value) updateSegment(currentPatient.value.registrationId, segmentId, text) }
function sendMessage() {
  if (!currentPatient.value || !session.value || !messageDraft.value.trim()) return
  addSegment(session.value.id, currentPatient.value.registrationId, { speaker: messageSpeaker.value, source: 'TYPED', edited: true, text: messageDraft.value })
  clearComposerDraft(currentPatient.value.registrationId)
  messageDraft.value = ''
  showToast('问诊记录已添加', 'success')
}
function nextSpeakerLabel(speaker: CopilotSpeaker) { return speaker === 'PATIENT' ? '医生' : speaker === 'DOCTOR' ? '患者' : '医生' }
function flipRole(segmentId: string) {
  if (!currentPatient.value || !session.value) return
  const speaker = flipSegmentRole(currentPatient.value.registrationId, session.value.id, segmentId)
  if (speaker) showToast(`已将此句归为${speakerLabel(speaker)}`, 'success')
}
async function generateDraft() {
  if (!currentPatient.value) return
  await generateCopilotDraft(currentPatient.value.registrationId)
  physicalExamForm.value = parsePhysicalExam(session.value?.draft?.sections.physicalExam || '')
  autoSelectedDraftFields.clear()
  if (session.value?.draft) showToast('AI 病历草稿已生成，请逐字段核对', 'success')
}
/** Optional ICD-10 code for the diagnosis; reset when another patient is opened. */
const diagnosisCode = ref<DiagnosisCode | null>(null)
watch(selectedRegistrationId, () => { diagnosisCode.value = null })
function updateDraft(key: string, value: string) { if (currentPatient.value) updateDraftSection(currentPatient.value.registrationId, key, value) }
async function confirmDraft() {
  if (!currentPatient.value) return
  const draft = session.value?.draft
  if (!draft) {
    showToast('请先补充主诉、现病史和初步诊断', 'warning')
    return
  }
  const physicalExam = serializePhysicalExam(physicalExamForm.value)
  updateDraftSection(currentPatient.value.registrationId, 'physicalExam', physicalExam)
  if (!(await confirmCopilotDraft(currentPatient.value.registrationId))) {
    showToast('请先补充主诉、现病史和初步诊断', 'warning')
    return
  }
  try {
    const consultation = await saveConsultation({
      registrationId: currentPatient.value.registrationId,
      patientId: currentPatient.value.patientId,
      chiefComplaint: draft.sections.chiefComplaint,
      presentIllness: draft.sections.presentHistory,
      pastHistory: draft.sections.pastHistory,
      physicalExam,
      initialDiagnosis: draft.sections.diagnosis,
      note: draft.sections.treatmentAdvice,
    })
    await saveMedicalRecord({
      consultationId: consultation.consultationId,
      registrationId: currentPatient.value.registrationId,
      patientId: currentPatient.value.patientId,
      chiefComplaint: draft.sections.chiefComplaint,
      presentIllness: draft.sections.presentHistory,
      pastHistory: draft.sections.pastHistory,
      physicalExam,
      diagnosis: draft.sections.diagnosis,
      treatmentAdvice: draft.sections.treatmentAdvice,
      aiGenerated: draft.sourceRefs.includes('医生手工填写') ? false : true,
      diagnosisCode: diagnosisCode.value?.code ?? null,
      diagnosisCodeSystem: diagnosisCode.value?.codeSystem ?? null,
    })
    showToast('病历草稿已确认并保存', 'success')
  } catch (cause) {
    draft.status = 'EDITED'
    showToast(cause instanceof Error ? cause.message : '病历保存失败，草稿仍可继续编辑', 'danger')
  }
}
function acknowledgeAlert(alertId: string) { if (currentPatient.value) acknowledgeCopilotAlert(currentPatient.value.registrationId, alertId) }
function setAction(actionId: string, state: 'ACCEPTED' | 'DISMISSED') { if (currentPatient.value) setActionState(currentPatient.value.registrationId, actionId, state) }
async function toggleVoice() { if (currentPatient.value && session.value) await toggleCopilotVoice(currentPatient.value.registrationId, session.value.id) }
async function completeVisit() {
  if (!currentPatient.value) return
  const result = completeCopilot(currentPatient.value.registrationId)
  if (!result.ok) { showToast(result.reason || '请完成必要确认', 'warning'); return }
  completing.value = true
  try {
    await completeDoctorVisit({ registrationId: currentPatient.value.registrationId, copilotSessionId: session.value?.id, confirmedDraftId: session.value?.draft?.id, highRiskAlertIds: session.value?.alerts.filter(alert => alert.severity === 'CRITICAL' && alert.acknowledged).map(alert => alert.id) })
    clearPersistedSession(currentPatient.value.registrationId)
    const current = patients.value.find(patient => patient.registrationId === currentPatient.value?.registrationId)
    if (current) { current.status = 'COMPLETED'; current.statusText = '已完成' }
    showToast('本次就诊已完成', 'success')
    const next = patients.value.find(patient => ['PENDING', 'IN_PROGRESS'].includes(patient.status))
    if (next) selectedRegistrationId.value = next.registrationId
    else await router.push('/dashboard')
  } catch (cause) {
    showToast(cause instanceof Error ? cause.message : '完成就诊失败，请稍后重试', 'danger')
  } finally { completing.value = false }
}
watch(currentPatient, syncSession, { immediate: true })
watch([selectedRegistrationId, messageDraft, messageSpeaker], () => {
  if (!currentPatient.value) return
  rememberRegistration(currentPatient.value.registrationId)
  saveComposerDraft(currentPatient.value.registrationId, { text: messageDraft.value, speaker: messageSpeaker.value })
})
watch(() => session.value?.draft?.sections.physicalExam, value => {
  if (typeof value === 'string' && value !== serializePhysicalExam(physicalExamForm.value)) physicalExamForm.value = parsePhysicalExam(value)
})
onMounted(async () => {
  if (!copilotEnabled) {
    await router.replace('/consultation-record')
    return
  }
  try {
    patients.value = await fetchDoctorPatientQueue()
    patients.value.forEach(patient => ensureSession(patient))
    const params = new URLSearchParams(window.location.search)
    const routePatient = Number(params.get('patientId'))
    const routeRegistration = Number(params.get('registrationId'))
    const rememberedRegistration = getRememberedRegistration()
    const rememberedPatient = patients.value.find(patient => patient.registrationId === rememberedRegistration)
    selectedRegistrationId.value = routeRegistration || patients.value.find(patient => patient.patientId === routePatient)?.registrationId || rememberedPatient?.registrationId || patients.value.find(patient => ['PENDING', 'IN_PROGRESS'].includes(patient.status))?.registrationId || patients.value[0]?.registrationId || 0
    if (selectedRegistrationId.value) rememberRegistration(selectedRegistrationId.value)
    currentTime.value = formatTime(new Date().toISOString())
  } catch (cause) { showToast(cause instanceof Error ? cause.message : '候诊队列加载失败', 'danger') }
  finally { loading.value = false }
})
</script>

<style scoped>
.copilot-workbench { display:grid; grid-template-columns:244px minmax(460px,1fr) 330px; min-height:calc(100vh - 104px); margin:-4px -8px -8px; border:1px solid var(--border); border-radius:14px; overflow:hidden; background:var(--surface); }
.queue-panel,.assistant-panel { min-width:0; background:color-mix(in oklch,var(--bg) 78%,var(--surface)); }
.queue-panel { display:flex; flex-direction:column; border-right:1px solid var(--border); }
.queue-heading,.assistant-header,.section-toolbar,.patient-header { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.queue-heading { padding:20px 16px 12px; }
.eyebrow { color:var(--muted); font:600 10px/1.2 var(--font-mono); letter-spacing:.08em; }
.queue-heading h2,.assistant-header h2,.section-toolbar h2 { margin-top:6px; font:700 17px/1.2 var(--font-display); }
.queue-total { min-width:28px; height:28px; display:grid; place-items:center; border-radius:999px; background:var(--accent-soft); color:var(--accent); font:700 12px/1 var(--font-mono); }
.queue-metrics { display:grid; grid-template-columns:repeat(3,1fr); gap:1px; margin:0 12px 12px; border:1px solid var(--border); border-radius:8px; overflow:hidden; background:var(--border); }
.queue-metrics div { padding:9px 4px; text-align:center; background:var(--surface); }
.queue-metrics strong { display:block; font:700 17px/1 var(--font-mono); }
.queue-metrics span { display:block; margin-top:4px; color:var(--muted); font-size:10px; }
.queue-toolbar { display:grid; gap:8px; padding:0 12px 12px; }
.queue-search,.queue-select,.speaker-select,.composer textarea,.transcript-text,.draft-field textarea { border:1px solid var(--border); border-radius:8px; background:var(--surface); color:var(--fg); outline:none; }
.queue-search,.queue-select,.speaker-select { width:100%; padding:8px 10px; font-size:12px; }
.queue-search:focus,.queue-select:focus,.speaker-select:focus,.composer textarea:focus,.transcript-text:focus,.draft-field textarea:focus { border-color:var(--accent); box-shadow:0 0 0 3px var(--accent-soft); }
.queue-list { flex:1; overflow-y:auto; padding:0 8px; }
.queue-card { position:relative; width:100%; display:flex; gap:10px; padding:12px 9px; border:1px solid transparent; border-radius:10px; color:var(--fg); text-align:left; cursor:pointer; }
.queue-card:hover { background:var(--accent-light); }
.queue-card.active { border-color:color-mix(in oklch,var(--accent) 40%,var(--border)); background:var(--surface); box-shadow:var(--shadow-sm); }
.queue-avatar,.patient-avatar { flex:0 0 auto; display:grid; place-items:center; border-radius:50%; font-weight:700; }
.queue-avatar { width:32px; height:32px; font-size:13px; }
.queue-card-main { display:grid; min-width:0; flex:1; gap:4px; }
.queue-card-top,.queue-card-tags,.transcript-meta,.alert-heading,.alert-footer,.draft-footer,.action-buttons,.assistant-footer { display:flex; align-items:center; gap:6px; }
.queue-card-top strong { font-size:13px; }
.queue-no { margin-left:auto; color:var(--muted); font:11px/1 var(--font-mono); }
.queue-card-meta,.queue-card-complaint { overflow:hidden; color:var(--muted); font-size:11px; text-overflow:ellipsis; white-space:nowrap; }
.queue-card-complaint { color:var(--fg); }
.queue-card-tags { flex-wrap:wrap; }
.status-tag,.risk-label,.mini-alert,.risk-pill,.ai-badge,.section-state,.count-badge { display:inline-flex; align-items:center; width:fit-content; border-radius:999px; white-space:nowrap; }
.status-tag { padding:3px 7px; font-size:10px; }
.risk-label { color:var(--muted); font-size:10px; }
.mini-alert { padding:2px 6px; background:var(--danger-soft); color:var(--danger); font-size:10px; }
.queue-live { width:6px; height:6px; margin-top:4px; border-radius:50%; background:var(--info); box-shadow:0 0 0 3px var(--info-soft); }
.queue-empty { display:grid; place-items:center; gap:8px; min-height:180px; padding:24px; color:var(--muted); text-align:center; font-size:12px; }
.queue-empty strong { color:var(--fg); font-size:13px; }
.queue-footer { display:grid; gap:6px; padding:12px 16px 16px; border-top:1px solid var(--border); }
.quiet-link,.section-link { color:var(--accent); font-size:11px; }
.queue-sync { color:var(--muted); font-size:10px; }
.encounter-panel { min-width:0; overflow-y:auto; background:var(--surface); }
.encounter-empty { display:grid; place-items:center; align-content:center; min-height:70vh; padding:40px; text-align:center; }
.empty-symbol { width:44px; height:44px; display:grid; place-items:center; margin-bottom:14px; border:1px dashed var(--border); border-radius:12px; color:var(--accent); font-size:24px; }
.encounter-empty h2 { font-size:17px; }
.encounter-empty p { margin-top:6px; color:var(--muted); font-size:13px; }
.patient-header { align-items:flex-start; padding:18px 22px 14px; border-bottom:1px solid var(--border); }
.patient-heading { display:flex; gap:12px; min-width:0; }
.patient-avatar { width:44px; height:44px; font-size:16px; }
.patient-title-line { display:flex; align-items:center; flex-wrap:wrap; gap:7px; }
.patient-title-line h1 { font:700 19px/1.2 var(--font-display); }
.patient-heading p { margin-top:5px; color:var(--muted); font-size:11px; }
.patient-heading .patient-complaint { color:var(--fg); font-size:12px; }
.risk-pill { padding:4px 8px; font-size:10px; }
.patient-actions { display:flex; gap:8px; flex-shrink:0; }
.visit-stepper { display:flex; align-items:center; gap:7px; padding:10px 22px; border-bottom:1px solid var(--border); color:var(--muted); font-size:11px; }
.step { display:inline-flex; align-items:center; gap:5px; white-space:nowrap; }
.step b { display:grid; place-items:center; width:18px; height:18px; border-radius:50%; background:var(--fg-soft); font:600 10px/1 var(--font-mono); }
.step.active { color:var(--accent); font-weight:600; }
.step.active b { background:var(--accent); color:#fff; }
.step-connector { flex:0 1 28px; height:1px; background:var(--border); }
.transcript-section,.draft-section { padding:18px 22px; border-bottom:1px solid var(--border); }
.section-toolbar { align-items:flex-end; margin-bottom:12px; }
.toolbar-actions { display:flex; align-items:center; gap:7px; }
.local-save-state { color:var(--success); font-size:10px; white-space:nowrap; }
.voice-error { color:var(--warning); font-size:11px; }
.btn.recording { border-color:var(--danger); color:var(--danger); background:var(--danger-soft); }
.mic-dot { width:7px; height:7px; border-radius:50%; background:currentColor; }
.transcript-log { display:grid; gap:11px; max-height:265px; overflow-y:auto; padding:2px 2px 4px; }
.transcript-row { display:flex; gap:9px; }
.speaker-avatar { width:26px; height:26px; flex:0 0 auto; display:grid; place-items:center; border-radius:8px; background:var(--fg-soft); color:var(--muted); font-size:11px; }
.transcript-row.doctor .speaker-avatar { background:var(--accent-soft); color:var(--accent); }
.transcript-row.patient .speaker-avatar { background:var(--info-soft); color:var(--info); }
.transcript-body { min-width:0; flex:1; }
.transcript-meta { margin-bottom:4px; color:var(--muted); font-size:10px; }
.speaker-role-button { padding:0; border:0; border-bottom:1px dashed currentColor; background:transparent; color:var(--fg); font:600 11px/1.3 var(--font-body); cursor:pointer; }
.speaker-role-button:hover,.speaker-role-button:focus-visible { color:var(--accent); outline:none; }
.speaker-role-button.unknown { color:var(--muted); }
.confidence { color:var(--success); }
.transcript-text { display:block; width:100%; min-height:34px; resize:vertical; padding:7px 9px; font-size:12px; line-height:1.5; }
.composer { display:grid; grid-template-columns:70px 1fr auto; gap:7px; align-items:end; margin-top:12px; }
.composer textarea { width:100%; min-height:40px; resize:vertical; padding:8px 10px; font-size:12px; }
.treatment-section { padding:18px 22px 20px; border-bottom:1px solid var(--border); }
.treatment-state { padding:4px 8px; background:var(--warning-soft); color:var(--warning); font-size:10px; }
.treatment-state.ready { background:var(--success-soft); color:var(--success); }
.treatment-locked { display:flex; align-items:center; gap:10px; padding:13px 14px; border:1px dashed var(--border); background:var(--fg-soft); color:var(--muted); }
.treatment-lock { width:22px; height:22px; display:grid; place-items:center; flex:0 0 auto; border-radius:50%; background:var(--muted); color:var(--surface); font:600 11px/1 var(--font-mono); }
.treatment-locked strong { display:block; color:var(--fg); font-size:12px; }
.treatment-locked p { margin-top:3px; font-size:11px; }
.treatment-actions { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:9px; }
.treatment-action { display:flex; align-items:center; gap:9px; min-width:0; padding:12px; border:1px solid var(--border); border-radius:8px; background:var(--surface); color:var(--fg); text-decoration:none; transition:border-color .15s,box-shadow .15s,transform .15s; }
.treatment-action:hover,.treatment-action:focus-visible { border-color:var(--accent); box-shadow:0 3px 12px color-mix(in oklch,var(--accent) 12%,transparent); transform:translateY(-1px); outline:none; }
.treatment-action-icon { width:28px; height:28px; display:grid; place-items:center; flex:0 0 auto; border-radius:7px; background:var(--accent-soft); color:var(--accent); font:700 11px/1 var(--font-mono); }
.treatment-action > span:nth-child(2) { min-width:0; flex:1; }
.treatment-action strong,.treatment-action small { display:block; }
.treatment-action strong { font-size:12px; }
.treatment-action small { margin-top:3px; color:var(--muted); font-size:10px; line-height:1.35; }
.treatment-arrow { color:var(--accent); font-size:16px; }
.treatment-note { margin-top:9px; color:var(--muted); font-size:10px; }
.draft-status { display:inline-flex; align-items:center; gap:5px; color:var(--muted); font-size:11px; }
.draft-status.confirmed { color:var(--success); }
.draft-status.generated,.draft-status.edited { color:var(--accent); }
.draft-status.empty,.draft-status.stale { color:var(--warning); }
.status-dot { display:inline-block; width:7px; height:7px; border-radius:50%; background:currentColor; }
.draft-loading,.draft-empty { display:grid; place-items:center; gap:9px; min-height:140px; padding:20px; color:var(--muted); text-align:center; font-size:12px; }
.draft-loading { display:flex; justify-content:center; text-align:left; }
.draft-loading p { margin-top:4px; }
.draft-empty strong { color:var(--fg); font-size:13px; }
.draft-empty span { max-width:320px; }
.draft-content { min-width:0; }
.draft-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:10px; }
.draft-field { display:grid; gap:5px; }
.draft-field span { color:var(--muted); font-size:11px; }
.draft-field.required span { color:var(--fg); font-weight:600; }
.draft-field em { margin-left:3px; color:var(--danger); font-size:10px; font-style:normal; }
.draft-field.missing textarea { border-color:var(--warning); background:var(--warning-soft); }
.draft-field textarea { width:100%; min-height:58px; resize:vertical; padding:8px 9px; font-size:12px; line-height:1.5; }
.physical-exam-field { grid-column:1 / -1; padding:12px; border:1px solid var(--border); border-radius:9px; background:color-mix(in oklch,var(--bg) 60%,var(--surface)); }
.physical-exam-field.missing { border-color:var(--warning); }
.physical-exam-heading { display:flex; align-items:baseline; justify-content:space-between; gap:10px; margin-bottom:9px; }
.physical-exam-heading > span { color:var(--fg); font-size:11px; font-weight:600; }
.physical-exam-heading small { color:var(--muted); font-size:10px; font-weight:400; }
.vitals-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; }
.vitals-grid label,.exam-note-grid label { display:grid; gap:4px; min-width:0; }
.vitals-grid label > span,.exam-note-grid label > span { color:var(--muted); font-size:10px; }
.unit-input,.blood-pressure-input { display:flex; align-items:center; min-width:0; border:1px solid var(--border); border-radius:7px; background:var(--surface); }
.unit-input input,.blood-pressure-input input { width:100%; min-width:0; border:0; outline:0; background:transparent; color:var(--fg); padding:7px 7px; font:12px/1.2 var(--font-body); }
.unit-input em,.blood-pressure-input em { flex:0 0 auto; padding-right:7px; color:var(--muted); font:10px/1 var(--font-body); font-style:normal; }
.blood-pressure-input b { color:var(--muted); font-size:12px; font-weight:400; }
.exam-note-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px; margin-top:9px; }
.exam-note-grid textarea { min-height:58px; }
.physical-exam-help { margin-top:8px; color:var(--muted); font-size:10px; line-height:1.5; }
.physical-exam-help summary { display:inline-block; cursor:pointer; color:var(--accent); }
.physical-exam-help span { display:block; margin-top:4px; }
.draft-footer { justify-content:flex-end; flex-wrap:wrap; margin-top:12px; }
.source-note { margin-right:auto; color:var(--muted); font-size:10px; }
.source-note summary { cursor:pointer; color:var(--accent); }
.source-note span { display:inline; margin-left:5px; }
.draft-hint { margin-top:8px; color:var(--warning); font-size:11px; }
.assistant-panel { display:flex; flex-direction:column; overflow-y:auto; border-left:1px solid var(--border); }
.assistant-header { align-items:flex-start; padding:18px 16px 14px; border-bottom:1px solid var(--border); }
.assistant-mark { width:30px; height:30px; display:grid; place-items:center; flex-shrink:0; border-radius:9px; background:var(--accent); color:#fff; font-size:16px; }
.assistant-header h2 { margin-top:0; font-size:15px; }
.assistant-header p { margin-top:3px; color:var(--muted); font-size:10px; }
.ai-badge { margin-left:auto; padding:4px 7px; background:var(--accent-soft); color:var(--accent); font-size:10px; }
.assistant-section { padding:14px 16px; border-bottom:1px solid var(--border); }
.assistant-section-title { display:flex; align-items:center; justify-content:space-between; gap:8px; margin-bottom:9px; font-size:12px; font-weight:700; }
.section-state { padding:3px 6px; background:var(--success-soft); color:var(--success); font-size:10px; font-weight:500; }
.summary-text { color:var(--fg); font-size:12px; line-height:1.6; }
.summary-facts { display:grid; gap:7px; margin-top:12px; }
.summary-facts div { display:grid; grid-template-columns:62px 1fr; gap:5px; font-size:11px; }
.summary-facts span { color:var(--muted); }
.summary-facts strong { font-weight:500; overflow-wrap:anywhere; }
.result-list,.alert-list,.action-list,.timeline { display:grid; gap:8px; }
.result-row { display:flex; gap:8px; }
.result-state { width:7px; height:7px; flex:0 0 auto; margin-top:5px; border-radius:50%; background:var(--muted); }
.result-state.abnormal { background:var(--warning); }
.result-state.normal { background:var(--success); }
.result-row strong,.assistant-action strong { font-size:11px; }
.result-row p,.assistant-action p { margin-top:2px; color:var(--muted); font-size:10px; line-height:1.45; }
.count-badge { min-width:19px; justify-content:center; padding:3px 6px; background:var(--fg-soft); color:var(--muted); font:600 10px/1 var(--font-mono); }
.count-badge.danger { background:var(--danger-soft); color:var(--danger); }
.assistant-alert { padding:9px; border:1px solid var(--border); border-radius:8px; background:var(--surface); }
.assistant-alert.critical { border-color:color-mix(in oklch,var(--danger) 32%,var(--border)); background:var(--danger-soft); }
.assistant-alert.warning { border-color:color-mix(in oklch,var(--warning) 32%,var(--border)); background:var(--warning-soft); }
.assistant-alert.acknowledged { opacity:.62; }
.alert-heading { align-items:baseline; }
.alert-heading strong { font-size:11px; }
.alert-severity { color:var(--danger); font-size:10px; font-weight:700; }
.warning .alert-severity { color:var(--warning); }
.assistant-alert p { margin-top:5px; font-size:11px; line-height:1.5; }
.alert-footer { justify-content:space-between; margin-top:7px; color:var(--muted); font-size:9px; }
.alert-footer button,.action-buttons button { color:var(--accent); font-size:10px; font-weight:600; }
.assistant-empty { color:var(--muted); font-size:11px; }
.assistant-action { display:grid; gap:6px; padding-bottom:8px; border-bottom:1px solid var(--border); }
.assistant-action:last-child { border-bottom:0; padding-bottom:0; }
.assistant-action.accepted { opacity:.65; }
.assistant-action.dismissed { opacity:.45; text-decoration:line-through; }
.action-buttons { justify-content:flex-end; }
.action-buttons .muted-action { color:var(--muted); font-weight:400; }
.action-buttons span { color:var(--muted); font-size:10px; }
.timeline-item { display:flex; gap:8px; }
.timeline-dot { width:7px; height:7px; flex:0 0 auto; margin-top:5px; border-radius:50%; background:var(--accent); }
.timeline-dot.exam { background:var(--info); }
.timeline-dot.prescription { background:var(--warning); }
.timeline-item span { display:block; color:var(--muted); font:10px/1.3 var(--font-mono); }
.timeline-item strong { display:block; margin-top:2px; font-size:11px; }
.timeline-item p { margin-top:2px; color:var(--muted); font-size:10px; line-height:1.45; }
.assistant-footer { justify-content:space-between; margin-top:auto; padding:11px 16px; color:var(--muted); font-size:9px; }
.assistant-footer > span:first-child { display:inline-flex; align-items:center; gap:5px; }
.assistant-footer .status-dot { color:var(--success); width:6px; height:6px; }
.copilot-toast { position:fixed; right:28px; bottom:24px; z-index:20; padding:10px 14px; border:1px solid var(--border); border-radius:9px; background:var(--surface); box-shadow:var(--shadow-lg); color:var(--fg); font-size:12px; }
.copilot-toast.success { border-color:var(--success); }
.copilot-toast.warning { border-color:var(--warning); }
.copilot-toast.danger { border-color:var(--danger); color:var(--danger); }
.danger-text,.high { color:var(--danger); }
.mid { color:var(--warning); }
.low { color:var(--success); }
.queue-avatar.high,.patient-avatar.high,.risk-pill.high { background:var(--danger-soft); color:var(--danger); }
.queue-avatar.mid,.patient-avatar.mid,.risk-pill.mid { background:var(--warning-soft); color:var(--warning); }
.queue-avatar.low,.patient-avatar.low,.risk-pill.low { background:var(--success-soft); color:var(--success); }
.status-tag.wait { background:var(--warning-soft); color:var(--warning); }
.status-tag.treating { background:var(--info-soft); color:var(--info); }
.status-tag.done { background:var(--success-soft); color:var(--success); }
.accent-text { color:var(--accent); }
.sr-only { position:absolute; width:1px; height:1px; padding:0; margin:-1px; overflow:hidden; clip:rect(0,0,0,0); white-space:nowrap; border:0; }
@media (max-width:1370px) { .copilot-workbench { grid-template-columns:220px minmax(420px,1fr) 300px; } .patient-header,.transcript-section,.draft-section { padding-left:16px; padding-right:16px; } }
@media (max-width:1120px) { .copilot-workbench { grid-template-columns:220px minmax(0,1fr); } .assistant-panel { grid-column:1 / -1; display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); border-top:1px solid var(--border); border-left:0; } .assistant-header,.assistant-footer { grid-column:1 / -1; } .assistant-footer { border-top:1px solid var(--border); } }
@media (max-width:780px) {
  .copilot-workbench {
    display: block;
    margin: 0;
    min-height: auto;
    overflow: visible;
    border-radius: 10px;
  }
  .queue-panel {
    max-height: 270px;
    border-right: 0;
    border-bottom: 1px solid var(--border);
  }
  .queue-heading { padding: 14px 14px 9px; }
  .queue-metrics { margin-bottom: 9px; }
  .queue-toolbar { gap: 6px; padding: 0 10px 9px; }
  .queue-list { max-height: 112px; padding-inline: 6px; }
  .queue-card { padding: 8px 7px; }
  .queue-empty { min-height: 96px; padding: 12px 16px; }
  .queue-footer { padding: 9px 12px 10px; }
  .assistant-panel { display:block; }
  .patient-header,.section-toolbar { align-items:flex-start; flex-direction:column; }
  .patient-header { padding: 14px 14px 12px; }
  .patient-actions,.toolbar-actions { width:100%; justify-content:flex-end; flex-wrap:wrap; }
  .visit-stepper { padding: 9px 14px; overflow-x:auto; }
  .transcript-section,.draft-section,.treatment-section { padding: 14px; }
  .draft-grid,.treatment-actions,.vitals-grid,.exam-note-grid { grid-template-columns:1fr; }
  .physical-exam-heading { align-items:flex-start; flex-direction:column; }
  .composer { grid-template-columns:1fr; }
  .source-note { width:100%; }
  .encounter-empty { min-height: 38vh; padding: 28px 18px; }
  .encounter-empty h2 { font-size: 16px; }
  .encounter-empty p { max-width: 28ch; }
}
</style>
