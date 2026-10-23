<template>
  <div class="rx-layout">
    <!-- ═══ 左栏：患者列表 ═══ -->
    <aside class="rx-queue">
      <div class="rq-head">
        <h3>患者列表</h3>
        <span class="rq-count">{{ patientQueue.length }} 位</span>
      </div>
      <div v-if="queueLoading" class="rq-state">加载中...</div>
      <div v-else-if="patientQueue.length === 0" class="rq-state">暂无待诊患者</div>
      <div v-else class="rq-list">
        <div
          v-for="p in patientQueue"
          :key="p.registrationId"
          class="rq-item"
          :class="{ active: p.registrationId === selectedRegId }"
          @click="selectPatient(p)"
        >
          <div class="rq-avatar">{{ p.patientName[0] }}</div>
          <div class="rq-info">
            <div class="rq-line1">
              <span class="rq-name">{{ p.patientName }}</span>
              <span class="rq-no">{{ p.queueNo }} 号</span>
            </div>
            <div class="rq-line2">{{ p.chiefComplaint }}</div>
            <div class="rq-line3">
              <span v-if="p.gender">{{ p.gender }} · {{ p.age }} 岁</span>
              <span v-if="p.riskLevel" class="rq-risk" :class="p.riskLevel === '高风险' ? 'high' : p.riskLevel === '中风险' ? 'mid' : 'low'">{{ p.riskLevel }}</span>
            </div>
          </div>
        </div>
      </div>
    </aside>

    <!-- ═══ 右栏：处方 ═══ -->
    <div class="rx-page">
    <div class="rx-page-head">
      <div><h2>处方处理</h2><p>录入用药方案，完成审核后提交处方</p></div>
      <button type="button" class="back-button" @click="returnToEncounter" aria-label="返回门诊接诊工作台"><span aria-hidden="true">←</span>返回接诊</button>
    </div>
    <div class="drug-section">
      <div class="drug-section-head">
        <span class="drug-section-title">处方明细</span>
        <span class="drug-section-meta">{{ drugs.length }} 种药品</span>
      </div>

      <div v-if="isReadonly" class="readonly-banner">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><path d="M8 2v12M2 8h12"/></svg>
        该患者已有处方（{{ existingPrescription?.prescriptionNo }}），仅可查看
      </div>

      <div v-for="(drug, idx) in drugs" :key="idx" class="drug-card" :class="{ readonly: isReadonly }">
        <div class="drug-head">
          <div class="drug-name-wrap">
            <input class="drug-name" v-model="drug.name" placeholder="输入药品名称搜索库存" @input="onDrugInput(drug, idx)" @focus="onDrugFocus(idx)" @blur="onDrugBlur(idx)" @keydown.down.prevent="moveSug(idx, 1)" @keydown.up.prevent="moveSug(idx, -1)" @keydown.enter.prevent="selectSug(idx)" @keydown.esc="closeSug(idx)" :disabled="isReadonly" />
            <div v-if="drug.showSug && drug.filtered?.length" class="drug-sug-dropdown">
              <div v-for="(item, si) in drug.filtered" :key="item.inventoryId" class="sug-row" :class="{ highlight: si === drug.highlightIdx }" @mousedown.prevent="pickDrug(idx, item)">
                <div class="sug-text">
                  <span class="sug-name">{{ item.drugName }}</span>
                  <span class="sug-spec">{{ item.specification }}</span>
                </div>
                <span class="sug-stock" :class="stockClass(item)">{{ stockLabel(item) }}</span>
              </div>
            </div>
          </div>
          <input class="drug-spec" v-model="drug.spec" placeholder="规格，如 250ml:50g" :disabled="isReadonly" />
          <button v-if="drugs.length > 1 && !isReadonly" class="drug-del" @click="removeDrug(idx)">×</button>
        </div>
        <div v-if="drug.matchStock" class="drug-stock-hint" :class="drug.matchStock.warning ? 'low' : 'ok'">
          <svg viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.3" width="10" height="10"><path d="M2 6l3 3 5-5"/></svg>
          库存 {{ drug.matchStock.stockQuantity }}{{ drug.matchStock.warning ? '，库存紧张' : '' }}
        </div>

        <div class="drug-body">
          <select class="drug-freq" v-model="drug.frequency" :disabled="isReadonly">
            <option>每日 1 次</option><option>每日 2 次</option><option>每日 3 次</option>
            <option>每 8 小时</option><option>睡前 1 次</option>
          </select>
          <input class="drug-dosage" v-model="drug.dosage" placeholder="用量，如 250ml" :disabled="isReadonly" />
          <select class="drug-route" v-model="drug.route" :disabled="isReadonly">
            <option>口服</option><option>静脉滴注</option><option>外用</option>
          </select>
        </div>
      </div>

      <button class="add-drug" @click="addDrug" :disabled="isReadonly">
        <svg viewBox="0 0 14 14" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M7 2v10M2 7h10"/></svg>
        添加药品
      </button>
    </div>

    <!-- AI 工具栏 -->
    <div v-if="!isReadonly" class="ai-tools">
      <button class="ai-btn" @click="generateAiPrescription" :disabled="aiRxGenerating">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="13" height="13"><path d="M8 2v12M2 8h12" stroke-linecap="round"/><circle cx="8" cy="8" r="6"/></svg>
        {{ aiRxGenerating ? '生成中...' : 'AI 开方' }}
      </button>
      <button class="ai-btn" @click="auditPrescription" :disabled="auditStatus === 'pending' || auditStatus === 'complete' || !drugs.some(d => d.name.trim())">
        <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="13" height="13"><path d="M13 4l-7 7-3-3" stroke-linecap="round" stroke-linejoin="round"/></svg>
        {{ auditStatus === 'pending' ? '审核中...' : auditStatus === 'complete' ? '已完成审核' : '审核' }}
      </button>
      <span class="ai-hint">智能推荐 · 用药风险审查</span>

      <div v-if="aiRxDraft.length > 0" class="ai-draft">
        <div class="ad-head">
          <span>AI 推荐处方 ({{ aiRxDraft.length }})</span>
          <div class="ad-actions">
            <button class="ad-action" @click="acceptAllAiRx">全部接受</button>
            <button class="ad-action" @click="rejectAllAiRx">全部拒绝</button>
            <button class="ad-action ad-close" @click="aiRxDraft = []">×</button>
          </div>
        </div>
        <div v-for="(rx, idx) in aiRxDraft" :key="idx" class="ad-item" :class="{ accepted: rx.accepted, rejected: rx.rejected }">
          <div class="ad-main">
            <div class="ad-name">{{ rx.name }} <span class="ad-spec">{{ rx.spec }}</span></div>
            <div class="ad-meta">{{ rx.dosage }} · {{ rx.frequency }} · {{ rx.route }}</div>
            <div v-if="rx.reason" class="ad-reason">{{ rx.reason }}</div>
          </div>
          <div class="ad-btns">
            <button v-if="!rx.accepted && !rx.rejected" class="btn-sm btn-primary" @click="acceptAiRx(idx)">接受</button>
            <button v-if="!rx.accepted && !rx.rejected" class="btn-sm" @click="rejectAiRx(idx)">拒绝</button>
            <span v-if="rx.accepted" class="ad-status ok">已接受</span>
            <span v-if="rx.rejected" class="ad-status no">已拒绝</span>
          </div>
        </div>
      </div>

      <div v-if="auditResult" class="audit-box" :class="'audit-' + auditRiskClass">
        <div class="audit-row">
          <span class="audit-tag" :class="'tag-' + auditRiskClass">{{ auditResult.riskLevel }}</span>
          <span class="audit-text">{{ auditResult.reviewResult }}</span>
          <button class="audit-dismiss" @click="dismissAudit">×</button>
        </div>
        <div class="audit-body">{{ auditResult.reviewSuggestion }}</div>
        <EvidenceGateBadge :summary="auditResult.evidenceSummary" :claims="auditResult.claims" :model-used="auditResult.modelUsed" />
        <div v-if="auditResult.interactions?.length" class="audit-section">
          <div class="audit-sub">药物相互作用</div>
          <div v-for="(item, idx) in auditResult.interactions" :key="idx" class="audit-warn" :class="'warn-' + item.risk">
            <strong>{{ item.drugs }}</strong>
            <p>{{ item.description }}</p>
          </div>
        </div>
        <div v-if="auditResult.allergyRisks?.length" class="audit-section">
          <div class="audit-sub">过敏风险</div>
          <div v-for="(item, idx) in auditResult.allergyRisks" :key="idx" class="audit-warn warn-高">
            <strong>{{ item.drug }}</strong>
            <p>{{ item.description }}</p>
          </div>
        </div>
        <div class="audit-foot">
          <button class="btn-sm btn-secondary" @click="dismissAudit">修改</button>
          <button class="btn-sm btn-primary" :disabled="!auditResult.allowSubmit || submitting" @click="confirmAfterAudit">
            {{ submitting ? '提交中...' : '确认提交' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 底部 -->
    <div class="rx-bottom">
      <template v-if="submitted">
        <span class="readonly-tip">处方已提交，当前页面不可重复提交</span>
        <button type="button" class="btn-submit secondary" @click="returnToEncounter">返回接诊</button>
      </template>
      <template v-else-if="isReadonly">
        <span class="readonly-tip">已有处方，不可修改</span>
        <button type="button" class="btn-submit secondary" @click="returnToEncounter">返回接诊</button>
      </template>
      <template v-else>
        <button class="btn-submit primary" :disabled="submitting || submitted || (auditStatus === 'complete' && !auditResult?.allowSubmit)" @click="submitPrescription">
          <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.7" width="14" height="14"><path d="M2 8l4 4 8-8" stroke-linecap="round" stroke-linejoin="round"/></svg>
          {{ submitting ? '提交中...' : '提交处方' }}
        </button>
        <button class="btn-submit secondary" @click="saveDraft">暂存</button>
        <button v-if="auditStatus === 'complete'" type="button" class="btn-submit secondary" @click="returnToEncounter">返回接诊</button>
        <span class="rx-tip" :class="{ warn: auditStatus === 'complete' && !auditResult?.allowSubmit }">{{ submitBtnTitle }}</span>
      </template>
    </div>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']">{{ toastMsg }}</div>
    </Teleport>
  </div>
</div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { fetchDoctorPrescriptionByRegistration } from '@/api/client'
const route = useRoute()
const router = useRouter()
const routeDiagnosis = String(route.query.diagnosis || '')
const { checkPrescription, createPrescription, generatePrescription } = useDoctorPrescription()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const queueLoading = ref(true)
const patientQueue = ref([])
const selectedRegId = ref(null)
const existingPrescription = ref(null)
const isReadonly = computed(() => !!existingPrescription.value)
const currentPatient = computed(() => {
  const p = patientQueue.value.find(q => q.registrationId === selectedRegId.value)
  if (p) return p
  return patientQueue.value[0] || null
})
function diagnosisFor(patient) {
  return routeDiagnosis || patient?.initialDiagnosis || patient?.chiefComplaint || ''
}
async function selectPatient(p) {
  selectedRegId.value = p.registrationId
  resetForm()
  existingPrescription.value = null
  try {
    const existing = await fetchDoctorPrescriptionByRegistration(p.registrationId)
    if (existing && existing.items?.length) {
      existingPrescription.value = existing
      drugs.value = existing.items.map(item => ({
        name: item.drugName,
        spec: item.specification,
        dosage: item.dosage,
        frequency: item.frequency,
        route: item.usageMethod,
        matchStock: null,
        showSug: false,
        filtered: [],
        highlightIdx: -1,
      }))
      showToastMsg('该患者已有处方，仅可查看', 'info')
    }
  } catch { /* 无已有处方时保持空表单 */ }
}

// ── 药库库存 ──
const inventory = ref([])
async function loadInventory() {
  try {
    const { fetchPharmacyInventory } = await import('@/api/client')
    const data = await fetchPharmacyInventory()
    inventory.value = (data || []).filter(i => i.enabled !== false)
  } catch { inventory.value = [] }
}
function stockClass(item) {
  if (!item || item.stockQuantity <= 0) return 'none'
  if (item.warning || item.stockQuantity <= item.warningThreshold) return 'low'
  return 'ok'
}
function stockLabel(item) {
  if (!item) return ''
  if (item.stockQuantity <= 0) return '无库存'
  if (item.warning || item.stockQuantity <= item.warningThreshold) return '紧张'
  return '充足'
}

// ── 药品搜索建议 ──
function getFiltered(name) {
  const q = (name || '').trim().toLowerCase()
  if (!q) return []
  return inventory.value.filter(i => i.drugName.toLowerCase().includes(q)).slice(0, 8)
}
function onDrugInput(drug, idx) { drug.showSug = true; drug.highlightIdx = -1; drug.filtered = getFiltered(drug.name); drug.matchStock = null }
function onDrugFocus(idx) { const d = drugs.value[idx]; if (d) { d.showSug = true; d.filtered = getFiltered(d.name) } }
function onDrugBlur(idx) { setTimeout(() => { const d = drugs.value[idx]; if (d) d.showSug = false }, 160) }
function closeSug(idx) { const d = drugs.value[idx]; if (d) d.showSug = false }
function moveSug(idx, dir) { const d = drugs.value[idx]; if (!d?.filtered?.length) return; d.highlightIdx = Math.max(0, Math.min(d.filtered.length - 1, (d.highlightIdx || -1) + dir)) }
function selectSug(idx) { const d = drugs.value[idx]; if (!d || d.highlightIdx < 0) return; const item = d.filtered[d.highlightIdx]; if (item) pickDrug(idx, item) }
function pickDrug(idx, item) {
  const d = drugs.value[idx]; if (!d) return
  d.name = item.drugName; d.spec = item.specification; d.matchStock = { ...item }
  d.showSug = false; d.filtered = []; d.highlightIdx = -1
}

const aiRxGenerating = ref(false)
const aiRxDraft = ref([])
async function generateAiPrescription() {
  const p = currentPatient.value; if (!p) return
  aiRxGenerating.value = true
  try {
    const result = await generatePrescription({
      registrationId: p.registrationId,
      patientId: p.patientId,
      chiefComplaint: p.chiefComplaint || '',
      presentIllness: p.presentIllness || '',
      initialDiagnosis: diagnosisFor(p)
    })
    applyAiDraft(result?.items, result?.reasoning)
  } catch (e) {
    showToastMsg(e.message || '生成失败', 'warning')
  }
  finally { aiRxGenerating.value = false }
}
function applyAiDraft(items, reasoning) {
  if (!items || items.length === 0) {
    showToastMsg(reasoning || 'AI 暂无法生成推荐，请手动开方', 'info')
    aiRxDraft.value = []
    return
  }
  aiRxDraft.value = items.map(it => ({
    name: it.drugName, spec: it.specification, dosage: it.dosage,
    frequency: it.frequency, route: it.usageMethod,
    reason: it.reason || '', accepted: false, rejected: false
  }))
}
function generateSuggestedDrugs(patient) {
  const c = (patient.chiefComplaint || '').toLowerCase()
  if (c.includes('头痛') || c.includes('呕吐') || c.includes('脑出血'))
    return [{ name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每 8 小时', route: '静脉滴注', reason: '降颅压脱水治疗' }, { name: '硝苯地平控释片', spec: '30mg', dosage: '30mg', frequency: '每日 1 次', route: '口服', reason: '控制血压' }]
  if (c.includes('麻木') || c.includes('肢体'))
    return [{ name: '阿司匹林肠溶片', spec: '100mg', dosage: '100mg', frequency: '每日 1 次', route: '口服', reason: '抗血小板治疗' }, { name: '甲钴胺片', spec: '0.5mg', dosage: '0.5mg', frequency: '每日 3 次', route: '口服', reason: '营养神经' }]
  return [{ name: '对乙酰氨基酚片', spec: '500mg', dosage: '500mg', frequency: '每日 1 次', route: '口服', reason: '对症止痛' }]
}
function acceptAiRx(idx) {
  const d = aiRxDraft.value[idx]
  if (!d || d.accepted || d.rejected) return
  d.accepted = true
  const freq = normalizeFreq(d.frequency)
  const match = inventory.value.find(i => i.drugName === d.name && i.specification === d.spec)
  drugs.value.push({
    name: d.name, spec: d.spec, dosage: d.dosage, frequency: freq, route: d.route,
    matchStock: match ? { ...match } : null,
    showSug: false, filtered: [], highlightIdx: -1,
  })
}
function normalizeFreq(f) {
  const map = {
    '1次/日': '每日 1 次', '2次/日': '每日 2 次', '3次/日': '每日 3 次',
    'bid': '每日 2 次', 'tid': '每日 3 次', 'qd': '每日 1 次',
  }
  return map[f?.trim()] || f || ''
}
function rejectAiRx(idx) { if (aiRxDraft.value[idx]) aiRxDraft.value[idx].rejected = true }
function acceptAllAiRx() { aiRxDraft.value.forEach((d, i) => { if (!d.accepted && !d.rejected) acceptAiRx(i) }) }
function rejectAllAiRx() { aiRxDraft.value.forEach(d => { if (d) d.rejected = true }) }

const AUDIT_STORAGE_KEY = 'prescription_audit_result'
const auditStatus = ref('idle')
const auditResult = ref(null)
const auditRiskClass = computed(() => { const l = auditResult.value?.riskLevel || ''; if (l.includes('高')) return 'high'; if (l.includes('中')) return 'medium'; return 'low' })
function restoreAudit() {
  try { const saved = sessionStorage.getItem(AUDIT_STORAGE_KEY); if (!saved) return; const p = currentPatient.value; const parsed = JSON.parse(saved); if (p && parsed.patientId === p.patientId) { auditResult.value = parsed.result; auditStatus.value = 'complete' } }
  catch { /* */ }
}
function auditPrescription() {
  const p = currentPatient.value; if (!p) { showToastMsg('请选择患者', 'warning'); return }
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToastMsg('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }
  auditStatus.value = 'pending'; auditResult.value = null; sessionStorage.removeItem(AUDIT_STORAGE_KEY)
  showToastMsg('审核已提交', 'info')
  checkPrescription({ registrationId: p.registrationId, patientId: p.patientId, diagnosis: diagnosisFor(p), items: drugs.value.filter(d => d.name.trim()).map(d => ({ drugName: d.name, specification: d.spec, dosage: d.dosage, frequency: d.frequency, usageMethod: d.route, quantity: '1' })) })
    .then(result => { auditResult.value = result; auditStatus.value = 'complete'; sessionStorage.setItem(AUDIT_STORAGE_KEY, JSON.stringify({ patientId: p.patientId, result })); showToastMsg('审核完成', 'success') })
    .catch(e => { auditStatus.value = 'error'; showToastMsg(e.message || '审核失败', 'warning') })
}
function dismissAudit() { auditResult.value = null; auditStatus.value = 'idle'; sessionStorage.removeItem(AUDIT_STORAGE_KEY) }
async function confirmAfterAudit() { if (auditResult.value) { await submitPrescriptionWith(auditResult.value); sessionStorage.removeItem(AUDIT_STORAGE_KEY) } }

function resetForm() {
  drugs.value = [defaultDrug()]
  aiRxDraft.value = []
  submitted.value = false
  dismissAudit()
}
function defaultDrug() { return { name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服', matchStock: null, showSug: false, filtered: [], highlightIdx: -1 } }
const drugs = ref([defaultDrug()])
const submitting = ref(false)
const submitted = ref(false)
const toastVisible = ref(false); const toastMsg = ref(''); const toastClass = ref('info')
const submitBtnTitle = computed(() => { if (!auditResult.value) return '建议先审核后提交'; if (!auditResult.value.allowSubmit) return '审核未通过，请调整后重新审核'; return '' })

function addDrug() { drugs.value.push(defaultDrug()) }
function removeDrug(idx) { if (drugs.value.length > 1) drugs.value.splice(idx, 1) }
function saveDraft() { showToastMsg('已暂存', 'info') }
function validateDrugs() {
  for (let i = 0; i < drugs.value.length; i++) {
    const d = drugs.value[i]
    if (!d.name.trim()) { showToastMsg('第 ' + (i + 1) + ' 项药品名称不能为空', 'warning'); return false }
    if (!d.spec.trim()) { showToastMsg('第 ' + (i + 1) + ' 项规格不能为空', 'warning'); return false }
    if (!d.dosage.trim()) { showToastMsg('第 ' + (i + 1) + ' 项用量不能为空', 'warning'); return false }
  }
  return true
}
async function submitPrescriptionWith(audit) {
  const p = currentPatient.value; if (!p) return
  if (submitted.value) return
  if (!validateDrugs()) { submitting.value = false; return }
  submitting.value = true
  try {
    await createPrescription({ registrationId: p.registrationId, patientId: p.patientId, diagnosis: diagnosisFor(p), riskLevel: audit?.riskLevel || '低风险', reviewResult: audit?.reviewResult || '审核通过', reviewSuggestion: audit?.reviewSuggestion || '', allowSubmit: audit?.allowSubmit !== false, items: drugs.value.filter(d => d.name.trim()).map(d => ({ drugName: d.name, specification: d.spec, dosage: d.dosage, frequency: d.frequency, usageMethod: d.route, quantity: '1' })) })
    submitted.value = true
    sessionStorage.removeItem(AUDIT_STORAGE_KEY)
    showToastMsg('处方已提交', 'success')
  } catch (e) { showToastMsg(e.message || '提交失败', 'warning') }
  finally { submitting.value = false }
}
async function submitPrescription() {
  if (submitted.value) return
  if (!validateDrugs()) return
  if (!auditResult.value) {
    showToastMsg('请先进行 AI 审核', 'warning')
    return
  }
  if (auditResult.value.allowSubmit === false) {
    showToastMsg('审核未通过，请修改处方后重新审核', 'warning')
    return
  }
  await submitPrescriptionWith(auditResult.value)
}
function showToastMsg(msg, type) { toastMsg.value = msg; toastClass.value = type || 'info'; toastVisible.value = true; setTimeout(() => { toastVisible.value = false }, 3000) }
function returnToEncounter() {
  const query = {}
  if (route.query.patientId) query.patientId = String(route.query.patientId)
  if (route.query.registrationId) query.registrationId = String(route.query.registrationId)
  router.push({ path: '/workbench', query })
}

onMounted(async () => {
  try {
    patientQueue.value = await fetchDoctorPatientQueue()
    const requestedRegistrationId = Number(route.query.registrationId)
    const requestedPatientId = Number(route.query.patientId)
    const initialPatient = patientQueue.value.find(p => (
      (requestedRegistrationId > 0 && p.registrationId === requestedRegistrationId)
      || (requestedPatientId > 0 && p.patientId === requestedPatientId)
    )) || patientQueue.value[0]
    if (initialPatient) await selectPatient(initialPatient)
  }
  catch { /* */ }
  finally { queueLoading.value = false }
  loadInventory()
})
watch(currentPatient, () => { restoreAudit() }, { immediate: true })
</script>

<style scoped>
.rx-layout { display: grid; grid-template-columns: 260px 1fr; gap: 20px; height: calc(100vh - var(--header-h) - 32px); min-height: 500px; }
.rx-page { min-width: 0; overflow-y: auto; }
.rx-page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.rx-page-head h2 { margin: 0; font: 700 20px/1.2 var(--font-display); }
.rx-page-head p { margin-top: 5px; color: var(--muted); font-size: 12px; }
.back-button { display: inline-flex; align-items: center; gap: 6px; flex-shrink: 0; padding: 7px 11px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); color: var(--fg); font: 500 12px/1.2 var(--font-body); cursor: pointer; }
.back-button:hover { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }

/* ── 左栏患者列表 ── */
.rx-queue { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); display: flex; flex-direction: column; overflow: hidden; }
.rq-head { display: flex; align-items: baseline; justify-content: space-between; padding: 14px 16px 10px; border-bottom: 1px solid var(--border); flex-shrink: 0; }
.rq-head h3 { font: 600 13px/1 var(--font-display); margin: 0; }
.rq-count { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.rq-state { padding: 24px 16px; text-align: center; font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.rq-list { flex: 1; overflow-y: auto; padding: 4px; }
.rq-item { display: flex; gap: 10px; padding: 10px 12px; cursor: pointer; border-radius: 8px; transition: background 0.12s; margin-bottom: 2px; }
.rq-item:hover { background: var(--fg-soft); }
.rq-item.active { background: var(--accent-soft); }
.rq-avatar { width: 32px; height: 32px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 13px/1 var(--font-display); flex-shrink: 0; }
.rq-item.active .rq-avatar { background: var(--accent); color: #fff; }
.rq-info { flex: 1; min-width: 0; }
.rq-line1 { display: flex; align-items: baseline; gap: 6px; }
.rq-name { font: 500 13px/1.3 var(--font-body); }
.rq-no { font: 400 10px/1 var(--font-mono); color: var(--muted); }
.rq-line2 { font: 400 11px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.rq-line3 { display: flex; gap: 6px; align-items: center; margin-top: 3px; font: 400 10px/1 var(--font-body); color: var(--muted); }
.rq-risk { padding: 1px 5px; border-radius: 999px; font: 500 9px/1 var(--font-mono); }
.rq-risk.high { background: var(--danger-soft); color: var(--danger); }
.rq-risk.mid { background: var(--warning-soft); color: var(--warning); }
.rq-risk.low { background: var(--success-soft); color: var(--success); }

/* ── 患者上下文 ── */
.patient-bar { display: flex; align-items: center; gap: 12px; padding: 0 0 20px; border-bottom: 1px solid var(--border); margin-bottom: 20px; }
.patient-avatar { width: 40px; height: 40px; border-radius: 10px; background: var(--accent); color: #fff; display: grid; place-items: center; font: 700 16px/1 var(--font-display); flex-shrink: 0; }
.patient-info { flex: 1; min-width: 0; }
.patient-name { font: 600 15px/1.3 var(--font-body); display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.patient-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-complaint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.patient-switch { padding: 4px 22px 4px 8px; border: 1px solid var(--border); border-radius: 6px; font: 500 12px/1.3 var(--font-body); background: var(--surface) url("data:image/svg+xml,%3Csvg viewBox='0 0 14 14' xmlns='http://www.w3.org/2000/svg' fill='none' stroke='%236b7c7a' stroke-width='1.5'%3E%3Cpath d='M3 5l4 4 4-4'/%3E%3C/svg%3E") no-repeat right 4px center/14px; cursor: pointer; appearance: none; outline: none; }
.patient-switch:focus { border-color: var(--accent); }

/* ── 药品区 ── */
.drug-section { margin-bottom: 16px; }
.drug-section-head { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 12px; }
.drug-section-title { font: 600 13px/1 var(--font-body); color: var(--muted); letter-spacing: 0.03em; }
.drug-section-meta { font: 400 11px/1 var(--font-mono); color: var(--muted); }
.drug-card { background: var(--surface); border: 1.5px solid var(--border); border-radius: 10px; padding: 14px; margin-bottom: 8px; transition: border-color 0.15s, box-shadow 0.15s; }
.drug-card:focus-within { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.drug-head { display: flex; gap: 10px; align-items: flex-start; }
.drug-name-wrap { flex: 1.5; position: relative; }
.drug-name { width: 100%; padding: 8px 10px; border: 1.5px solid var(--border); border-radius: 8px; font: 14px/1.4 var(--font-body); font-weight: 500; outline: none; background: var(--bg); transition: border-color 0.15s; box-sizing: border-box; }
.drug-name:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.drug-spec { flex: 1; padding: 8px 10px; border: 1.5px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); transition: border-color 0.15s; }
.drug-spec:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.drug-del { width: 32px; height: 32px; border: 0; background: transparent; color: var(--muted); cursor: pointer; border-radius: 6px; font-size: 18px; display: grid; place-items: center; flex-shrink: 0; margin-top: 1px; }
.drug-del:hover { background: var(--danger-soft); color: var(--danger); }

/* 库存搜索建议 */
.drug-sug-dropdown { position: absolute; left: 0; right: 0; top: 100%; z-index: 50; margin-top: 2px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; box-shadow: 0 6px 20px rgba(0,0,0,0.1); max-height: 200px; overflow-y: auto; }
.sug-row { display: flex; align-items: center; justify-content: space-between; padding: 7px 10px; cursor: pointer; }
.sug-row + .sug-row { border-top: 1px solid var(--border); }
.sug-row:hover, .sug-row.highlight { background: var(--accent-bg); }
.sug-text { display: flex; flex-direction: column; gap: 1px; min-width: 0; }
.sug-name { font: 500 13px/1.3 var(--font-body); }
.sug-spec { font: 400 11px/1.3 var(--font-body); color: var(--muted); margin-left: 4px; }
.sug-stock { padding: 1px 6px; border-radius: 999px; font: 500 10px/1 var(--font-body); flex-shrink: 0; }
.sug-stock.ok { background: var(--success-soft); color: var(--success); }
.sug-stock.low { background: var(--warning-soft); color: var(--warning); }
.sug-stock.none { background: var(--danger-soft); color: var(--danger); }
.drug-stock-hint { display: flex; align-items: center; gap: 4px; margin-top: 6px; font: 400 11px/1.3 var(--font-body); }
.drug-stock-hint.ok { color: var(--success); }
.drug-stock-hint.low { color: var(--warning); }
.drug-body { display: grid; grid-template-columns: 1.2fr 0.8fr 1fr; gap: 10px; margin-top: 10px; }
.drug-freq, .drug-route { padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; font: 12px/1.3 var(--font-body); background: var(--surface); outline: none; cursor: pointer; }
.drug-dosage { padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; font: 12px/1.3 var(--font-body); outline: none; background: var(--surface); }
.drug-freq:focus, .drug-route:focus, .drug-dosage:focus { border-color: var(--accent); }
.drug-stock { margin-top: 8px; font: 400 11px/1.3 var(--font-body); display: flex; align-items: center; gap: 4px; }
.drug-stock.ok { color: var(--success); }
.drug-stock.low { color: var(--warning); }

/* 只读状态 */
.readonly-banner { display: flex; align-items: center; gap: 6px; padding: 10px 14px; margin-bottom: 10px; background: var(--accent-soft); border: 1px solid var(--accent); border-radius: 8px; font: 500 12px/1.4 var(--font-body); color: var(--accent); }
.readonly-banner svg { flex-shrink: 0; }
.readonly-tip { font: 400 12px/1 var(--font-body); color: var(--muted); padding: 8px 0; }
.drug-card.readonly { opacity: 0.7; background: var(--bg); }
.drug-card.readonly input, .drug-card.readonly select { background: var(--fg-soft); cursor: not-allowed; }

.add-drug { width: 100%; display: flex; align-items: center; justify-content: center; gap: 6px; padding: 10px; border: 1.5px dashed var(--border); border-radius: 10px; background: transparent; color: var(--muted); font: 500 12px/1 var(--font-body); cursor: pointer; transition: border-color 0.15s, color 0.15s, background 0.15s; }
.add-drug:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); background: var(--accent-light); }
.add-drug:disabled { opacity: 0.4; cursor: not-allowed; }

/* ── AI 工具栏 ── */
.ai-tools { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 20px; padding: 12px 14px; background: var(--bg); border: 1px solid var(--border); border-radius: 10px; }
.ai-btn { display: inline-flex; align-items: center; gap: 5px; padding: 5px 12px; border: 1px solid var(--accent); border-radius: 6px; background: var(--surface); color: var(--accent); font: 500 12px/1.3 var(--font-body); cursor: pointer; transition: background 0.12s; white-space: nowrap; }
.ai-btn:hover:not(:disabled) { background: var(--accent-soft); }
.ai-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.ai-hint { font: 400 11px/1 var(--font-body); color: var(--muted); margin-left: auto; }

.ai-draft, .audit-box { width: 100%; margin-top: 8px; border-radius: 8px; overflow: hidden; border: 1px solid var(--accent); }
.ad-head { display: flex; justify-content: space-between; align-items: center; padding: 8px 12px; background: var(--accent-soft); font: 500 12px/1 var(--font-body); }
.ad-actions { display: flex; gap: 8px; }
.ad-action { border: 0; background: transparent; color: var(--accent); font: 500 11px/1 var(--font-body); cursor: pointer; padding: 0; }
.ad-action:hover { text-decoration: underline; }
.ad-close { color: var(--muted); font-size: 16px; line-height: 1; }
.ad-item { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 8px 12px; }
.ad-item + .ad-item { border-top: 1px solid var(--border); }
.ad-item.accepted { background: var(--success-soft); }
.ad-item.rejected { background: var(--fg-soft); opacity: 0.5; }
.ad-main { flex: 1; min-width: 0; }
.ad-name { font: 500 13px/1.3 var(--font-body); }
.ad-spec { font-weight: 400; color: var(--muted); margin-left: 4px; }
.ad-meta { font: 400 11px/1.3 var(--font-body); color: var(--muted); margin-top: 2px; }
.ad-reason { font: 400 11px/1.4 var(--font-body); color: var(--accent); margin-top: 4px; padding: 3px 8px; background: var(--accent-light); border-radius: 4px; }
.ad-btns { display: flex; gap: 4px; align-items: center; flex-shrink: 0; }
.ad-status { font: 500 10px/1 var(--font-mono); padding: 2px 6px; border-radius: 999px; }
.ad-status.ok { background: var(--success-soft); color: var(--success); }
.ad-status.no { background: var(--fg-soft); color: var(--muted); }

.audit-box { border-width: 2px; }
.audit-box.audit-high { border-color: var(--danger); }
.audit-box.audit-medium { border-color: var(--warning); }
.audit-box.audit-low { border-color: var(--success); }
.audit-row { display: flex; align-items: center; gap: 8px; padding: 8px 12px; background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-tag { padding: 2px 8px; border-radius: 999px; font: 600 11px/1 var(--font-mono); flex-shrink: 0; }
.audit-box.audit-high .audit-tag { background: var(--danger-soft); color: var(--danger); }
.audit-box.audit-medium .audit-tag { background: var(--warning-soft); color: var(--warning); }
.audit-box.audit-low .audit-tag { background: var(--success-soft); color: var(--success); }
.audit-text { font: 600 13px/1 var(--font-body); flex: 1; }
.audit-dismiss { border: 0; background: transparent; color: var(--muted); cursor: pointer; font-size: 16px; padding: 0 2px; }
.audit-body { padding: 8px 12px; font: 400 12px/1.5 var(--font-body); border-bottom: 1px solid var(--border); }
.audit-section { padding: 8px 12px; border-bottom: 1px solid var(--border); }
.audit-sub { font: 600 11px/1 var(--font-body); color: var(--muted); margin-bottom: 6px; }
.audit-warn { padding: 6px 8px; margin-bottom: 4px; background: var(--bg); border-radius: 6px; }
.audit-warn strong { font: 600 11px/1.3 var(--font-body); }
.audit-warn p { font: 400 10px/1.4 var(--font-body); color: var(--muted); margin: 2px 0 0; }
.audit-foot { display: flex; justify-content: flex-end; gap: 6px; padding: 8px 12px; background: var(--bg); }

/* ── 底部提交 ── */
.rx-bottom { display: flex; align-items: center; gap: 8px; padding: 16px 0 0; border-top: 1px solid var(--border); }
.btn-submit { display: inline-flex; align-items: center; justify-content: center; gap: 6px; border-radius: 8px; font: 500 13px/1.3 var(--font-body); cursor: pointer; border: 1.5px solid transparent; transition: background 0.12s, border-color 0.12s, opacity 0.12s; }
.btn-submit.primary { flex: 1; padding: 10px 20px; background: var(--accent); color: #fff; font-weight: 600; letter-spacing: 0.02em; }
.btn-submit.primary:hover:not(:disabled) { background: color-mix(in oklch, var(--accent) 88%, black); }
.btn-submit.primary:disabled { opacity: 0.45; cursor: not-allowed; }
.btn-submit.secondary { padding: 10px 16px; background: var(--surface); color: var(--muted); border-color: var(--border); }
.btn-submit.secondary:hover { border-color: var(--muted); color: var(--fg); }
.rx-tip { font: 400 11px/1 var(--font-body); color: var(--muted); margin-left: auto; }
.rx-tip.warn { color: var(--warning); }

.btn-sm { padding: 4px 10px; border-radius: 6px; font: 500 11px/1 var(--font-body); cursor: pointer; border: 1px solid var(--border); background: var(--surface); color: var(--fg); transition: background 0.12s; }
.btn-sm:hover:not(:disabled) { background: var(--fg-soft); }
.btn-primary { background: var(--accent); color: #fff; border-color: var(--accent); }
.btn-primary:hover:not(:disabled) { background: color-mix(in oklch, var(--accent) 88%, black) !important; }
.btn-secondary { border-color: var(--border); }

.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 8px 14px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 12px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-6px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
</style>
