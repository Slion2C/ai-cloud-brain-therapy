<template>
  <section class="panel review-panel" aria-labelledby="review-title">
    <header class="panel-head">
      <h3 id="review-title" tabindex="-1">题库医学审核</h3>
      <button type="button" :disabled="loading" @click="load">刷新</button>
    </header>
    <p class="small legend">发布状态和医学审核状态是两个独立状态。已发布只表示案例已进入学生可见流程；“未审核”表示还没有其他临床教师完成医学审核。授权脱敏病例要由另一位临床教师在右侧「逐题审核」选择「通过」并点「签名提交」；出题人不能审核自己的病例。服务器已脱敏的采集病例不再单独要求患者授权。审核通过后内容有改动会标为“待复审”。</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <div class="review-layout">
      <section class="topic-pane" aria-labelledby="topic-review-title">
        <h4 id="topic-review-title" class="sub">专题审核</h4>
        <template v-if="coverage">
          <div class="stats">
            <div><span>已发布</span><strong>{{ coverage.published }}</strong></div>
            <div><span>审核通过</span><strong>{{ coverage.approved }}</strong></div>
          </div>
          <p class="small">已发布 {{ coverage.published }} 题，审核通过且未改动 {{ coverage.approved }} 题。此表只统计题量，不代表已对照考纲，考纲映射需教研组确认。</p>
          <table v-if="coverage.rows.length">
            <thead><tr><th scope="col">方向</th><th scope="col">专题</th><th scope="col">已发布</th><th scope="col">审核通过</th></tr></thead>
            <tbody>
              <tr v-for="r in coverage.rows" :key="r.track + r.topic">
                <td>{{ trackLabel(r.track) }}</td><td>{{ r.topicLabel }}</td><td>{{ r.published }}</td>
                <td :class="{ warn: r.approved < r.published }">{{ r.approved }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="small">还没有已发布题目。</p>
          <p v-for="g in coverage.gaps" :key="g.track" class="gap" role="note">{{ g.trackLabel }}没有已发布题目的专题：{{ g.topics.join('、') }}</p>
        </template>
        <p v-else class="small">{{ loading ? '正在读取专题覆盖…' : '专题覆盖尚未加载。' }}</p>
      </section>

      <section class="case-pane" aria-labelledby="case-review-title">
        <div class="pane-head">
          <h4 id="case-review-title" class="sub">逐题审核</h4>
          <label class="inline-select">筛选
            <select v-model="filter" @change="reviewPage = 0">
              <option value="PENDING">待审核（未审 / 待复审 / 需修改）</option>
              <option value="ALL">全部</option>
            </select>
          </label>
        </div>
        <article v-if="focused" :id="`review-case-${focused.caseId}`" class="review-focus" tabindex="-1">
          <p class="focus-label">正在审核 {{ focused.caseCode }}</p>
          <p v-if="owns(focused)" class="small">这是你出的题，不能自己签名。其他临床教师会收到审核消息，任何一位都可以签。</p>
          <p v-else class="small">请选择「通过」并签名提交。被点名的老师优先处理，其他临床教师也可以签。</p>
          <div class="head">
            <span class="code">{{ focused.caseCode }}</span> <strong>{{ focused.title }}</strong>
            <span class="small"> · {{ trackLabel(focused.track) }} / {{ focused.topicLabel || '未选专题' }}</span>
            <span class="status-pair" :aria-label="`发布状态：${CASE_STATUS[focused.caseStatus]}；医学审核：${STATUS_LABEL[focused.status]}`">
              <span class="status-chip publish">发布状态：{{ CASE_STATUS[focused.caseStatus] }}</span>
              <span class="status-chip" :class="focused.status">医学审核：{{ STATUS_LABEL[focused.status] }}</span>
            </span>
          </div>
          <button type="button" class="details-button" @click="viewCase(focused.caseId)">查看案例详情</button>
          <form v-if="!owns(focused)" class="inline" @submit.prevent="submit(focused)">
            <fieldset>
              <legend class="sr-only">{{ focused.caseCode }} 审核结论</legend>
              <label><input v-model="draft(focused.caseId).verdict" type="radio" value="APPROVED" /> 通过</label>
              <label><input v-model="draft(focused.caseId).verdict" type="radio" value="CHANGES_REQUESTED" /> 需修改</label>
            </fieldset>
            <label class="note">审核意见<span v-if="draft(focused.caseId).verdict === 'CHANGES_REQUESTED'">（必填）</span>
              <input v-model="draft(focused.caseId).note" maxlength="1000" placeholder="医学准确性、答案依据、表述等" />
            </label>
            <button type="submit" class="primary" :disabled="busy || !canSubmit(focused.caseId)">签名提交</button>
          </form>
          <button type="button" class="details-button" @click="clearFocus">返回全部待审核</button>
        </article>
        <p v-else-if="focusId != null && !loading" class="error" role="alert">没有找到 {{ focusCode || '该病例' }} 的审核条目，请点刷新后再试。</p>
        <p v-if="!shown.length" class="small">{{ loading ? '加载中…' : '没有符合条件的题目。' }}</p>
        <ul class="reviews">
          <li v-for="c in visibleReviews" :key="c.caseId">
            <div class="head">
              <span class="code">{{ c.caseCode }}</span> <strong>{{ c.title }}</strong>
              <span class="small"> · {{ trackLabel(c.track) }} / {{ c.topicLabel || '未选专题' }}</span>
              <span class="status-pair" :aria-label="`发布状态：${CASE_STATUS[c.caseStatus]}；医学审核：${STATUS_LABEL[c.status]}`">
                <span class="status-chip publish">发布状态：{{ CASE_STATUS[c.caseStatus] }}</span>
                <span class="status-chip" :class="c.status">医学审核：{{ STATUS_LABEL[c.status] }}</span>
              </span>
            </div>
            <button type="button" class="details-button" @click="viewCase(c.caseId)">查看案例详情</button>
            <p v-if="c.latest" class="small">
              最近：{{ c.latest.reviewerName }}<template v-if="c.latest.reviewerTitle">（{{ c.latest.reviewerTitle }}）</template>
              {{ VERDICT_LABEL[c.latest.verdict] }} · {{ fmt(c.latest.createdAt) }}<template v-if="c.latest.note">：{{ c.latest.note }}</template>
            </p>
            <p v-if="owns(c)" class="small">这是你出的题，不能自己签名。</p>
            <form v-else class="inline" @submit.prevent="submit(c)">
              <fieldset>
                <legend class="sr-only">{{ c.caseCode }} 审核结论</legend>
                <label><input v-model="draft(c.caseId).verdict" type="radio" value="APPROVED" /> 通过</label>
                <label><input v-model="draft(c.caseId).verdict" type="radio" value="CHANGES_REQUESTED" /> 需修改</label>
              </fieldset>
              <label class="note">审核意见<span v-if="draft(c.caseId).verdict === 'CHANGES_REQUESTED'">（必填）</span>
                <input v-model="draft(c.caseId).note" maxlength="1000" placeholder="医学准确性、答案依据、表述等" />
              </label>
              <button type="submit" class="primary" :disabled="busy || !canSubmit(c.caseId)">签名提交</button>
            </form>
          </li>
        </ul>
        <nav v-if="reviewPageCount > 1" class="pagination" aria-label="审核病例分页">
          <button type="button" :disabled="reviewPage === 0" @click="reviewPage--">上一页</button>
          <span>第 {{ reviewPage + 1 }} / {{ reviewPageCount }} 页</span>
          <button type="button" :disabled="reviewPage >= reviewPageCount - 1" @click="reviewPage++">下一页</button>
        </nav>
      </section>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { getDoctorInfo } from '@/api/client'
import { fetchReviewCoverage, listCaseReviews, submitCaseReview } from '@/composables/useTraining'
import { TRAINING_TRACK_LABEL } from '@/types/training'
import type { TrainingCaseReview, TrainingCaseStatus, TrainingCoverage, TrainingReviewStatus, TrainingReviewVerdict, TrainingTrack } from '@/types/training'

const STATUS_LABEL: Record<TrainingReviewStatus, string> = { UNREVIEWED: '未审核', APPROVED: '已通过', CHANGES_REQUESTED: '需修改', STALE: '待复审' }
const VERDICT_LABEL: Record<TrainingReviewVerdict, string> = { APPROVED: '通过', CHANGES_REQUESTED: '要求修改' }
const CASE_STATUS: Record<TrainingCaseStatus, string> = { DRAFT: '草稿', PUBLISHED: '已发布', RETIRED: '已下线' }

const items = ref<TrainingCaseReview[]>([]), coverage = ref<TrainingCoverage | null>(null)
const loading = ref(false), busy = ref(false), error = ref('')
const filter = ref<'PENDING' | 'ALL'>(readFilter())
const drafts = reactive<Record<number, { verdict: TrainingReviewVerdict | ''; note: string }>>(readDrafts())
const reviewPage = ref(readPage()), reviewPageSize = 5
const focusId = ref<number | null>(null)
const focusCode = ref('')

function readFilter(): 'PENDING' | 'ALL' {
  try { return sessionStorage.getItem('training-review-filter') === 'ALL' ? 'ALL' : 'PENDING' } catch { return 'PENDING' }
}
function readPage() {
  try { const n = Number(sessionStorage.getItem('training-review-page')); return Number.isInteger(n) && n >= 0 ? n : 0 } catch { return 0 }
}
function readDrafts() {
  try {
    const raw = sessionStorage.getItem('training-review-drafts')
    return raw ? JSON.parse(raw) as Record<number, { verdict: TrainingReviewVerdict | ''; note: string }> : {}
  } catch { return {} }
}

const shown = computed(() => filter.value === 'ALL' ? items.value : items.value.filter(c => c.status !== 'APPROVED'))
const focused = computed(() => focusId.value == null ? null : items.value.find(c => c.caseId === focusId.value) || null)
const listed = computed(() => shown.value.filter(c => c.caseId !== focused.value?.caseId))
const reviewPageCount = computed(() => Math.max(1, Math.ceil(listed.value.length / reviewPageSize)))
const visibleReviews = computed(() => listed.value.slice(reviewPage.value * reviewPageSize, (reviewPage.value + 1) * reviewPageSize))
const trackLabel = (t: string | null) => (t && TRAINING_TRACK_LABEL[t as TrainingTrack]) || t || '未选方向'
const fmt = (v: string) => v ? v.replace('T', ' ').slice(0, 16) : '—'
function draft(id: number) { return drafts[id] ??= { verdict: '', note: '' } }
function canSubmit(id: number) {
  const d = draft(id)
  return d.verdict === 'APPROVED' || (d.verdict === 'CHANGES_REQUESTED' && !!d.note.trim())
}

const myId = computed(() => getDoctorInfo()?.id ?? null)
function owns(c: TrainingCaseReview) {
  return myId.value != null && c.createdBy === myId.value
}

function clearFocus() {
  focusId.value = null
  focusCode.value = ''
}

function onReviewFocus(event: Event) {
  const detail = (event as CustomEvent<{ caseId?: number; caseCode?: string }>).detail
  const caseId = Number(detail?.caseId)
  if (!Number.isInteger(caseId)) return
  focusId.value = caseId
  focusCode.value = detail?.caseCode || ''
  if (!loading.value) void revealFocus()
}

async function revealFocus() {
  const caseId = focusId.value
  if (caseId == null) return
  const row = items.value.find(c => c.caseId === caseId)
  if (!row) return
  error.value = ''
  if (row.status === 'APPROVED' && filter.value !== 'ALL') filter.value = 'ALL'
  await nextTick()
  const card = document.getElementById(`review-case-${caseId}`)
  if (!card) return
  const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
  card.scrollIntoView?.({ behavior: reduce ? 'auto' : 'smooth', block: 'start' })
  card.focus({ preventScroll: true })
}

function viewCase(caseId: number) {
  // Let the parent paginate and persist the expanded state. The local lookup
  // below keeps the button useful when this component is mounted by itself.
  window.dispatchEvent(new CustomEvent('training-case-focus', { detail: { caseId } }))
  const card = document.getElementById(`training-case-${caseId}`)
  if (!card) {
    return
  }
  error.value = ''
  card.querySelector('details.case-details')?.setAttribute('open', '')
  card.scrollIntoView?.({
    behavior: window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
    block: 'start',
  })
  // The case card is tabindex="-1", so keyboard and screen-reader users can
  // continue from the exact case after the list button moves the viewport.
  ;(card as HTMLElement).focus({ preventScroll: true })
}

watch(() => shown.value.length, () => {
  reviewPage.value = Math.min(reviewPage.value, reviewPageCount.value - 1)
})
watch([filter, reviewPage, drafts], () => {
  try {
    sessionStorage.setItem('training-review-filter', filter.value)
    sessionStorage.setItem('training-review-page', String(reviewPage.value))
    sessionStorage.setItem('training-review-drafts', JSON.stringify(drafts))
  } catch { /* private mode */ }
}, { deep: true })

async function load() {
  loading.value = true; error.value = ''
  try {
    [items.value, coverage.value] = await Promise.all([listCaseReviews(), fetchReviewCoverage()])
  } catch (e) { error.value = e instanceof Error ? e.message : '加载审核信息失败' } finally { loading.value = false }
  if (focusId.value != null) await revealFocus()
}
async function submit(c: TrainingCaseReview) {
  const d = draft(c.caseId)
  if (!d.verdict) return
  busy.value = true; error.value = ''
  try {
    const updated = await submitCaseReview(c.caseId, d.verdict, d.note.trim())
    items.value = items.value.map(x => x.caseId === updated.caseId ? updated : x)
    delete drafts[c.caseId]
    coverage.value = await fetchReviewCoverage()
  } catch (e) {
    const message = e instanceof Error ? e.message : '提交审核失败'
    if (message.includes('真实采集病例须先完成人工隐私')) {
      error.value = '该真实病例还不能审核：请先在案例卡片中完成隐私核对。已在服务器脱敏的采集病例不需要单独的患者授权。'
    } else if (message.includes('不能审核自己出的题')) {
      error.value = '当前账号是该案例的创建者，不能自审；请换一名临床教师账号提交审核。'
    } else if (message.includes('患者授权')) {
      error.value = '该病例还没有完成患者授权，授权完成后才能提交医学审核。'
    } else {
      error.value = message
    }
  } finally { busy.value = false }
}

onMounted(() => {
  window.addEventListener('training-review-focus', onReviewFocus)
  void load()
})
onBeforeUnmount(() => window.removeEventListener('training-review-focus', onReviewFocus))
</script>

<style scoped>
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; }
.review-panel { border-color: var(--accent); }
#review-title { scroll-margin-top: 80px; }
#review-title:focus { outline: 2px solid var(--accent); outline-offset: 3px; }
.panel h3 { margin: 0 0 10px; font-size: 16px; }
.panel-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.legend { margin-bottom: 12px; line-height: 1.6; }
.review-layout { display: grid; grid-template-columns: minmax(260px, 340px) minmax(0, 1fr); gap: 16px; align-items: start; }
.topic-pane, .case-pane { min-width: 0; padding: 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface-muted, #f7faf8); }
.topic-pane .sub, .case-pane .sub { margin-top: 0; }
.pane-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.stats { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-bottom: 8px; }
.stats div { padding: 8px 10px; border-radius: var(--radius-sm); background: var(--surface); border: 1px solid var(--border); }
.stats span { display: block; font-size: 12px; color: var(--muted); }
.stats strong { font-size: 22px; line-height: 1.2; }
.reviews li, .review-focus { border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); padding: 12px; margin-top: 10px; }
.review-focus { border: 2px solid var(--accent); scroll-margin-top: 80px; }
.focus-label { margin: 0 0 4px; font-weight: 700; }
@media (max-width: 860px) { .review-layout { grid-template-columns: 1fr; } }
.sub { margin: 14px 0 6px; font-size: 14px; }
.small { font-size: 12px; color: var(--muted); margin: 4px 0; }
.error { color: var(--danger); margin: 0; }
.gap { margin: 8px 0 0; padding: 6px 10px; border-radius: var(--radius-sm); background: var(--warning-soft); font-size: 13px; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--border); }
td.warn { color: var(--danger); font-weight: 600; }
.reviews { list-style: none; padding: 0; margin: 0; display: flex; flex-direction: column; }
.head { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.code { font-family: var(--font-mono); font-size: 12px; color: var(--muted); }
.status-pair { margin-left: auto; display: inline-flex; flex-wrap: wrap; gap: 4px; justify-content: flex-end; }
.status-chip { font-size: 12px; padding: 2px 8px; border-radius: 10px; border: 1px solid var(--border); white-space: nowrap; }
.status-chip.publish { border-color: var(--accent); color: var(--accent); }
.status-chip.APPROVED { border-color: var(--success, #2e7d32); color: var(--success, #2e7d32); }
.status-chip.STALE, .status-chip.CHANGES_REQUESTED { border-color: var(--danger); color: var(--danger); }
.details-button { margin-top: 7px; min-height: 30px; height: auto; padding: 4px 10px; font-size: 13px; }
.pagination { display: flex; align-items: center; justify-content: center; gap: 10px; margin-top: 12px; }
.pagination span { min-width: 90px; text-align: center; font-size: 12px; color: var(--muted); }
.inline { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; margin-top: 6px; }
fieldset { border: 0; padding: 0; margin: 0; display: flex; gap: 10px; align-items: center; }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
fieldset label, .inline-select { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); }
.note { flex: 1 1 280px; }
input, select { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 14px; background: var(--surface); color: var(--fg); }
input[type=radio] { height: auto; }
button { box-sizing: border-box; height: auto; min-height: 34px; max-width: 100%; padding: 6px 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; line-height: 1.35; white-space: normal; text-align: center; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, input:focus-visible, select:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
