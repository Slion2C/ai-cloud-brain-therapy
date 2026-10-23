<template>
  <section class="panel" aria-labelledby="review-title">
    <header class="panel-head">
      <h3 id="review-title">题库医学审核</h3>
      <button type="button" :disabled="loading" @click="load">刷新</button>
    </header>
    <p class="small">发布状态和医学审核状态是两个独立状态。已发布只表示案例已进入学生可见流程；“未审核”表示还没有其他临床教师完成医学审核。真实采集病例仍需按人工隐私核对 → 影像媒体复核 → 患者授权 → 其他临床教师签名的顺序完成，审核通过后内容有改动会标为“待复审”。</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <template v-if="coverage">
      <h4 class="sub">专题覆盖（已发布）</h4>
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
      <p v-for="g in coverage.gaps" :key="g.track" class="gap" role="note">{{ g.trackLabel }}没有已发布题目的专题：{{ g.topics.join('、') }}</p>
    </template>

    <h4 class="sub">逐题审核</h4>
    <label class="inline-select">筛选
      <select v-model="filter" @change="reviewPage = 0">
        <option value="PENDING">待审核（未审 / 待复审 / 需修改）</option>
        <option value="ALL">全部</option>
      </select>
    </label>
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
        <form class="inline" @submit.prevent="submit(c)">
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
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { fetchReviewCoverage, listCaseReviews, submitCaseReview } from '@/composables/useTraining'
import { TRAINING_TRACK_LABEL } from '@/types/training'
import type { TrainingCaseReview, TrainingCaseStatus, TrainingCoverage, TrainingReviewStatus, TrainingReviewVerdict, TrainingTrack } from '@/types/training'

const STATUS_LABEL: Record<TrainingReviewStatus, string> = { UNREVIEWED: '未审核', APPROVED: '已通过', CHANGES_REQUESTED: '需修改', STALE: '待复审' }
const VERDICT_LABEL: Record<TrainingReviewVerdict, string> = { APPROVED: '通过', CHANGES_REQUESTED: '要求修改' }
const CASE_STATUS: Record<TrainingCaseStatus, string> = { DRAFT: '草稿', PUBLISHED: '已发布', RETIRED: '已下线' }

const items = ref<TrainingCaseReview[]>([]), coverage = ref<TrainingCoverage | null>(null)
const loading = ref(false), busy = ref(false), error = ref(''), filter = ref<'PENDING' | 'ALL'>('PENDING')
const drafts = reactive<Record<number, { verdict: TrainingReviewVerdict | ''; note: string }>>({})
const reviewPage = ref(0), reviewPageSize = 5

const shown = computed(() => filter.value === 'ALL' ? items.value : items.value.filter(c => c.status !== 'APPROVED'))
const reviewPageCount = computed(() => Math.max(1, Math.ceil(shown.value.length / reviewPageSize)))
const visibleReviews = computed(() => shown.value.slice(reviewPage.value * reviewPageSize, (reviewPage.value + 1) * reviewPageSize))
const trackLabel = (t: string | null) => (t && TRAINING_TRACK_LABEL[t as TrainingTrack]) || t || '未选方向'
const fmt = (v: string) => v ? v.replace('T', ' ').slice(0, 16) : '—'
function draft(id: number) { return drafts[id] ??= { verdict: '', note: '' } }
function canSubmit(id: number) {
  const d = draft(id)
  return d.verdict === 'APPROVED' || (d.verdict === 'CHANGES_REQUESTED' && !!d.note.trim())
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

async function load() {
  loading.value = true; error.value = ''
  try {
    [items.value, coverage.value] = await Promise.all([listCaseReviews(), fetchReviewCoverage()])
  } catch (e) { error.value = e instanceof Error ? e.message : '加载审核信息失败' } finally { loading.value = false }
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
    if (message.includes('真实采集病例须先完成人工隐私和媒体复核')) {
      error.value = '该真实病例还不能审核：请先在案例卡片中完成隐私核对和影像媒体复核，再申请患者授权。'
    } else if (message.includes('不能审核自己出的题')) {
      error.value = '当前账号是该案例的创建者，不能自审；请换一名临床教师账号提交审核。'
    } else if (message.includes('患者授权') || message.includes('授权')) {
      error.value = '该真实病例还没有完成患者授权，授权完成后才能提交医学审核。'
    } else {
      error.value = message
    }
  } finally { busy.value = false }
}

onMounted(load)
</script>

<style scoped>
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; }
.panel h3 { margin: 0 0 10px; font-size: 16px; }
.panel-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.sub { margin: 14px 0 6px; font-size: 14px; }
.small { font-size: 12px; color: var(--muted); margin: 4px 0; }
.error { color: var(--danger); margin: 0; }
.gap { margin: 8px 0 0; padding: 6px 10px; border-radius: var(--radius-sm); background: var(--warning-soft); font-size: 13px; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--border); }
td.warn { color: var(--danger); font-weight: 600; }
.reviews { list-style: none; padding: 0; margin: 8px 0 0; display: flex; flex-direction: column; }
.reviews li { border-top: 1px solid var(--border); padding: 10px 0; }
.head { display: flex; flex-wrap: wrap; align-items: center; gap: 4px; }
.code { font-family: var(--font-mono); font-size: 12px; color: var(--muted); }
.status-pair { margin-left: auto; display: inline-flex; flex-wrap: wrap; gap: 4px; justify-content: flex-end; }
.status-chip { font-size: 12px; padding: 2px 8px; border-radius: 10px; border: 1px solid var(--border); white-space: nowrap; }
.status-chip.publish { border-color: var(--accent); color: var(--accent); }
.status-chip.APPROVED { border-color: var(--success, #2e7d32); color: var(--success, #2e7d32); }
.status-chip.STALE, .status-chip.CHANGES_REQUESTED { border-color: var(--danger); color: var(--danger); }
.details-button { margin-top: 7px; height: 30px; padding: 0 10px; font-size: 13px; }
.pagination { display: flex; align-items: center; justify-content: center; gap: 10px; margin-top: 12px; }
.pagination span { min-width: 90px; text-align: center; font-size: 12px; color: var(--muted); }
.inline { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; margin-top: 6px; }
fieldset { border: 0; padding: 0; margin: 0; display: flex; gap: 10px; align-items: center; }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
fieldset label, .inline-select { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); }
.note { flex: 1 1 280px; }
input, select { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 14px; background: var(--surface); color: var(--fg); }
input[type=radio] { height: auto; }
button { height: 34px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, input:focus-visible, select:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
