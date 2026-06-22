<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 处方审核</h2>
      <p>药物相互作用分析、过敏风险和用药建议</p>
    </div>

    <div v-if="!draft || !review || error" class="state-box">
      <h3>暂无待确认处方</h3>
      <p>{{ error || '请先在处方开具页完成 AI 审核。' }}</p>
      <router-link :to="backToPrescription" class="btn btn-primary">返回处方开具</router-link>
    </div>

    <template v-else>
      <div class="grid-2-1">
        <div class="review-stack">
          <div v-for="drug in draftItems" :key="drug.drugName + drug.specification" class="section-card fade-in">
            <div class="section-title">
              {{ drug.drugName }}
              <span class="badge badge-info" style="margin-left:auto;">{{ drug.specification }}</span>
            </div>
            <div class="section-body">
              <div class="detail-row"><span class="detail-label">用量</span><span class="detail-value">{{ drug.dosage }}</span></div>
              <div class="detail-row"><span class="detail-label">频次</span><span class="detail-value">{{ drug.frequency }}</span></div>
              <div class="detail-row"><span class="detail-label">用法</span><span class="detail-value">{{ drug.usageMethod }}</span></div>
              <div class="detail-row"><span class="detail-label">数量</span><span class="detail-value">{{ drug.quantity }}</span></div>
              <div class="detail-row no-border"><span class="detail-label">注意事项</span><span class="detail-value">{{ drug.notes || '-' }}</span></div>
            </div>
          </div>
        </div>

        <div class="review-stack">
          <div class="section-card fade-in">
            <div class="section-title">AI 审核结论</div>
            <div class="section-body">
              <div class="ai-verdict" :class="verdictClass">
                <div class="verdict-icon" aria-hidden="true">{{ verdictIcon }}</div>
                <div class="verdict-text">
                  <strong>{{ review.riskLevel }} · {{ review.reviewResult }}</strong>
                  <p>{{ review.reviewSuggestion }}</p>
                  <p class="source-line">{{ review.mockUsed ? 'Mock / 规则审核' : 'AI 模型审核' }}</p>
                </div>
              </div>
            </div>
          </div>

          <div class="section-card fade-in">
            <div class="section-title">相互作用与风险提示</div>
            <div class="section-body">
              <div v-if="review.interactions?.length" class="interaction-list">
                <div v-for="(item, index) in review.interactions" :key="index" class="interaction-tag" :class="`intx-${item.level}`">
                  {{ item.text }}
                </div>
              </div>
              <div v-else class="empty-hint">未发现明确药物相互作用或过敏风险。</div>
            </div>
          </div>

          <div class="section-card fade-in">
            <div class="section-title">建议操作</div>
            <div class="section-body">
              <p class="review-hint">
                {{ review.allowSubmit ? '当前审核结果允许医生确认提交。' : '当前为高风险处方，建议返回修改后重新审核。' }}
              </p>
              <div v-if="submitError" class="alert alert-danger mb-md">{{ submitError }}</div>
              <div class="review-actions">
                <button type="button" class="btn btn-primary action-btn" :disabled="!review.allowSubmit || submitting" @click="confirmRx">
                  <span v-if="submitting" class="spinner spinner-sm"></span>
                  {{ submitting ? '提交中...' : '确认处方' }}
                </button>
                <router-link :to="backToPrescription" class="btn btn-secondary action-btn">返回修改</router-link>
                <router-link to="/dashboard" class="btn btn-ghost btn-sm action-btn">暂不处理</router-link>
              </div>
            </div>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'
const { createPrescription } = useDoctorPrescription()

const route = useRoute()
const router = useRouter()

const draft = ref(null)
const review = ref(null)
const error = ref('')
const submitError = ref('')
const submitting = ref(false)
const draftItems = computed(() => Array.isArray(draft.value?.items) ? draft.value.items : [])

const backToPrescription = computed(() => {
  const registrationId = route.query.registrationId || draft.value?.registrationId || ''
  const patientId = route.query.patientId || draft.value?.patientId || ''
  return `/prescription?registrationId=${registrationId}&patientId=${patientId}`
})

const verdictClass = computed(() => {
  if (review.value?.riskLevel?.includes('高')) return 'verdict-high'
  if (review.value?.riskLevel?.includes('中')) return 'verdict-mid'
  return 'verdict-low'
})

const verdictIcon = computed(() => {
  if (review.value?.riskLevel?.includes('高')) return '!'
  if (review.value?.riskLevel?.includes('中')) return '!'
  return '✓'
})

onMounted(() => {
  try {
    draft.value = JSON.parse(sessionStorage.getItem('pendingPrescriptionDraft') || 'null')
    review.value = JSON.parse(sessionStorage.getItem('pendingPrescriptionReview') || 'null')
    if (!draft.value || !review.value || !draftItems.value.length) {
      error.value = '请先在处方开具页完成 AI 审核。'
    }
  } catch {
    error.value = '处方审核缓存读取失败，请返回重新审核。'
  }
})

async function confirmRx() {
  if (!draft.value || !review.value || !draftItems.value.length) {
    submitError.value = '请先在处方开具页完成 AI 审核。'
    return
  }
  submitError.value = ''
  submitting.value = true
  try {
    const response = await createPrescription({
      ...draft.value,
      riskLevel: review.value.riskLevel,
      reviewResult: review.value.reviewResult,
      reviewSuggestion: review.value.reviewSuggestion,
      allowSubmit: review.value.allowSubmit,
      modelUsed: review.value.modelUsed,
      mockUsed: review.value.mockUsed,
    })
    sessionStorage.removeItem('pendingPrescriptionDraft')
    sessionStorage.removeItem('pendingPrescriptionReview')
    router.push(`/patient-detail?registrationId=${draft.value.registrationId}&prescriptionId=${response.prescriptionId}&refresh=${Date.now()}`)
  } catch (err) {
    submitError.value = err.message || '处方提交失败'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.review-stack { display: flex; flex-direction: column; gap: 20px; }
.no-border { border-bottom: 0; }
.badge-info { background: #e6f4ff; color: #0958d9; }
.ai-verdict { display: flex; gap: 12px; align-items: flex-start; padding: 16px; border-radius: 8px; }
.verdict-mid { background: var(--warning-soft); }
.verdict-low { background: var(--success-soft); }
.verdict-high { background: var(--danger-soft); }
.verdict-icon { width: 28px; height: 28px; border-radius: 50%; display: grid; place-items: center; background: var(--surface); font-weight: 700; flex-shrink: 0; }
.verdict-text { flex: 1; }
.verdict-text strong { font: 600 14px/1 var(--font-body); display: block; margin-bottom: 4px; }
.verdict-text p { font: 400 13px/1.5 var(--font-body); color: var(--fg); }
.source-line { color: var(--muted) !important; margin-top: 6px; }
.interaction-list { display: flex; flex-direction: column; gap: 8px; }
.interaction-tag { padding: 8px 10px; border-radius: 8px; font: 500 12px/1.5 var(--font-body); }
.intx-mid { background: var(--warning-soft); color: var(--warning); }
.intx-high { background: var(--danger-soft); color: var(--danger); }
.intx-low { background: var(--info-soft); color: var(--info); }
.review-hint { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-bottom: 12px; }
.review-actions { display: flex; flex-direction: column; gap: 8px; }
.action-btn { justify-content: center; width: 100%; }
.mb-md { margin-bottom: 16px; }
</style>
