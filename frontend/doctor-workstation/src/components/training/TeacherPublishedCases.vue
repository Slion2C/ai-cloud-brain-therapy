<template>
  <section class="teacher-cases" aria-labelledby="teacher-cases-title">
    <header class="section-head">
      <div>
        <p class="eyebrow">TEACHER PUBLISHED</p>
        <h2 id="teacher-cases-title">老师发布 · 真实脱敏病例</h2>
        <p class="description">老师依据真实病情整理并完成脱敏确认的实训题目。</p>
      </div>
      <span v-if="!loading && !error" class="count">{{ cases.length }} 题</span>
    </header>

    <p v-if="loading" class="state" role="status">正在加载老师发布的病例…</p>
    <div v-else-if="error" class="state error-state" role="alert">
      <span>{{ error }}</span>
      <button type="button" @click="$emit('retry')">重试</button>
    </div>
    <p v-else-if="!cases.length" class="state">暂时没有老师发布的真实脱敏病例。</p>

    <template v-else>
    <div v-if="cases.length >= 2" class="filters">
      <label>题型
        <select v-model="typeFilter">
          <option value="">全部</option>
          <option v-for="(label, code) in TYPE_LABEL" :key="code" :value="code">{{ label }}</option>
        </select>
      </label>
      <label>作答状态
        <select v-model="statusFilter">
          <option value="">全部</option>
          <option v-for="(label, code) in STATUS_LABEL" :key="code" :value="code">{{ label }}</option>
        </select>
      </label>
      <span class="small" aria-live="polite">显示 {{ visible.length }} / {{ filtered.length }} 题</span>
    </div>
    <div v-if="!filtered.length" class="state">
      没有符合筛选条件的病例。
      <button type="button" class="link" @click="clearFilters">清除筛选</button>
    </div>
    <ul v-else class="case-grid">
      <li v-for="item in visible" :key="item.id">
        <RouterLink :to="trainingCaseRoute(item)" class="case-card" :class="statusClass(item.attemptStatus)">
          <span class="card-top">
            <span class="code">{{ item.caseCode }}</span>
            <span class="source-tag">真实脱敏病例</span>
          </span>
          <strong>{{ item.title }}</strong>
          <span class="meta">{{ TYPE_LABEL[item.caseType] }} · 发布于 {{ formatDate(item.publishedAt) }}</span>
          <span class="meta difficulty-line"><DifficultyStars :value="item.difficulty" /></span>
          <span class="card-foot">
            <span class="status" :class="statusClass(item.attemptStatus)">{{ statusLabel(item.attemptStatus) }}</span>
            <span v-if="item.points != null" class="score">{{ item.points }} 分</span>
            <span v-else-if="item.difficulty" class="score">满分 {{ item.difficulty * POINTS_PER_STAR }} 分</span>
            <span v-else class="score">未定级</span>
          </span>
        </RouterLink>
      </li>
    </ul>
    <div v-if="filtered.length > visible.length" class="more">
      <button type="button" @click="shown += PAGE">显示更多（还有 {{ filtered.length - visible.length }} 题）</button>
    </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import DifficultyStars from '@/components/training/DifficultyStars.vue'
import { POINTS_PER_STAR, trainingCaseRoute } from '@/types/training'
import type { TrainingAttemptStatus, TrainingCaseSummary, TrainingCaseType } from '@/types/training'

const props = defineProps<{ cases: TrainingCaseSummary[]; loading: boolean; error: string }>()
defineEmits<{ retry: [] }>()

const TYPE_LABEL: Record<TrainingCaseType, string> = {
  STAGED: '分阶段病例', EXAM_FINDINGS: '单次检查', LAB_READING: '检验报告',
}

type Status = NonNullable<TrainingAttemptStatus>
const STATUS_LABEL: Record<Status, string> = { NOT_STARTED: '未开始', IN_PROGRESS: '作答中', SUBMITTED: '已完成' }
function statusLabel(status: TrainingAttemptStatus) { return STATUS_LABEL[status ?? 'NOT_STARTED'] }

// The column grows with every case a teacher publishes: filter by type and status, show PAGE cards at a time.
const PAGE = 6
const typeFilter = ref<TrainingCaseType | ''>(''), statusFilter = ref<Status | ''>(''), shown = ref(PAGE)
const filtered = computed(() => props.cases.filter(c => (!typeFilter.value || c.caseType === typeFilter.value)
  && (!statusFilter.value || (c.attemptStatus ?? 'NOT_STARTED') === statusFilter.value)))
const visible = computed(() => filtered.value.slice(0, shown.value))
watch([typeFilter, statusFilter], () => { shown.value = PAGE })
function clearFilters() { typeFilter.value = ''; statusFilter.value = '' }

function statusClass(status: TrainingAttemptStatus) {
  return status === 'SUBMITTED' ? 'done' : status === 'IN_PROGRESS' ? 'doing' : 'todo'
}

function formatDate(value: string | null) {
  if (!value) return '日期未记录'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '日期未记录'
  return new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'numeric', day: 'numeric' }).format(date)
}
</script>

<style scoped>
.teacher-cases { border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); overflow: hidden; }
.section-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding: 18px 20px 14px; border-bottom: 1px solid var(--border); }
.eyebrow { margin: 0 0 5px; color: var(--accent); font: 600 10px/1.2 var(--font-mono); letter-spacing: .08em; }
.section-head h2 { margin: 0; font-size: 17px; line-height: 1.35; }
.description { margin: 5px 0 0; color: var(--muted); font-size: 12px; line-height: 1.5; }
.count { flex: 0 0 auto; color: var(--muted); font-size: 12px; white-space: nowrap; }
.state { margin: 0; padding: 22px 20px; color: var(--muted); font-size: 13px; }
.error-state { display: flex; align-items: center; justify-content: space-between; gap: 12px; color: var(--danger); }
.error-state button { flex: 0 0 auto; height: 30px; padding: 0 12px; border: 1px solid currentColor; border-radius: var(--radius-sm); background: transparent; color: inherit; cursor: pointer; font: inherit; }
.error-state button:focus-visible, .case-card:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.case-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 12px; list-style: none; margin: 0; padding: 16px 20px 20px; }
.case-card { display: flex; min-height: 158px; flex-direction: column; gap: 7px; padding: 14px 16px; border: 1px solid var(--border); border-radius: var(--radius-md); background: var(--bg); color: var(--fg); text-decoration: none; transition: border-color .15s, box-shadow .15s, transform .15s; }
.case-card:hover { border-color: var(--accent); box-shadow: 0 5px 16px color-mix(in oklch, var(--accent) 12%, transparent); transform: translateY(-1px); text-decoration: none; }
.case-card.done { background: var(--accent-light); }
.card-top, .card-foot { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.code { color: var(--muted); font: 12px/1.2 var(--font-mono); }
.source-tag { padding: 2px 7px; border-radius: 999px; background: var(--accent-soft); color: var(--accent); font-size: 10px; white-space: nowrap; }
.case-card strong { font-size: 14px; line-height: 1.5; }
.meta { color: var(--muted); font-size: 12px; line-height: 1.4; }
.difficulty-line { min-height: 18px; display: flex; align-items: center; }
.card-foot { margin-top: auto; padding-top: 8px; border-top: 1px dashed var(--border); }
.status { padding: 2px 8px; border-radius: 999px; font-size: 11px; }
.status.todo { background: var(--fg-soft); color: var(--muted); }
.status.doing { background: var(--warning-soft); color: var(--warning); }
.status.done { background: var(--success-soft); color: var(--success); }
.score { color: var(--muted); font: 12px/1.2 var(--font-mono); }
.filters { display: flex; flex-wrap: wrap; align-items: center; gap: 14px; padding: 14px 20px 0; }
.filters label { display: inline-flex; align-items: center; gap: 8px; font-size: 13px; color: var(--muted); }
.filters select { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); font: inherit; }
.small { color: var(--muted); font-size: 12px; }
.more { display: flex; justify-content: center; padding: 0 20px 18px; }
.more button, .link { height: 32px; padding: 0 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; font: inherit; }
.link { margin-left: 8px; color: var(--accent); }
.more button:hover, .link:hover { border-color: var(--accent); color: var(--accent); }
.filters select:focus-visible, .more button:focus-visible, .link:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
@media (max-width: 640px) {
  .section-head { padding: 16px; }
  .filters { padding: 12px 16px 0; }
  .case-grid { grid-template-columns: 1fr; padding: 12px 16px 16px; }
}
</style>
