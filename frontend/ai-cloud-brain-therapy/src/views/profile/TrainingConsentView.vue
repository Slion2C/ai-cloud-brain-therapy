<template>
  <section class="section">
    <div class="container portal-stack">
      <div class="page-head">
        <div>
          <h1 class="h1">教学案例使用申请</h1>
          <p class="lead">医生可能申请将已脱敏的真实病例用于登录学生端内部实训。请逐项阅读并选择授权范围。</p>
        </div>
      </div>

      <div v-if="loading" class="portal-card portal-empty" role="status">正在加载授权申请...</div>
      <div v-else-if="error" class="portal-error" role="alert">
        授权申请加载失败
        <button class="btn btn-secondary" type="button" @click="load">重试</button>
      </div>

      <template v-else>
        <div v-if="actionMessage" class="portal-success" role="status">{{ actionMessage }}</div>
        <div v-if="actionError" class="portal-error" role="alert">{{ actionError }}</div>

        <div v-if="!requests.length" class="portal-card portal-empty">
          <strong>暂无教学案例使用申请</strong>
          <p class="portal-muted">如果有新的申请，我们会通过站内通知提醒您。</p>
        </div>

        <section v-else class="consent-layout" aria-label="授权申请列表">
          <div class="request-list">
            <h2>授权申请</h2>
            <button v-for="item in requests" :key="item.id" type="button"
              class="request-card" :class="{ selected: selectedId === item.id }" @click="select(item)">
              <span class="request-card-head">
                <strong>{{ item.caseCode || '教学案例' }}</strong>
                <span class="status" :class="'status-' + item.status.toLowerCase()">{{ statusLabel(item.status) }}</span>
              </span>
              <span class="request-title">{{ item.title || '脱敏教学材料' }}</span>
              <span class="portal-muted">申请范围：{{ scopeSummary(item.scopes) }}</span>
              <span class="portal-muted">申请时间：{{ formatDate(item.requestedAt) }}</span>
            </button>
          </div>

          <article v-if="detail" class="portal-card consent-detail" aria-labelledby="consent-detail-title">
            <div class="card-heading">
              <div>
                <h2 id="consent-detail-title">{{ detail.title || '脱敏教学材料' }}</h2>
                <p class="portal-muted">{{ detail.caseCode || '教学案例' }} · 内容版本 {{ detail.caseRevision }} · 条款 {{ detail.termsVersion }}</p>
              </div>
              <span class="status" :class="'status-' + detail.status.toLowerCase()">{{ statusLabel(detail.status) }}</span>
            </div>

            <div class="preview">
              <h3>脱敏预览</h3>
              <p>{{ detail.previewText }}</p>
              <p v-if="detail.mediaCount" class="portal-muted">预览中包含 {{ detail.mediaCount }} 项派生影像或检验媒体；原始附件不会提供给授权页面。</p>
            </div>

            <div class="terms-box">
              <h3>授权条款</h3>
              <p>{{ detail.termsText || '仅用于登录学生端内部教学实训，不用于互联网公开展示。未选择的授权范围不会被系统使用。' }}</p>
              <p>{{ detail.withdrawalText || '您可以在授权仍有效时随时撤回；撤回后案例将停止用于新的学生作答，并清理教学派生数据。' }}</p>
            </div>

            <dl class="meta">
              <div><dt>申请时间</dt><dd>{{ formatDate(detail.requestedAt) }}</dd></div>
              <div><dt>有效期至</dt><dd>{{ formatDate(detail.expiresAt) }}</dd></div>
              <div><dt>用途</dt><dd>登录学生端内部教学实训</dd></div>
            </dl>

            <fieldset v-if="detail.status === 'PENDING'" class="scope-list" :disabled="busy">
              <legend>我同意使用以下范围</legend>
              <label v-for="scope in scopeOptions" :key="scope.value">
                <input v-model="selectedScopes" type="checkbox" :value="scope.value" />
                <span><strong>{{ scope.label }}</strong><small>{{ scope.description }}</small></span>
              </label>
              <p class="portal-muted">文字是发布该案例所需的基础范围；影像和 AI 教学处理可以分别选择。未选择的范围不会被系统用于学生案例，影像授权只适用于脱敏后的派生副本。</p>
            </fieldset>

            <p v-if="detail.status === 'DECLINED'" class="notice">您已拒绝此版本申请。如需再次申请，医生需要先创建新的病例版本。</p>
            <p v-else-if="detail.status === 'EXPIRED'" class="notice">此申请已超过 7 天有效期，不能再处理。</p>
            <p v-else-if="detail.status === 'SUPERSEDED'" class="notice">病例内容已变化，此申请已失效。</p>
            <p v-else-if="detail.status === 'WITHDRAWN'" class="notice">您已撤回此授权，案例将停止用于学生实训。</p>

            <div class="form-actions">
              <template v-if="detail.status === 'PENDING'">
                <button class="btn btn-secondary" type="button" :disabled="busy" @click="decide('DECLINE')">拒绝</button>
                <button class="btn btn-primary" type="button" :disabled="busy || !canConsent" @click="decide('CONSENT')">{{ busy ? '提交中...' : '同意所选范围' }}</button>
              </template>
              <button v-else-if="detail.status === 'CONSENTED'" class="btn btn-secondary" type="button" :disabled="busy" @click="withdraw">撤回授权</button>
            </div>
          </article>
          <div v-else class="portal-card portal-empty">请选择一项授权申请查看详情。</div>
        </section>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { decideTrainingConsent, fetchTrainingConsentDetail, fetchTrainingConsents, withdrawTrainingConsent } from '@/api/client'
import type { TrainingConsentDetail, TrainingConsentScope, TrainingConsentStatus, TrainingConsentSummary } from '@/types'

const scopeOptions: { value: TrainingConsentScope; label: string; description: string }[] = [
  { value: 'TEXT', label: '文字材料', description: '允许将脱敏后的病史、题面和文字答案用于内部教学。' },
  { value: 'MEDIA', label: '影像或检验媒体', description: '允许使用脱敏后的派生影像或检验媒体，不包含原始附件位置。' },
  { value: 'AI_PROCESSING', label: 'AI 教学处理', description: '允许系统使用脱敏材料进行教学内容整理和辅助生成。' },
]
const requests = ref<TrainingConsentSummary[]>([])
const detail = ref<TrainingConsentDetail | null>(null)
const selectedId = ref<number | null>(null)
const selectedScopes = ref<TrainingConsentScope[]>([])
const loading = ref(false)
const busy = ref(false)
const error = ref(false)
const actionError = ref('')
const actionMessage = ref('')

const canConsent = computed(() => selectedScopes.value.includes('TEXT'))

function statusLabel(status: TrainingConsentStatus) {
  return ({ PENDING: '待确认', CONSENTED: '已同意', DECLINED: '已拒绝', EXPIRED: '已过期', WITHDRAWN: '已撤回', SUPERSEDED: '需重新授权' } as Record<TrainingConsentStatus, string>)[status]
}
function scopeSummary(scopes: TrainingConsentScope[]) {
  return scopes.map(x => scopeOptions.find(option => option.value === x)?.label || x).join('、')
}
function formatDate(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) : '—'
}
async function load() {
  loading.value = true
  error.value = false
  actionError.value = ''
  try {
    requests.value = await fetchTrainingConsents()
    if (selectedId.value) {
      const current = requests.value.find(x => x.id === selectedId.value)
      if (current) await select(current)
      else { selectedId.value = null; detail.value = null }
    } else if (requests.value.length) {
      await select(requests.value[0])
    }
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}
async function select(item: TrainingConsentSummary) {
  selectedId.value = item.id
  actionError.value = ''
  try {
    detail.value = await fetchTrainingConsentDetail(item.id)
    const requested = detail.value.scopes || detail.value.requestedScopes || []
    selectedScopes.value = detail.value.status === 'PENDING'
      ? [...requested]
      : [...(detail.value.grantedScopes || [])]
  } catch (cause: any) {
    detail.value = null
    actionError.value = cause?.message || '授权详情加载失败，请稍后重试。'
  }
}
async function decide(decision: 'CONSENT' | 'DECLINE') {
  if (!detail.value) return
  busy.value = true
  actionError.value = ''
  actionMessage.value = ''
  try {
    const updated = await decideTrainingConsent(detail.value.id, decision, decision === 'CONSENT' ? selectedScopes.value : [])
    requests.value = requests.value.map(item => item.id === updated.id ? updated : item)
    detail.value = await fetchTrainingConsentDetail(updated.id)
    selectedScopes.value = [...(detail.value.grantedScopes || [])]
    actionMessage.value = decision === 'CONSENT' ? '授权已保存。' : '已拒绝此版本申请。'
  } catch (cause: any) {
    actionError.value = cause?.message || '提交失败，请稍后重试。'
  } finally {
    busy.value = false
  }
}
async function withdraw() {
  if (!detail.value) return
  busy.value = true
  actionError.value = ''
  actionMessage.value = ''
  try {
    const updated = await withdrawTrainingConsent(detail.value.id)
    requests.value = requests.value.map(item => item.id === updated.id ? updated : item)
    detail.value = await fetchTrainingConsentDetail(updated.id)
    actionMessage.value = '授权已撤回，案例将停止用于学生实训。'
  } catch (cause: any) {
    actionError.value = cause?.message || '撤回失败，请稍后重试。'
  } finally {
    busy.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.consent-layout { display: grid; grid-template-columns: minmax(230px, .78fr) minmax(0, 1.5fr); gap: 18px; align-items: start; }
.request-list { display: grid; gap: 9px; }
.request-list h2 { margin: 0 0 2px; font-size: 18px; }
.request-card { display: grid; gap: 6px; width: 100%; padding: 13px 14px; border: 1px solid var(--line); border-radius: 10px; background: var(--surface); color: var(--fg); text-align: left; cursor: pointer; }
.request-card:hover, .request-card.selected { border-color: var(--accent); box-shadow: 0 0 0 3px color-mix(in srgb, var(--accent) 12%, transparent); }
.request-card:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.request-card-head { display: flex; justify-content: space-between; gap: 8px; align-items: center; }
.request-title { font-weight: 600; }
.status { display: inline-flex; width: fit-content; border-radius: 999px; padding: 3px 8px; font-size: 12px; white-space: nowrap; }
.status-pending { background: #fff5db; color: #956500; }
.status-consented { background: #e9f8ee; color: #21663c; }
.status-declined, .status-expired, .status-withdrawn, .status-superseded { background: #fcebea; color: #9f332f; }
.consent-detail { display: grid; gap: 18px; }
.card-heading { display: flex; justify-content: space-between; align-items: flex-start; gap: 15px; }
.card-heading h2 { margin: 0 0 4px; font-size: 20px; }
.preview { border: 1px solid var(--line); border-radius: 9px; padding: 14px; background: var(--surface-subtle, #f8faf8); }
.preview h3 { margin: 0 0 6px; font-size: 15px; }
.preview p { margin: 5px 0; line-height: 1.6; }
.terms-box { border: 1px solid var(--line); border-radius: 9px; padding: 14px; background: var(--surface-subtle, #f8faf8); }
.terms-box h3 { margin: 0 0 6px; font-size: 15px; }
.terms-box p { margin: 5px 0; line-height: 1.6; }
.meta { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; margin: 0; }
.meta div { padding: 10px; border-radius: 8px; background: var(--surface-subtle, #f8faf8); }
.meta dt { color: var(--muted); font-size: 12px; }
.meta dd { margin: 4px 0 0; font-size: 13px; }
.scope-list { display: grid; gap: 10px; border: 1px solid var(--line); border-radius: 9px; padding: 13px; }
.scope-list legend { padding: 0 5px; font-weight: 700; }
.scope-list label { display: flex; gap: 9px; align-items: flex-start; cursor: pointer; }
.scope-list input { margin-top: 3px; }
.scope-list label span { display: grid; gap: 3px; }
.scope-list small { color: var(--muted); font-weight: 400; line-height: 1.45; }
.notice { margin: 0; padding: 10px 12px; border-radius: 8px; background: #fff6e8; color: #805d18; line-height: 1.55; }
.form-actions { display: flex; justify-content: flex-end; gap: 10px; }
@media (max-width: 760px) {
  .consent-layout { grid-template-columns: 1fr; }
  .meta { grid-template-columns: 1fr; }
}
</style>

