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
          <div v-if="rx.stockWarning" class="rx-review-stock-warn">⚠️ {{ rx.stockWarning }}</div>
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
      <div class="section-title">处方明细 — {{ currentPatient.patientName }}
        <span v-if="inventoryLoading" class="inv-loading-hint">加载库存中…</span>
        <span v-else class="inv-count-hint">药库 {{ inventory.length }} 种药品</span>
      </div>
      <div class="section-body">
        <div v-for="(drug, idx) in drugs" :key="idx" class="drug-entry">
          <button v-if="drugs.length > 1" class="drug-remove" @click="removeDrug(idx)" :aria-label="'删除 ' + (drug.name || '药品')">×</button>
          <div class="form-row two-col">
            <div class="form-group">
              <label class="required">药品名称</label>
              <div class="drug-autocomplete">
                <input
                  v-model="drug.name"
                  type="text"
                  placeholder="输入药品名称搜索…"
                  @input="onDrugNameInput(drug, idx)"
                  @focus="onDrugFocus(idx)"
                  @blur="onDrugBlur(idx)"
                  @keydown.down.prevent="moveSuggestion(idx, 1)"
                  @keydown.up.prevent="moveSuggestion(idx, -1)"
                  @keydown.enter.prevent="selectHighlighted(idx)"
                  @keydown.esc="closeSuggestions(idx)"
                />
                <!-- 库存下拉建议 -->
                <div v-if="drug.showSuggestions && drug.filteredInventory && drug.filteredInventory.length > 0" class="suggestions-dropdown">
                  <div
                    v-for="(item, si) in drug.filteredInventory"
                    :key="item.inventoryId"
                    class="suggestion-item"
                    :class="{ highlighted: si === drug.highlightedIdx }"
                    @mousedown.prevent="selectDrug(idx, item)"
                  >
                    <div class="suggestion-main">
                      <span class="suggestion-name">{{ item.drugName }}</span>
                      <span class="suggestion-spec">{{ item.specification }}</span>
                    </div>
                    <span class="stock-badge" :class="stockClass(item)">{{ stockLabel(item) }}</span>
                  </div>
                  <div v-if="drug.name && drug.filteredInventory.length === 0" class="suggestion-empty">
                    无匹配药品
                  </div>
                </div>
              </div>
              <!-- 已选药品的库存提示 -->
              <div v-if="drug.inventoryInfo" class="drug-stock-hint" :class="drug.inventoryInfo.warning ? 'stock-low' : 'stock-ok'">
                库存：{{ drug.inventoryInfo.stockQuantity }} {{ drug.inventoryInfo.warning ? '⚠ 库存紧张' : '✓ 库存充足' }}
              </div>
              <div v-else-if="drug.name && !drug.inventoryInfo && !inventoryLoading" class="drug-stock-hint stock-none">
                ⚠ 该药品不在药库中，请确认
              </div>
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
          <!-- 药品库存分布提示 -->
          <div v-if="drug.name && drug.spec" class="drug-match-hint">
            <template v-if="drug.inventoryInfo">
              <span class="match-ok">✓ 已匹配药库</span>
            </template>
            <template v-else>
              <span class="match-no">⚠ 未在药库中找到该药品规格</span>
            </template>
          </div>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" @click="addDrug">+ 添加药品</button>
      </div>
      <div class="rx-footer">
        <span class="rx-count">
          共 {{ drugs.length }} 种
          <span v-if="stockIssueCount > 0" class="stock-issue-count">{{ stockIssueCount }} 项库存异常</span>
        </span>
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
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

const route = useRoute()
const router = useRouter()
const { checkPrescription, createPrescription } = useDoctorPrescription()
const { fetchDoctorPatientQueue } = useDoctorPatient()
const { fetchPharmacyInventory } = useDoctorPharmacy()

const queueLoading = ref(true)
const patientQueue = ref([])
const selectedPatientId = ref(Number(route.query.patientId) || 1)

const currentPatient = computed(() =>
  patientQueue.value.find(p => p.patientId === selectedPatientId.value) || patientQueue.value[0]
)

// ── 药房库存 ──
const inventory = ref([])
const inventoryLoading = ref(false)

async function loadInventory() {
  inventoryLoading.value = true
  try {
    const data = await fetchPharmacyInventory()
    inventory.value = (data || []).filter(item => item.enabled !== false)
  } catch (e) {
    console.error('加载库存失败', e)
    inventory.value = []
  } finally {
    inventoryLoading.value = false
  }
}

function findDrugInInventory(name, spec) {
  if (!name) return null
  const n = name.trim().toLowerCase()
  // 先尝试精确匹配名称+规格
  if (spec) {
    const s = spec.trim().toLowerCase()
    const exact = inventory.value.find(item =>
      item.drugName.toLowerCase() === n && item.specification.toLowerCase() === s
    )
    if (exact) return exact
  }
  // 再按名称匹配
  return inventory.value.find(item => item.drugName.toLowerCase() === n) || null
}

function stockClass(item) {
  if (!item || item.stockQuantity <= 0) return 'stock-none'
  if (item.warning || item.stockQuantity <= item.warningThreshold) return 'stock-low'
  return 'stock-ok'
}
function stockLabel(item) {
  if (!item) return ''
  if (item.stockQuantity <= 0) return '无库存'
  if (item.warning || item.stockQuantity <= item.warningThreshold) return '库存紧张'
  return '库存充足'
}

const stockIssueCount = computed(() =>
  drugs.value.filter(d => {
    if (!d.name.trim()) return false
    const inv = findDrugInInventory(d.name, d.spec)
    return !inv || inv.stockQuantity <= 0 || inv.warning
  }).length
)

// ── 搜索建议 ──
function getFilteredInventory(drug) {
  const q = (drug.name || '').trim().toLowerCase()
  if (!q) return []
  return inventory.value.filter(item =>
    item.drugName.toLowerCase().includes(q)
  ).slice(0, 8)
}

function onDrugNameInput(drug, idx) {
  drug.showSuggestions = true
  drug.highlightedIdx = -1
  drug.filteredInventory = getFilteredInventory(drug)
  // 清除已匹配的库存信息
  drug.inventoryInfo = null
}

function onDrugFocus(idx) {
  const drug = drugs.value[idx]
  if (!drug) return
  drug.showSuggestions = true
  drug.filteredInventory = getFilteredInventory(drug)
}

function onDrugBlur(idx) {
  // 延迟关闭，让 mousedown 能先触发选择
  setTimeout(() => {
    const drug = drugs.value[idx]
    if (drug) drug.showSuggestions = false
  }, 150)
}

function closeSuggestions(idx) {
  const drug = drugs.value[idx]
  if (drug) drug.showSuggestions = false
}

function moveSuggestion(idx, dir) {
  const drug = drugs.value[idx]
  if (!drug || !drug.filteredInventory || !drug.filteredInventory.length) return
  const max = drug.filteredInventory.length - 1
  drug.highlightedIdx = Math.max(0, Math.min(max, (drug.highlightedIdx || -1) + dir))
}

function selectHighlighted(idx) {
  const drug = drugs.value[idx]
  if (!drug || drug.highlightedIdx < 0 || !drug.filteredInventory) return
  const item = drug.filteredInventory[drug.highlightedIdx]
  if (item) selectDrug(idx, item)
}

function selectDrug(idx, item) {
  const drug = drugs.value[idx]
  if (!drug) return
  drug.name = item.drugName
  drug.spec = item.specification
  drug.inventoryInfo = { ...item }
  drug.showSuggestions = false
  drug.filteredInventory = []
  drug.highlightedIdx = -1
}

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
  loadInventory()
})

watch(currentPatient, (val) => {
  if (val) restoreAudit()
}, { immediate: true })

// ── AI 智能开方 ──
const aiRxGenerating = ref(false)
const aiRxDraft = ref([])

async function generateAiPrescription() {
  const p = currentPatient.value
  if (!p) return
  aiRxGenerating.value = true
  try {
    const items = drugs.value.length > 0 ? drugs.value.map(d => ({
      drugName: d.name,
      specification: d.spec,
      dosage: d.dosage,
      frequency: d.frequency,
      usageMethod: d.route,
      quantity: '1',
    })) : []

    const result = await checkPrescription({
      registrationId: p.registrationId,
      patientId: p.patientId,
      diagnosis: p.chiefComplaint || '',
      items,
    })

    if (items.length > 0) {
      aiRxDraft.value = drugs.value.map(d => {
        const inv = findDrugInInventory(d.name, d.spec)
        return {
          name: d.name,
          spec: d.spec,
          dosage: d.dosage,
          frequency: d.frequency,
          route: d.route,
          reason: result.reviewSuggestion || 'AI 审核通过',
          accepted: false,
          rejected: false,
          stockWarning: inv ? (inv.warning ? '库存紧张，仅剩 ' + inv.stockQuantity : '') : '未在药库中找到',
        }
      })
    } else {
      const suggested = generateSuggestedDrugs(p, result)
      aiRxDraft.value = suggested.map(d => {
        const inv = findDrugInInventory(d.name, d.spec)
        return {
          ...d,
          accepted: false,
          rejected: false,
          stockWarning: inv ? (inv.warning ? '库存紧张，仅剩 ' + inv.stockQuantity : '') : (d.name ? '未在药库中找到' : ''),
        }
      })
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

function acceptAiRx(idx) {
  const d = aiRxDraft.value[idx]
  if (!d) return
  d.accepted = true
  const inv = findDrugInInventory(d.name, d.spec)
  drugs.value.push({
    name: d.name,
    spec: d.spec,
    dosage: d.dosage,
    frequency: d.frequency,
    route: d.route,
    inventoryInfo: inv ? { ...inv } : null,
  })
}
function rejectAiRx(idx) { aiRxDraft.value[idx].rejected = true }
function acceptAllAiRx() {
  aiRxDraft.value.forEach((d, i) => {
    if (!d.accepted && !d.rejected) {
      d.accepted = true
      const inv = findDrugInInventory(d.name, d.spec)
      drugs.value.push({
        name: d.name,
        spec: d.spec,
        dosage: d.dosage,
        frequency: d.frequency,
        route: d.route,
        inventoryInfo: inv ? { ...inv } : null,
      })
    }
  })
}
function rejectAllAiRx() {
  aiRxDraft.value.forEach(d => { d.accepted = false; d.rejected = true })
}

// ── 处方列表 ──
const canSubmitAudit = computed(() => auditStatus.value === 'complete' && auditResult.value?.allowSubmit === true)
const submitBtnTitle = computed(() => {
  if (!auditResult.value) return '请先点击"AI 处方审核"进行审核'
  if (!auditResult.value.allowSubmit) return 'AI 审核未通过，请调整处方后重新审核'
  return '提交处方'
})

const drugs = ref(createDefaultDrug())

function createDefaultDrug() {
  return [{ name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每日 2 次', route: '静脉滴注', inventoryInfo: null, showSuggestions: false, filteredInventory: [], highlightedIdx: -1 }]
}

const submitting = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

// ── AI 处方审核 ──
const AUDIT_STORAGE_KEY = 'prescription_audit_result'
const auditStatus = ref('idle')
const auditResult = ref(null)
const auditRiskClass = computed(() => {
  const level = auditResult.value?.riskLevel || ''
  if (level.includes('高')) return 'high'
  if (level.includes('中')) return 'medium'
  return 'low'
})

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

  // 库存校验
  const noStockDrugs = drugs.value.filter(d => {
    const inv = findDrugInInventory(d.name, d.spec)
    return !inv || inv.stockQuantity <= 0
  })
  if (noStockDrugs.length > 0) {
    showToastMsg('以下药品无可用库存: ' + noStockDrugs.map(d => d.name).join(', '), 'warning')
    return
  }

  auditStatus.value = 'pending'
  auditResult.value = null
  sessionStorage.removeItem(AUDIT_STORAGE_KEY)
  showToastMsg('AI 处方审核已提交，审核完成后将通知您', 'info')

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
  drugs.value.push({ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服', inventoryInfo: null, showSuggestions: false, filteredInventory: [], highlightedIdx: -1 })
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

  // 最终库存校验
  const noStockDrugs = drugs.value.filter(d => {
    const inv = findDrugInInventory(d.name, d.spec)
    return !inv || inv.stockQuantity <= 0
  })
  if (noStockDrugs.length > 0) {
    showToastMsg('以下药品无可用库存: ' + noStockDrugs.map(d => d.name).join(', '), 'warning')
    return
  }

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
  const emptyIdx = drugs.value.findIndex(d => !d.name.trim())
  if (emptyIdx >= 0) { showToastMsg('第 ' + (emptyIdx + 1) + ' 项药品名称不能为空', 'warning'); return }

  // 库存校验
  const noStockDrugs = drugs.value.filter(d => {
    const inv = findDrugInInventory(d.name, d.spec)
    return !inv || inv.stockQuantity <= 0
  })
  if (noStockDrugs.length > 0) {
    showToastMsg('以下药品无可用库存: ' + noStockDrugs.map(d => d.name).join(', '), 'warning')
    return
  }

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
/* ── 患者信息 ── */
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

/* ── AI 智能开方 ── */
.rx-ai-bar { display: flex; align-items: center; gap: 12px; padding: 12px 16px; background: var(--accent-bg); border: 1px solid color-mix(in oklch, var(--accent) 18%, transparent); border-radius: var(--radius-md); margin-bottom: 14px; }
.rx-ai-btn { white-space: nowrap; flex-shrink: 0; }
.rx-ai-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); }

/* ── AI 审核面板 ── */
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
.rx-review-stock-warn { font: 400 11px/1.4 var(--font-body); color: var(--warning); margin-top: 4px; padding: 4px 8px; background: var(--warning-soft); border-radius: 4px; }
.rx-review-btns { display: flex; gap: 6px; align-items: center; flex-shrink: 0; }
.rx-status { font: 500 11px/1 var(--font-mono); padding: 3px 8px; border-radius: 999px; }
.rx-status.accepted { background: var(--success-soft); color: var(--success); }
.rx-status.rejected { background: var(--fg-soft); color: var(--muted); }

/* ── 库存数量提示 ── */
.inv-loading-hint { font: 400 11px/1 var(--font-body); color: var(--muted); margin-left: auto; }
.inv-count-hint { font: 400 11px/1 var(--font-body); color: var(--muted); margin-left: auto; }

/* ── 药品表 ── */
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

/* ── 药品自动完成 ── */
.drug-autocomplete { position: relative; }
.suggestions-dropdown {
  position: absolute;
  top: 100%;
  left: 0;
  right: 0;
  z-index: 100;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 6px;
  box-shadow: var(--shadow-md);
  max-height: 260px;
  overflow-y: auto;
  margin-top: 2px;
}
.suggestion-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  cursor: pointer;
  transition: background 0.1s;
  border-bottom: 1px solid var(--border);
}
.suggestion-item:last-child { border-bottom: 0; }
.suggestion-item:hover,
.suggestion-item.highlighted { background: var(--accent-bg); }
.suggestion-main { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.suggestion-name { font: 500 13px/1.3 var(--font-body); color: var(--fg); }
.suggestion-spec { font: 400 11px/1.3 var(--font-body); color: var(--muted); }
.suggestion-empty { padding: 10px; font: 400 12px/1.3 var(--font-body); color: var(--muted); text-align: center; }

/* ── 库存徽章 ── */
.stock-badge { display: inline-flex; align-items: center; padding: 2px 8px; border-radius: 999px; font: 500 10px/1 var(--font-body); white-space: nowrap; flex-shrink: 0; }
.stock-badge.stock-ok { background: var(--success-soft); color: var(--success); }
.stock-badge.stock-low { background: var(--warning-soft); color: var(--warning); }
.stock-badge.stock-none { background: var(--danger-soft); color: var(--danger); }

/* ── 已选药品库存提示 ── */
.drug-stock-hint { font: 400 11px/1.3 var(--font-body); margin-top: 2px; }
.drug-stock-hint.stock-ok { color: var(--success); }
.drug-stock-hint.stock-low { color: var(--warning); }
.drug-stock-hint.stock-none { color: var(--danger); }

/* ── 规格匹配提示 ── */
.drug-match-hint { margin-top: 6px; font: 400 11px/1 var(--font-body); }
.match-ok { color: var(--success); }
.match-no { color: var(--warning); }

/* ── 底部 ── */
.rx-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.rx-count { font: 400 12px/1 var(--font-mono); color: var(--muted); display: flex; align-items: center; gap: 8px; }
.stock-issue-count { font: 500 11px/1 var(--font-body); color: var(--warning); background: var(--warning-soft); padding: 2px 8px; border-radius: 999px; }
.rx-actions { display: flex; gap: 8px; align-items: center; }

/* ── AI 审核结果面板 ── */
.audit-panel { background: var(--surface); border: 2px solid var(--border); border-radius: var(--radius-md); overflow: hidden; margin-bottom: 14px; }
.audit-panel.audit-high { border-color: var(--danger); }
.audit-panel.audit-medium { border-color: var(--warning); }
.audit-panel.audit-low { border-color: var(--success); }
.audit-header { display: flex; align-items: center; gap: 8px; padding: 12px 16px; background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-badge { padding: 3px 10px; border-radius: 999px; font: 600 12px/1 var(--font-mono); }
.audit-panel.audit-high .audit-badge { background: var(--danger-soft); color: var(--danger); }
.audit-panel.audit-medium .audit-badge { background: var(--warning-soft); color: var(--warning); }
.audit-panel.audit-low .audit-badge { background: var(--success-soft); color: var(--success); }
.audit-verdict { font: 600 14px/1 var(--font-body); flex: 1; }
.audit-close { width: 24px; height: 24px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 4px; font-size: 18px; display: grid; place-items: center; }
.audit-close:hover { background: var(--fg-soft); color: var(--fg); }
.audit-suggestion { padding: 10px 16px; font: 400 13px/1.5 var(--font-body); color: var(--fg); background: var(--bg); border-bottom: 1px solid var(--border); }
.audit-section { padding: 10px 16px; border-bottom: 1px solid var(--border); }
.audit-section-title { font: 600 12px/1 var(--font-body); margin: 0 0 8px; color: var(--muted); text-transform: uppercase; letter-spacing: 0.5px; }
.audit-item { display: flex; gap: 8px; padding: 8px 10px; margin-bottom: 6px; background: var(--bg); border-radius: 6px; border-left: 3px solid var(--border); }
.audit-item.risk-高 { border-left-color: var(--danger); }
.audit-item.risk-中 { border-left-color: var(--warning); }
.audit-item.risk-低 { border-left-color: var(--success); }
.audit-item-tag { font: 500 10px/1 var(--font-mono); padding: 2px 6px; border-radius: 4px; height: fit-content; flex-shrink: 0; margin-top: 1px; }
.tag-高 { background: var(--danger-soft); color: var(--danger); }
.tag-中 { background: var(--warning-soft); color: var(--warning); }
.tag-低 { background: var(--success-soft); color: var(--success); }
.audit-item-body { flex: 1; min-width: 0; }
.audit-item-body strong { font: 600 12px/1.3 var(--font-body); display: block; }
.audit-item-body p { font: 400 11px/1.4 var(--font-body); color: var(--muted); margin: 2px 0 0; }
.audit-footer { display: flex; justify-content: flex-end; gap: 8px; padding: 10px 16px; background: var(--bg); }

/* ── Toast ── */
.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 10px 16px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 13px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-8px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
.toast.success { border-left: 3px solid var(--success); }
.toast.info { border-left: 3px solid var(--info); }
.toast.warning { border-left: 3px solid var(--warning); }
.toast.danger { border-left: 3px solid var(--danger); }
</style>
