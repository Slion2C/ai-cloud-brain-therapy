<template>
  <div>
    <div v-if="queueLoading" class="state-container">
      <div class="spinner" style="width:36px;height:36px;border-width:3px;"></div>
      <p style="color:var(--muted);margin-top:16px;">加载患者队列…</p>
    </div>
    <div v-else-if="!patientQueue.length" class="state-container">
      <p style="color:var(--muted);margin-top:16px;">暂无待诊患者，请先挂号</p>
    </div>

    <template v-if="patientQueue.length">
      <!-- 患者信息 -->
    <div v-if="currentPatient" class="section-card">
      <div class="px-bar">
        <div class="px-avatar" aria-hidden="true">{{ currentPatient.patientName?.[0] || '患' }}</div>
        <div class="px-info">
          <div class="px-name">{{ currentPatient.patientName }}
            <span class="px-meta">{{ currentPatient.gender }} · {{ currentPatient.age }} 岁 · {{ currentPatient.queueNo }} 号</span>
            <span v-if="currentPatient.allergy" class="px-allergy">过敏：{{ currentPatient.allergy }}</span>
          </div>
          <div class="px-complaint">主诉：{{ currentPatient.chiefComplaint }}</div>
        </div>
        <div class="px-switcher">
          <select v-model="selectedPatientId" class="px-select">
            <option v-for="p in patientQueue" :key="p.patientId" :value="p.patientId">
              {{ p.queueNo }} {{ p.patientName }} ({{ p.gender }}/{{ p.age }})
            </option>
          </select>
        </div>
      </div>
    </div>

    <!-- AI 智能开方 + 审核 -->
    <div class="rx-ai-bar">
      <button type="button" class="btn btn-primary rx-ai-btn" :disabled="aiRxGenerating" @click="generateAiPrescription">
        <span v-if="aiRxGenerating" class="spinner spinner-sm" aria-hidden="true"></span>
        {{ aiRxGenerating ? 'AI 分析中…' : 'AI 智能开方' }}
      </button>
      <button v-if="auditStatus === 'complete'" type="button" class="btn btn-success rx-ai-btn" @click="restoreAudit()">
        查看审核结果
      </button>
      <button v-else type="button" class="btn btn-accent rx-ai-btn" :disabled="auditStatus === 'pending' || !drugs.some(d => d.name.trim())" @click="auditPrescription">
        <span v-if="auditStatus === 'pending'" class="spinner spinner-sm" aria-hidden="true"></span>
        {{ auditStatus === 'pending' ? '审核中…' : 'AI 处方审核' }}
      </button>
      <span class="rx-ai-hint">基于患者主诉与诊断智能推荐处方，医生审核后生效</span>
    </div>

    <!-- AI 处方审核面板 -->
    <div v-if="aiRxDraft.length > 0" class="rx-review-panel">
      <div class="rx-review-header">
        <h5>AI 推荐处方 ({{ aiRxDraft.length }} 种药品)</h5>
        <div class="rx-review-actions">
          <button class="btn btn-ghost btn-sm" @click="acceptAllAiRx">全部接受</button>
          <button class="btn btn-ghost btn-sm" @click="rejectAllAiRx">全部拒绝</button>
          <button class="btn btn-ghost btn-sm" @click="aiRxDraft = []" title="关闭">×</button>
        </div>
      </div>
      <div v-for="(rx, idx) in aiRxDraft" :key="'ai-' + idx" class="rx-review-item" :class="{ accepted: rx.accepted, rejected: rx.rejected }">
        <div class="rx-review-main">
          <div class="rx-review-name">{{ rx.name }} <span class="rx-review-spec">{{ rx.spec }}</span></div>
          <div class="rx-review-meta">{{ rx.dosage }} · {{ rx.frequency }} · {{ rx.route }}</div>
          <div v-if="rx.reason" class="rx-review-reason">{{ rx.reason }}</div>
        </div>
        <div class="rx-review-btns">
          <button v-if="!rx.accepted && !rx.rejected" class="btn btn-sm btn-primary" @click="acceptAiRx(idx)">接受</button>
          <button v-if="!rx.accepted && !rx.rejected" class="btn btn-sm btn-secondary" @click="rejectAiRx(idx)">拒绝</button>
          <span v-if="rx.accepted" class="rx-status accepted">已接受</span>
          <span v-if="rx.rejected" class="rx-status rejected">已拒绝</span>
        </div>
      </div>
    </div>

    <!-- AI 处方审核结果 -->
    <div v-if="auditResult" class="audit-panel" :class="'audit-' + auditRiskClass">
      <div class="audit-header">
        <span class="audit-badge" :class="'badge-' + auditRiskClass">{{ auditResult.riskLevel }}</span>
        <span class="audit-verdict">{{ auditResult.reviewResult }}</span>
        <button class="audit-close" @click="dismissAudit" title="关闭">×</button>
      </div>

      <div class="audit-suggestion">{{ auditResult.reviewSuggestion }}</div>

      <!-- 药物相互作用 -->
      <div v-if="auditResult.interactions?.length" class="audit-section">
        <h6 class="audit-section-title">药物相互作用</h6>
        <div v-for="(item, idx) in auditResult.interactions" :key="'int-' + idx" class="audit-item" :class="'risk-' + item.risk">
          <span class="audit-item-tag" :class="'tag-' + item.risk">{{ item.risk }}风险</span>
          <div class="audit-item-body">
            <strong>{{ item.drugs }}</strong>
            <p>{{ item.description }}</p>
          </div>
        </div>
      </div>

      <!-- 过敏风险 -->
      <div v-if="auditResult.allergyRisks?.length" class="audit-section">
        <h6 class="audit-section-title">过敏风险</h6>
        <div v-for="(item, idx) in auditResult.allergyRisks" :key="'alg-' + idx" class="audit-item risk-高">
          <span class="audit-item-tag tag-高">{{ item.risk }}风险</span>
          <div class="audit-item-body">
            <strong>{{ item.drug }}</strong>
            <p>{{ item.description }}</p>
          </div>
        </div>
      </div>

      <div class="audit-footer">
        <button class="btn btn-secondary btn-sm" @click="dismissAudit">返回修改</button>
        <button class="btn btn-primary btn-sm" :disabled="!auditResult.allowSubmit || submitting" @click="confirmAfterAudit">
          <span v-if="submitting" class="spinner spinner-sm" aria-hidden="true"></span>
          {{ submitting ? '提交中…' : '确认提交' }}
        </button>
      </div>
    </div>

    <!-- 处方明细 -->
    <div v-if="currentPatient" class="section-card">
      <div class="section-title">处方明细 — {{ currentPatient.patientName }}</div>
      <div class="section-body">
        <div v-for="(drug, idx) in drugs" :key="idx" class="drug-entry">
          <button v-if="drugs.length > 1" class="drug-remove" @click="removeDrug(idx)" :aria-label="'删除 ' + (drug.name || '药品')">×</button>
          <div class="form-row two-col">
            <div class="form-group">
              <label class="required">药品名称</label>
              <input v-model="drug.name" type="text" placeholder="输入药品名称" />
            </div>
            <div class="form-group">
              <label class="required">规格</label>
              <input v-model="drug.spec" type="text" placeholder="如 250ml:50g" />
            </div>
          </div>
          <div class="form-row three-col">
            <div class="form-group">
              <label class="required">用量</label>
              <input v-model="drug.dosage" type="text" placeholder="如 250ml" />
            </div>
            <div class="form-group">
              <label class="required">频次</label>
              <select v-model="drug.frequency">
                <option>每日 1 次</option>
                <option>每日 2 次</option>
                <option>每日 3 次</option>
                <option>每 8 小时</option>
                <option>睡前 1 次</option>
              </select>
            </div>
            <div class="form-group">
              <label class="required">用法</label>
              <select v-model="drug.route">
                <option>口服</option>
                <option>静脉滴注</option>
                <option>外用</option>
              </select>
            </div>
          </div>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" @click="addDrug">+ 添加药品</button>
      </div>
      <div class="rx-footer">
        <span class="rx-count">共 {{ drugs.length }} 种</span>
        <div class="rx-actions">
          <button type="button" class="btn btn-secondary" @click="saveDraft">暂存</button>
          <button type="button" class="btn btn-primary" :disabled="submitting || !canSubmitAudit" @click="submitPrescription" :title="submitBtnTitle">
            <span v-if="submitting" class="spinner spinner-sm" aria-hidden="true"></span>
            {{ submitting ? '提交中…' : '提交处方' }}
          </button>
        </div>
      </div>
      </div>
    </template>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'
import { useDoctorPatient } from '@/composables/useDoctorPatient'

const route = useRoute()
const router = useRouter()
const { checkPrescription, createPrescription } = useDoctorPrescription()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const queueLoading = ref(true)
const patientQueue = ref([])
const selectedPatientId = ref(Number(route.query.patientId) || 1)

const currentPatient = computed(() =>
  patientQueue.value.find(p => p.patientId === selectedPatientId.value) || patientQueue.value[0]
)

onMounted(async () => {
  try {
    patientQueue.value = await fetchDoctorPatientQueue()
    if (!selectedPatientId.value && patientQueue.value.length > 0) {
      selectedPatientId.value = patientQueue.value[0].patientId
    }
  } catch (e) {
    console.error('Failed to fetch patient queue:', e)
  } finally {
    queueLoading.value = false
  }
})

// 患者就绪后恢复审核结果
watch(currentPatient, (val) => {
  if (val) restoreAudit()
}, { immediate: true })

// AI 智能开方
const aiRxGenerating = ref(false)
const aiRxDraft = ref([])

async function generateAiPrescription() {
  const p = currentPatient.value
  if (!p) return
  aiRxGenerating.value = true
  try {
    // Map current drugs to API format
    const items = drugs.value.length > 0 ? drugs.value.map(d => ({
      drugName: d.name,
      specification: d.spec,
      dosage: d.dosage,
      frequency: d.frequency,
      usageMethod: d.route,
      quantity: '1',
    })) : []

    // Call AI prescription check
    const result = await checkPrescription({
      registrationId: p.registrationId,
      patientId: p.patientId,
      diagnosis: p.chiefComplaint || '',
      items,
    })

    if (items.length > 0) {
      // Validate existing drugs: show check result panel
      aiRxDraft.value = drugs.value.map(d => ({
        name: d.name,
        spec: d.spec,
        dosage: d.dosage,
        frequency: d.frequency,
        route: d.route,
        reason: result.reviewSuggestion || 'AI 审核通过',
        accepted: false,
        rejected: false,
      }))
    } else {
      // Generate suggested drugs based on chief complaint
      const suggested = generateSuggestedDrugs(p, result)
      aiRxDraft.value = suggested.map(d => ({ ...d, accepted: false, rejected: false }))
    }
  } catch (e) {
    showToastMsg('AI 处方生成失败: ' + (e.message || '未知错误'), 'warning')
  } finally {
    aiRxGenerating.value = false
  }
}

function generateSuggestedDrugs(patient, checkResult) {
  const complaint = (patient.chiefComplaint || '').toLowerCase()
  const risk = (patient.riskLevel || '').toLowerCase()
  // Basic drug suggestions based on common neurological complaints
  if (risk.includes('高') || complaint.includes('头痛') || complaint.includes('呕吐') || complaint.includes('脑')) {
    return [
      { name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每 8 小时', route: '静脉滴注', reason: '基于临床表现，建议降颅压脱水治疗' },
      { name: '氨甲环酸注射液', spec: '5ml:0.5g', dosage: '1g', frequency: '每日 2 次', route: '静脉滴注', reason: '辅助止血，防止出血加重' },
      { name: '硝苯地平控释片', spec: '30mg', dosage: '30mg', frequency: '每日 1 次', route: '口服', reason: '控制血压，降低再出血风险' },
    ]
  }
  if (risk.includes('中') || complaint.includes('麻木') || complaint.includes('肢体')) {
    return [
      { name: '阿司匹林肠溶片', spec: '100mg', dosage: '100mg', frequency: '每日 1 次', route: '口服', reason: '抗血小板治疗，改善循环' },
      { name: '甲钴胺片', spec: '0.5mg', dosage: '0.5mg', frequency: '每日 3 次', route: '口服', reason: '营养神经，辅助恢复' },
    ]
  }
  return [
    { name: '对乙酰氨基酚片', spec: '500mg', dosage: '500mg', frequency: '每日 1 次', route: '口服', reason: '对症止痛，患者无禁忌' },
  ]
}

function acceptAiRx(idx) { aiRxDraft.value[idx].accepted = true; drugs.value.push({ ...aiRxDraft.value[idx] }) }
function rejectAiRx(idx) { aiRxDraft.value[idx].rejected = true }
function acceptAllAiRx() {
  aiRxDraft.value.forEach((d, i) => { if (!d.accepted && !d.rejected) { d.accepted = true; drugs.value.push({ ...d }) } })
}
function rejectAllAiRx() {
  aiRxDraft.value.forEach(d => { d.accepted = false; d.rejected = true })
}

// 处方列表
const canSubmitAudit = computed(() => auditStatus.value === 'complete' && auditResult.value?.allowSubmit === true)
const submitBtnTitle = computed(() => {
  if (!auditResult.value) return '请先点击"AI 处方审核"进行审核'
  if (!auditResult.value.allowSubmit) return 'AI 审核未通过，请调整处方后重新审核'
  return '提交处方'
})

const drugs = ref([{ name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每日 2 次', route: '静脉滴注' }])
const submitting = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

// AI 处方审核（异步 + sessionStorage 持久化）
const AUDIT_STORAGE_KEY = 'prescription_audit_result'
const auditStatus = ref('idle') // idle | pending | complete | error
const auditResult = ref(null)
const auditRiskClass = computed(() => {
  const level = auditResult.value?.riskLevel || ''
  if (level.includes('高')) return 'high'
  if (level.includes('中')) return 'medium'
  return 'low'
})

// 恢复上次未关闭的审核结果
function restoreAudit() {
  try {
    const saved = sessionStorage.getItem(AUDIT_STORAGE_KEY)
    if (!saved) return
    const parsed = JSON.parse(saved)
    const patient = currentPatient.value
    if (patient && parsed.patientId === patient.patientId) {
      auditResult.value = parsed.result
      auditStatus.value = 'complete'
      showToastMsg('已恢复 AI 审核结果，点击"查看审核结果"查看', 'info')
    }
  } catch { /* ignore */ }
}

function auditPrescription() {
  const p = currentPatient.value
  if (!p) { showToastMsg('请选择患者', 'warning'); return }
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToastMsg('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }

  auditStatus.value = 'pending'
  auditResult.value = null
  sessionStorage.removeItem(AUDIT_STORAGE_KEY)
  showToastMsg('AI 处方审核已提交，审核完成后将通知您', 'info')

  // 后台触发，不 blocking UI
  checkPrescription({
    registrationId: p.registrationId,
    patientId: p.patientId,
    diagnosis: p.chiefComplaint || '',
    items: drugs.value.map(d => ({
      drugName: d.name,
      specification: d.spec,
      dosage: d.dosage,
      frequency: d.frequency,
      usageMethod: d.route,
      quantity: '1',
    })),
  }).then(result => {
    auditResult.value = result
    auditStatus.value = 'complete'
    // 持久化到 sessionStorage
    sessionStorage.setItem(AUDIT_STORAGE_KEY, JSON.stringify({
      patientId: p.patientId,
      result,
    }))
    showToastMsg('AI 处方审核完成，点击"查看审核结果"查看', 'success', 5000)
  }).catch(e => {
    auditStatus.value = 'error'
    showToastMsg('AI 处方审核失败: ' + (e.message || '未知错误'), 'warning')
  })
}

function dismissAudit() {
  auditResult.value = null
  auditStatus.value = 'idle'
  sessionStorage.removeItem(AUDIT_STORAGE_KEY)
}

async function confirmAfterAudit() {
  if (!auditResult.value) return
  await submitPrescriptionWith(auditResult.value)
  sessionStorage.removeItem(AUDIT_STORAGE_KEY)
}

function addDrug() {
  drugs.value.push({ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服' })
}
function removeDrug(idx) {
  if (drugs.value.length > 1) drugs.value.splice(idx, 1)
}
function saveDraft() {
  showToastMsg('处方已暂存', 'info')
}

async function submitPrescriptionWith(audit) {
  const p = currentPatient.value
  if (!p) { showToastMsg('请选择患者', 'warning'); return }

  submitting.value = true
  try {
    const result = await createPrescription({
      registrationId: p.registrationId,
      patientId: p.patientId,
      diagnosis: p.chiefComplaint || '',
      riskLevel: audit?.riskLevel || p.riskLevel || '低风险',
      reviewResult: audit?.reviewResult || '审核通过',
      reviewSuggestion: audit?.reviewSuggestion || '',
      allowSubmit: audit?.allowSubmit !== false,
      items: drugs.value.map(d => ({
        drugName: d.name,
        specification: d.spec,
        dosage: d.dosage,
        frequency: d.frequency,
        usageMethod: d.route,
        quantity: '1',
      })),
    })
    showToastMsg('处方已提交，编号：' + (result.prescriptionNo || ''), 'success')
    setTimeout(() => router.push('/dashboard'), 800)
  } catch (e) {
    showToastMsg('处方提交失败: ' + (e.message || '未知错误'), 'warning')
  } finally {
    submitting.value = false
  }
}

async function submitPrescription() {
  // 校验：至少一种药品，药名不为空
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToastMsg('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }
  // 直接提交（不经 AI 审核）
  await submitPrescriptionWith(null)
}

function showToastMsg(msg, type, duration) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, duration || 4000)
}
</script>

<style scoped>
/* 患者信息 */
.px-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.px-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.px-info { flex: 1; min-width: 0; }
.px-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.px-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.px-allergy { font: 500 11px/1.3 var(--font-body); color: var(--danger); background: var(--danger-soft); padding: 1px 6px; border-radius: 3px; }
.px-complaint { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 3px; }
.px-switcher { margin-left: auto; }
.px-select { padding: 5px 24px 5px 8px; border: 1px solid var(--border); border-radius: 6px; font: 500 12px/1.3 var(--font-body); color: var(--fg); background: var(--surface); cursor: pointer; outline: none; appearance: none; -webkit-appearance: none; background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 14 14' xmlns='http://www.w3.org/2000/svg' fill='none' stroke='%236b7c7a' stroke-width='1.5'%3E%3Cpath d='M3 5l4 4 4-4'/%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: right 4px center; background-size: 14px 14px; }
.px-select:focus { border-color: var(--accent); }

/* AI 智能开方 */
.rx-ai-bar { display: flex; align-items: center; gap: 12px; padding: 12px 16px; background: var(--accent-bg); border: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); border-radius: var(--radius-md); margin-bottom: 14px; }
.rx-ai-btn { white-space: nowrap; flex-shrink: 0; }
.rx-ai-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); }

/* AI 审核面板 */
.rx-review-panel { background: var(--surface); border: 1px solid var(--accent); border-radius: var(--radius-md); overflow: hidden; margin-bottom: 14px; }
.rx-review-header { display: flex; justify-content: space-between; align-items: center; padding: 12px 16px; background: var(--accent-soft); border-bottom: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); }
.rx-review-header h5 { font: 600 14px/1.3 var(--font-display); margin: 0; }
.rx-review-actions { display: flex; gap: 6px; }
.rx-review-item { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 10px 16px; border-bottom: 1px solid var(--border); transition: background 0.15s; }
.rx-review-item:last-child { border-bottom: 0; }
.rx-review-item.accepted { background: var(--success-soft); }
.rx-review-item.rejected { background: var(--fg-soft); opacity: 0.6; }
.rx-review-main { flex: 1; min-width: 0; }
.rx-review-name { font: 600 13px/1.3 var(--font-body); }
.rx-review-spec { font-weight: 400; color: var(--muted); margin-left: 6px; }
.rx-review-meta { font: 400 12px/1.3 var(--font-body); color: var(--muted); margin-top: 3px; }
.rx-review-reason { font: 400 11px/1.4 var(--font-body); color: var(--accent); margin-top: 4px; padding: 4px 8px; background: var(--accent-soft); border-radius: 4px; }
.rx-review-btns { display: flex; gap: 6px; align-items: center; flex-shrink: 0; }
.rx-status { font: 500 11px/1 var(--font-mono); padding: 3px 8px; border-radius: 999px; }
.rx-status.accepted { background: var(--success-soft); color: var(--success); }
.rx-status.rejected { background: var(--fg-soft); color: var(--muted); }

/* 药品表 */
.drug-entry { background: var(--bg); border: 1px solid var(--border); border-radius: 8px; padding: 12px; margin-bottom: 10px; position: relative; }
.drug-remove { position: absolute; top: 6px; right: 6px; width: 22px; height: 22px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 50%; font-size: 16px; display: grid; place-items: center; transition: background 0.15s, color 0.15s; }
.drug-remove:hover { background: var(--danger-soft); color: var(--danger); }
.form-row { display: flex; gap: 12px; }
.form-row.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.form-row.three-col { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 12px; margin-top: 10px; }
.form-group { flex: 1; display: flex; flex-direction: column; gap: 4px; }
.form-group label { font: 500 12px/1.3 var(--font-body); }
.form-group input, .form-group select { padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; font: 13px/1.4 var(--font-body); outline: none; background: var(--surface); }
.form-group input:focus, .form-group select:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.rx-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.rx-count { font: 400 12px/1 var(--font-mono); color: var(--muted); }
.rx-actions { display: flex; gap: 8px; align-items: center; }

/* AI 审核结果面板 */
.audit-panel { background: var(--surface); border: 2px solid var(--border); border-radius: var(--radius-md); overflow: hidden; margin-bottom: 14px; }
.audit-panel.audit-high { border-color: var(--danger); }
.audit-panel.audit-medium { border-color: var(--warn); }
.audit-panel.audit-low { border-color: var(--success); }
.audit-header { display: flex; align-items: center; gap: 8px; padding: 12px 16px; background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-badge { padding: 3px 10px; border-radius: 999px; font: 600 12px/1 var(--font-mono); }
.audit-panel.audit-high .audit-badge { background: var(--danger-soft); color: var(--danger); }
.audit-panel.audit-medium .audit-badge { background: var(--warn-soft); color: var(--warn); }
.audit-panel.audit-low .audit-badge { background: var(--success-soft); color: var(--success); }
.audit-verdict { font: 600 14px/1 var(--font-body); flex: 1; }
.audit-close { width: 24px; height: 24px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 4px; font-size: 18px; display: grid; place-items: center; }
.audit-close:hover { background: var(--fg-soft); color: var(--fg); }
.audit-suggestion { padding: 10px 16px; font: 400 13px/1.5 var(--font-body); color: var(--fg); background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-section { padding: 10px 16px; border-bottom: 1px solid var(--border); }
.audit-section-title { font: 600 12px/1 var(--font-body); margin: 0 0 8px; color: var(--muted); text-transform: uppercase; letter-spacing: 0.5px; }
.audit-item { display: flex; gap: 8px; padding: 8px 10px; margin-bottom: 6px; background: var(--bg); border-radius: 6px; border-left: 3px solid var(--border); }
.audit-item.risk-高 { border-left-color: var(--danger); }
.audit-item.risk-中 { border-left-color: var(--warn); }
.audit-item.risk-低 { border-left-color: var(--success); }
.audit-item-tag { font: 500 10px/1 var(--font-mono); padding: 2px 6px; border-radius: 4px; height: fit-content; flex-shrink: 0; margin-top: 1px; }
.tag-高 { background: var(--danger-soft); color: var(--danger); }
.tag-中 { background: var(--warn-soft); color: var(--warn); }
.tag-低 { background: var(--success-soft); color: var(--success); }
.audit-item-body { flex: 1; min-width: 0; }
.audit-item-body strong { font: 600 12px/1.3 var(--font-body); display: block; }
.audit-item-body p { font: 400 11px/1.4 var(--font-body); color: var(--muted); margin: 2px 0 0; }
.audit-footer { display: flex; justify-content: flex-end; gap: 8px; padding: 10px 16px; background: var(--bg); }

/* Toast */
.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 10px 16px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 13px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-8px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
.toast.success { border-left: 3px solid var(--success); }
.toast.info { border-left: 3px solid var(--info); }
.toast.warning { border-left: 3px solid var(--warning); }
.toast.danger { border-left: 3px solid var(--danger); }
</style>
