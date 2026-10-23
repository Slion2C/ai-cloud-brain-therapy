<template>
  <div>
    <div class="content-header fade-in">
      <div>
        <h2>AI 处方审核</h2>
        <p>药物相互作用分析及用药风险提示</p>
      </div>
      <button type="button" class="back-button" @click="returnToEncounter" aria-label="返回门诊接诊工作台"><span aria-hidden="true">←</span>返回接诊</button>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>AI 审核中...</h3>
      <p>正在分析处方药物相互作用</p>
    </div>

    <div v-else class="grid-2-1">
      <div class="review-stack">
        <div v-for="drug in reviewedDrugs" :key="drug.name" class="section-card fade-in">
          <div class="section-title">
            {{ drug.name }}
            <span class="badge" :class="'risk-' + drug.risk" style="margin-left:auto;">{{ riskLabel(drug.risk) }}</span>
          </div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">规格</span><span class="detail-value">{{ drug.spec }}</span></div>
            <div class="detail-row"><span class="detail-label">用量</span><span class="detail-value">{{ drug.dosage }}</span></div>
            <div class="detail-row"><span class="detail-label">用法</span><span class="detail-value">{{ drug.route }}</span></div>
            <div class="detail-row no-border">
              <span class="detail-label">交互风险</span>
              <span class="detail-value">
                <span v-for="(intx, i) in drug.interactions" :key="i" class="interaction-tag" :class="'intx-' + intx.level" :aria-label="'交互风险: ' + intx.level">{{ intx.text }}</span>
                <span v-if="!drug.interactions.length" class="no-interaction">无已知相互作用</span>
              </span>
            </div>
          </div>
        </div>
      </div>

      <div class="review-stack">
        <div class="section-card fade-in">
          <div class="section-title">AI 审核结论</div>
          <div class="section-body">
            <EvidenceGateBadge :summary="evidenceSummary" :claims="evidenceClaims" :model-used="modelUsed" />
            <div class="ai-verdict" :class="'verdict-' + verdict.level">
              <div class="verdict-icon" aria-hidden="true">{{ verdict.icon }}</div>
              <div class="verdict-text">
                <strong>{{ verdict.title }}</strong>
                <p>{{ verdict.desc }}</p>
              </div>
            </div>
          </div>
        </div>
        <div class="section-card fade-in">
          <div class="section-title">建议操作</div>
          <div class="section-body">
            <p class="review-hint">根据 AI 审核结果，建议：</p>
            <div class="review-actions">
              <button type="button" class="btn btn-primary action-btn" @click="confirmRx" :disabled="!allowSubmit || confirmed">{{ confirmed ? '已确认处方' : '确认处方' }}</button>
              <button type="button" class="btn btn-secondary action-btn" @click="backToEdit">返回修改</button>
              <button v-if="confirmed" type="button" class="btn btn-ghost btn-sm action-btn" @click="returnToEncounter">返回接诊</button>
              <router-link to="/dashboard" class="btn btn-ghost btn-sm action-btn">暂不处理</router-link>
            </div>
          </div>
        </div>
      </div>
    </div>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'

const route = useRoute()
const router = useRouter()
const { checkPrescription, fetchDoctorPrescriptionDetail } = useDoctorPrescription()

const loading = ref(false)
const reviewedDrugs = ref([])
const verdict = ref({ level: 'low', icon: '✓', title: '审核通过', desc: '' })
const allowSubmit = ref(false)
const confirmed = ref(false)
const evidenceSummary = ref(null)
const evidenceClaims = ref([])
const modelUsed = ref(undefined)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

function riskLabel(r) { return { high: '高风险', mid: '中风险', low: '低风险' }[r] || '' }
function verdictIcon(level) { return { high: '✗', mid: '⚠', low: '✓' }[level] || '✓' }
function mapRiskLevel(level) { return level === '高风险' ? 'high' : level === '中风险' ? 'mid' : 'low' }

onMounted(async () => {
  loading.value = true
  try {
    const patientId = Number(route.query.patientId) || 0
    const registrationId = Number(route.query.registrationId) || 0
    const prescriptionId = Number(route.query.prescriptionId) || 0

    // 1. Fetch prescription detail for drug items
    let drugItems = []
    if (prescriptionId) {
      const detail = await fetchDoctorPrescriptionDetail(prescriptionId)
      drugItems = detail.items || []
    }

    // 2. Run AI check on the prescription
    const checkPayload = {
      registrationId,
      patientId,
      diagnosis: route.query.diagnosis || '',
      items: drugItems.map(i => ({
        drugName: i.drugName,
        specification: i.specification,
        dosage: i.dosage,
        frequency: i.frequency,
        usageMethod: i.usageMethod,
        quantity: i.quantity,
      })),
    }

    const checkResult = await checkPrescription(checkPayload)
    evidenceSummary.value = checkResult.evidenceSummary || null
    evidenceClaims.value = checkResult.claims || []
    modelUsed.value = checkResult.modelUsed
    allowSubmit.value = checkResult.allowSubmit !== false

    // 3. Map drugs for display
    const riskLevel = mapRiskLevel(checkResult.riskLevel)
    reviewedDrugs.value = drugItems.map(item => ({
      name: item.drugName,
      spec: item.specification,
      dosage: [item.dosage, item.frequency].filter(Boolean).join(' '),
      route: item.usageMethod,
      risk: riskLevel,
      interactions: (checkResult.interactions || [])
        .filter(intx => !intx.drugName || intx.drugName === item.drugName)
        .map(intx => ({
          text: intx.description || intx.text || (typeof intx === 'string' ? intx : ''),
          level: intx.level || riskLevel,
        })),
    }))

    // Handle case where no prescription ID was available (show placeholder)
    if (!drugItems.length) {
      reviewedDrugs.value = [{
        name: '处方待确认',
        spec: '-',
        dosage: '-',
        route: '-',
        risk: riskLevel,
        interactions: [],
      }]
    }

    // 4. Build verdict
    verdict.value = {
      level: riskLevel,
      icon: verdictIcon(checkResult.riskLevel),
      title: checkResult.reviewResult || '审核通过',
      desc: checkResult.reviewSuggestion || '处方已通过 AI 审核。',
    }
  } catch (e) {
    console.error('处方审核失败', e)
    verdict.value = {
      level: 'high',
      icon: '✗',
      title: '审核异常',
      desc: '无法完成 AI 审核，请稍后重试或联系技术支持。',
    }
    allowSubmit.value = false
  } finally {
    loading.value = false
  }
})

function showToastMsg(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function confirmRx() {
  if (!allowSubmit.value || confirmed.value) return
  confirmed.value = true
  showToastMsg('处方已确认', 'success')
}

function backToEdit() { router.push('/prescription') }
function returnToEncounter() {
  const query = {}
  if (route.query.patientId) query.patientId = String(route.query.patientId)
  if (route.query.registrationId) query.registrationId = String(route.query.registrationId)
  router.push({ path: '/workbench', query })
}
</script>

<style scoped>
.content-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.back-button { display: inline-flex; align-items: center; gap: 6px; flex-shrink: 0; padding: 7px 11px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); color: var(--fg); font: 500 12px/1.2 var(--font-body); cursor: pointer; }
.back-button:hover { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.review-stack { display: flex; flex-direction: column; gap: 20px; }
.interaction-tag { display: inline-block; padding: 2px 8px; border-radius: 999px; font: 500 11px/1 var(--font-body); margin: 2px 4px 2px 0; }
.intx-mid { background: var(--warning-soft); color: var(--warning); }
.intx-high { background: var(--danger-soft); color: var(--danger); }
.intx-low { background: var(--info-soft); color: var(--info); }
.no-border { border-bottom: 0; }
.no-interaction { color: var(--success); }

.ai-verdict { display: flex; gap: 12px; align-items: flex-start; padding: 16px; border-radius: 8px; }
.verdict-mid { background: var(--warning-soft); }
.verdict-low { background: var(--success-soft); }
.verdict-high { background: var(--danger-soft); }
.verdict-icon { font-size: 24px; flex-shrink: 0; }
.verdict-text { flex: 1; }
.verdict-text strong { font: 600 14px/1 var(--font-body); display: block; margin-bottom: 4px; }
.verdict-text p { font: 400 13px/1.4 var(--font-body); color: var(--fg); }

.review-hint { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-bottom: 12px; }
.review-actions { display: flex; flex-direction: column; gap: 8px; }
.action-btn { justify-content: center; width: 100%; }
</style>
