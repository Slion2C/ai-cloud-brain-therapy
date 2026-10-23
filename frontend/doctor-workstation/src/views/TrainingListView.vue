<template>
  <section class="training-list">
    <header class="hero">
      <div class="hero-text">
        <h2>{{ tab === 'board' ? '排行榜' : tab === 'report' ? '学习报告' : '实训挑战' }}</h2>
        <p v-if="tab === 'board'">只统计已提交且已定级的题目，同分时平均得分率高者在前。</p>
        <p v-else-if="tab === 'report'">根据你已提交的作答统计薄弱点，AI 总结仅供学习参考。</p>
        <p v-else>按专栏和分组选题，同组内按难度星级排列。每题只能作答一次，积分 = 得分率 × 星级 × {{ POINTS_PER_STAR }}，提交后显示教师答案。</p>
      </div>
      <button type="button" class="refresh" :disabled="loading || teacherCasesLoading" @click="load">刷新</button>
      <dl v-if="board" class="me" aria-label="我的挑战成绩">
        <div><dt>我的积分</dt><dd>{{ board.me.points }}</dd></div>
        <div><dt>总榜名次</dt><dd>{{ board.me.rank ?? '—' }}<small v-if="board.me.rank"> / {{ board.ranking.length }}</small></dd></div>
        <div><dt>已完成</dt><dd>{{ board.me.solved }}<small> / {{ ratedCount }} 题</small></dd></div>
        <div><dt>平均得分率</dt><dd>{{ pct(board.me.avgRate) }}</dd></div>
      </dl>
    </header>

    <TeacherPublishedCases v-if="isTrack" :cases="realTeacherCases" :loading="teacherCasesLoading"
      :error="teacherCasesError" @retry="loadTeacherCases" />

    <div v-if="isTrack" class="tabs" role="tablist" aria-label="实训专栏">
      <button v-for="t in TABS" :id="`tab-${t.key}`" :key="t.key" type="button" role="tab" :aria-selected="tab === t.key"
        :aria-controls="`panel-${t.key}`" :class="{ active: tab === t.key }" @click="selectTab(t.key)">
        {{ t.label }}<span v-if="board" class="count">{{ trackCount(t.key) }}</span>
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else-if="loading && !board && tab !== 'report'" class="empty" role="status">正在加载…</p>

    <div v-else-if="board && track" :id="`panel-${track.track}`" role="tabpanel" :aria-labelledby="`tab-${track.track}`">
      <p class="intro">{{ TRACK_INTRO[track.track] }}</p>
      <p v-if="!track.groups.length" class="empty panel">这个专栏还没有已发布的题目，请等待教师发布。</p>
      <section v-for="g in track.groups" :key="g.group" class="group" :aria-labelledby="`g-${track.track}-${g.group}`">
        <h3 :id="`g-${track.track}-${g.group}`">{{ g.label }} <span class="count">{{ g.cases.length }} 题</span></h3>
        <ul class="cards">
          <li v-for="c in g.cases" :key="c.id">
            <router-link :to="trainingCaseRoute(c)" class="card" :class="statusClass(c.myStatus)">
              <span class="row">
                <span class="code">{{ c.caseCode }}</span>
                <span class="tags">
                  <span v-if="c.fresh" class="tag fresh">导师新题</span>
                  <span v-else-if="c.origin === 'LIBRARY'" class="tag lib">基础题库</span>
                  <DifficultyStars :value="c.difficulty" />
                </span>
              </span>
              <strong>{{ c.title }}</strong>
              <span class="meta">{{ TYPE_LABEL[c.caseType] }}<template v-if="c.provenanceType"> · {{ TRAINING_PROVENANCE_LABEL[c.provenanceType] }}</template> · {{ c.challengers }} 人完成<template v-if="c.avgRate != null"> · 平均得分率 {{ pct(c.avgRate) }}</template></span>
              <span v-if="c.topic" class="meta">所属系统：{{ TRAINING_TOPIC_LABEL[c.topic] }}</span>
              <span class="row foot">
                <span class="status" :class="statusClass(c.myStatus)">{{ statusLabel(c.myStatus) }}</span>
                <span v-if="c.myPoints != null" class="mine">得分率 {{ pct(c.myRate) }} · {{ c.myPoints }} / {{ c.maxPoints }} 分</span>
                <span v-else-if="!c.difficulty" class="mine">未定级，不计分</span>
                <span v-else class="mine">满分 {{ c.maxPoints }}</span>
              </span>
            </router-link>
          </li>
        </ul>
      </section>
    </div>

    <div v-else-if="board && tab === 'board'" id="panel-board" class="panel">
      <div class="scope">
        <label>范围
          <select v-model="scopeTrack" :disabled="loading" @change="scopeGroup = ''; loadScope()">
            <option value="">总榜</option>
            <option v-for="t in board.tracks" :key="t.track" :value="t.track">{{ t.label }}</option>
          </select>
        </label>
        <label v-if="scopeTrack">分组
          <select v-model="scopeGroup" :disabled="loading" @change="loadScope">
            <option value="">全部分组</option>
            <option v-for="g in scopeGroups" :key="g.group" :value="g.group">{{ g.label }}</option>
          </select>
        </label>
      </div>
      <p v-if="!ranking.length" class="empty">{{ scopeTrack ? '这个范围内' : '' }}还没有人提交，完成一道已定级的题目即可上榜。</p>
      <template v-else>
        <p v-if="overflow" class="roll-bar">
          <span>共 {{ ranking.length }} 人上榜{{ rolling ? '，鼠标移入或聚焦列表时暂停' : '' }}</span>
          <button v-if="!reducedMotion" type="button" class="roll-toggle" :aria-pressed="paused" @click="paused = !paused">{{ paused ? '继续滚动' : '暂停滚动' }}</button>
        </p>
        <!-- div + ARIA table roles instead of <table>, so the body can scroll on its own under a fixed header and my pinned row. -->
        <div class="scroll-x"><div class="ranking" role="table" :aria-label="`${scopeTitle}排名`" :aria-rowcount="ranking.length + 1">
          <div role="rowgroup"><div class="r head" role="row"><span v-for="h in HEADS" :key="h" role="columnheader">{{ h }}</span></div></div>
          <div v-if="overflow && myRow" class="pinned" role="rowgroup" aria-label="我的名次">
            <div class="r me" role="row" aria-current="true">
              <span role="cell"><span class="rank" :class="{ top: myRow.rank <= 3 }">{{ myRow.rank }}</span></span><span role="cell" class="who">{{ myRow.studentId }}<span class="you">（我）</span></span><span role="cell">{{ myRow.points }}</span><span role="cell">{{ myRow.solved }}</span><span role="cell">{{ pct(myRow.avgRate) }}</span>
            </div>
          </div>
          <div class="viewport" :class="{ capped: overflow, manual: overflow && !rolling }" role="rowgroup" :tabindex="overflow ? 0 : undefined"
            :aria-label="overflow ? '排名列表' : undefined">
            <div :key="rollKey" class="track" :class="{ rolling }" :style="{ '--roll-duration': `${ranking.length * SECONDS_PER_ROW}s` }" role="none">
              <div v-for="copy in (rolling ? 2 : 1)" :key="copy" role="none" :aria-hidden="copy === 2 ? 'true' : undefined" :class="{ copy: copy === 2 }">
                <div v-for="r in ranking" :key="r.studentId" class="r" :class="{ me: r.me }" role="row" :aria-rowindex="copy === 1 ? r.rank + 1 : undefined"
                  :aria-current="r.me && copy === 1 ? 'true' : undefined">
                  <span role="cell"><span class="rank" :class="{ top: r.rank <= 3 }">{{ r.rank }}</span></span><span role="cell" class="who">{{ r.studentId }}<span v-if="r.me" class="you">（我）</span></span><span role="cell">{{ r.points }}</span><span role="cell">{{ r.solved }}</span><span role="cell">{{ pct(r.avgRate) }}</span>
                </div>
              </div>
            </div>
          </div>
        </div></div>
      </template>
    </div>

    <div v-if="tab === 'report'" id="panel-report">
      <StudyReport ref="reportEl" />
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import DifficultyStars from '@/components/training/DifficultyStars.vue'
import StudyReport from '@/components/training/StudyReport.vue'
import TeacherPublishedCases from '@/components/training/TeacherPublishedCases.vue'
import { fetchLeaderboard, listTrainingCases } from '@/composables/useTraining'
import { POINTS_PER_STAR, TRAINING_PROVENANCE_LABEL, TRAINING_TOPIC_LABEL, TRAINING_TRACKS, TRAINING_TRACK_LABEL, groupLabel, trainingCaseRoute } from '@/types/training'
import type { Leaderboard, RankRow, TrainingAttemptStatus, TrainingCaseSummary, TrainingCaseType, TrainingTrack } from '@/types/training'

type Tab = TrainingTrack | 'board' | 'report'
// The board and the report are reached from the top navigation (?tab=board|report); the tabs only switch tracks.
const TABS: { key: Tab; label: string }[] = TRAINING_TRACKS.map(t => ({ key: t as Tab, label: TRAINING_TRACK_LABEL[t] }))
const PAGES: Tab[] = [...TRAINING_TRACKS, 'board', 'report']
const TRACK_INTRO: Record<TrainingTrack, string> = {
  CLINICAL: '按主诉分组。依次问诊、开单、判断结果，提交后显示所属系统。每张卡片注明病例来源。',
  IMAGING: '看原图，逐条判断 AI 给出的所见能否采纳，拒绝时说明理由。',
  ECG: '看十二导联心电图，逐条判断 AI 给出的所见能否采纳，拒绝时说明理由。',
  LAB: '只给检验报告，先标出异常指标，再按提示归类、鉴别或计算。星级越高，参考范围越晚显示。',
}
const TYPE_LABEL: Record<TrainingCaseType, string> = { STAGED: '分阶段病例', EXAM_FINDINGS: '单次检查', LAB_READING: '检验报告' }

const route = useRoute(), router = useRouter()
const tabOf = (q: unknown): Tab => PAGES.includes(String(q ?? '') as Tab) ? String(q) as Tab : 'CLINICAL'
const tab = ref<Tab>(tabOf(route.query.tab))
watch(() => route.query.tab, q => {
  const next = tabOf(q)
  tab.value = next
  if (next !== 'board' && next !== 'report' && !casesLoaded.value) void loadTeacherCases()
})
const isTrack = computed(() => tab.value !== 'board' && tab.value !== 'report')
const board = ref<Leaderboard | null>(null), scoped = ref<RankRow[] | null>(null)
const scopeTrack = ref<TrainingTrack | ''>(''), scopeGroup = ref(''), loading = ref(false), error = ref('')
const cases = ref<TrainingCaseSummary[]>([]), casesLoaded = ref(false), teacherCasesLoading = ref(false), teacherCasesError = ref('')

const reportEl = ref<InstanceType<typeof StudyReport> | null>(null)
const track = computed(() => tab.value === 'board' || tab.value === 'report' ? null : board.value?.tracks.find(t => t.track === tab.value) ?? null)
const scopeGroups = computed(() => board.value?.tracks.find(t => t.track === scopeTrack.value)?.groups ?? [])
const scopeTitle = computed(() => !scopeTrack.value ? '总榜'
  : TRAINING_TRACK_LABEL[scopeTrack.value] + (scopeGroup.value ? ` · ${groupLabel(scopeTrack.value, scopeGroup.value)}` : ''))
const ranking = computed(() => scopeTrack.value ? scoped.value ?? [] : board.value?.ranking ?? [])

// The board shows VISIBLE_ROWS rows; a longer list loops upward slowly with my row pinned on top. Hover, focus or the
// pause button stop it (the list then scrolls by hand), and prefers-reduced-motion never starts it.
const HEADS = ['名次', '学生ID', '积分', '完成题数', '平均得分率']
const VISIBLE_ROWS = 8, SECONDS_PER_ROW = 2.5
const motionQuery = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia('(prefers-reduced-motion: reduce)') : null
const reducedMotion = ref(!!motionQuery?.matches)
const onMotion = (e: MediaQueryListEvent) => { reducedMotion.value = e.matches }
motionQuery?.addEventListener?.('change', onMotion)
onBeforeUnmount(() => motionQuery?.removeEventListener?.('change', onMotion))
const paused = ref(false)
const overflow = computed(() => ranking.value.length > VISIBLE_ROWS)
const rolling = computed(() => overflow.value && !paused.value && !reducedMotion.value)
const myRow = computed(() => ranking.value.find(r => r.me) ?? null)
// Restart the loop from the top whenever the scope changes.
const rollKey = computed(() => `${scopeTrack.value}|${scopeGroup.value}|${ranking.value.length}`)
const ratedCount = computed(() => board.value?.tracks.reduce((n, t) => n + t.groups.reduce((m, g) => m + g.cases.filter(c => c.difficulty).length, 0), 0) ?? 0)
const realTeacherCases = computed(() => cases.value
  .filter(c => c.origin === 'TEACHER' && c.provenanceType === 'AUTHORIZED_DEIDENTIFIED')
  .sort((a, b) => (Date.parse(b.publishedAt ?? '') || 0) - (Date.parse(a.publishedAt ?? '') || 0) || b.id - a.id))

function trackCount(t: Tab) { return board.value?.tracks.find(x => x.track === t)?.groups.reduce((n, g) => n + g.cases.length, 0) ?? 0 }
function pct(v: number | null) { return v == null ? '—' : `${Math.round(v * 100)}%` }
function statusLabel(s: TrainingAttemptStatus) { return s === 'SUBMITTED' ? '已完成' : s === 'IN_PROGRESS' ? '作答中' : '未开始' }
function statusClass(s: TrainingAttemptStatus) { return s === 'SUBMITTED' ? 'done' : s === 'IN_PROGRESS' ? 'doing' : 'todo' }

function selectTab(t: Tab) {
  tab.value = t
  void router.replace({ query: t === 'CLINICAL' ? {} : { tab: t } })
}

async function load() {
  if (loading.value || teacherCasesLoading.value) return
  loading.value = true; error.value = ''
  if (isTrack.value) void loadTeacherCases()
  // The report loads itself when it mounts; only the refresh button reloads it.
  const refresh = !!board.value
  try {
    board.value = await fetchLeaderboard()
    if (refresh) void reportEl.value?.load()
    if (scopeTrack.value) scoped.value = (await fetchLeaderboard(scopeTrack.value, scopeGroup.value || null)).ranking
  } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
async function loadTeacherCases() {
  if (teacherCasesLoading.value) return
  teacherCasesLoading.value = true; teacherCasesError.value = ''
  try { cases.value = await listTrainingCases(); casesLoaded.value = true }
  catch (e) { teacherCasesError.value = (e as Error).message || '老师发布病例加载失败' }
  finally { teacherCasesLoading.value = false }
}
async function loadScope() {
  if (!scopeTrack.value) { scoped.value = null; return }
  loading.value = true; error.value = ''
  try { scoped.value = (await fetchLeaderboard(scopeTrack.value, scopeGroup.value || null)).ranking }
  catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
onMounted(load)
</script>

<style scoped>
.training-list { max-width: 1120px; margin: 0 auto; display: flex; flex-direction: column; gap: 16px; }
.hero { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 16px 20px; align-items: start;
  padding: 22px 24px; border: 1px solid var(--border); border-radius: var(--radius-lg);
  background: linear-gradient(135deg, var(--accent-bg) 0%, var(--surface) 70%); }
.hero h2 { margin: 0 0 6px; font-size: 22px; letter-spacing: -0.01em; }
.hero p { margin: 0; color: var(--muted); font-size: 13px; line-height: 1.6; }
button { height: 34px; padding: 0 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, select:focus-visible, .card:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.me { grid-column: 1 / -1; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin: 0; }
.me div { padding: 12px 16px; border: 1px solid var(--border); border-radius: var(--radius-md); background: var(--surface); }
.me dt { font-size: 12px; color: var(--muted); }
.me dd { margin: 4px 0 0; font-size: 24px; font-weight: 700; color: var(--accent); font-variant-numeric: tabular-nums; line-height: 1.2; }
.me small { font-size: 12px; font-weight: 400; color: var(--muted); }
.tabs { display: flex; flex-wrap: wrap; gap: 8px; }
.tabs button { height: 36px; padding: 0 16px; border-radius: 999px; background: var(--surface); color: var(--muted); font-weight: 500; }
.tabs button.active { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
.tabs button.active .count { color: rgba(255, 255, 255, 0.85); }
.intro { margin: 0 0 14px; font-size: 13px; color: var(--muted); }
.group { margin-bottom: 22px; }
.group h3 { margin: 0 0 10px; font-size: 15px; display: flex; align-items: center; gap: 8px; }
.group h3::before { content: ''; width: 4px; height: 14px; border-radius: 2px; background: var(--accent); }
.count { font-size: 12px; font-weight: 400; color: var(--muted); }
.tabs .count { margin-left: 6px; }
.cards { list-style: none; padding: 0; margin: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 14px; }
.card { display: flex; flex-direction: column; gap: 6px; padding: 16px 18px; border: 1px solid var(--border); border-radius: var(--radius-md);
  background: var(--surface); color: var(--fg); text-decoration: none; height: 100%; transition: border-color 0.15s, box-shadow 0.15s, transform 0.15s; }
.card:hover { border-color: var(--accent); box-shadow: 0 6px 18px color-mix(in oklch, var(--accent) 12%, transparent); transform: translateY(-1px); text-decoration: none; }
.card strong { font-size: 15px; line-height: 1.5; }
.card.done { background: var(--accent-light); }
.row { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.foot { margin-top: auto; padding-top: 8px; border-top: 1px dashed var(--border); }
.tags { display: inline-flex; align-items: center; gap: 6px; }
.tag { font-size: 11px; padding: 1px 8px; border-radius: 999px; }
.tag.fresh { background: var(--warning-soft); color: var(--warning); }
.tag.lib { background: var(--accent-soft); color: var(--accent); }
.code { font-family: var(--font-mono); font-size: 12px; color: var(--muted); }
.meta { font-size: 13px; color: var(--muted); }
.mine { font-size: 12px; color: var(--muted); font-variant-numeric: tabular-nums; }
.status { font-size: 12px; padding: 2px 10px; border-radius: 999px; }
.status.todo { background: var(--fg-soft); color: var(--muted); }
.status.doing { background: var(--warning-soft); color: var(--warning); }
.status.done { background: var(--success-soft); color: var(--success); }
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 18px 20px; }
.scope { display: flex; flex-wrap: wrap; gap: 14px; margin-bottom: 12px; }
.scope label { display: inline-flex; align-items: center; gap: 8px; font-size: 13px; color: var(--muted); }
select { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); font: inherit; }
.scroll-x { overflow-x: auto; }
.ranking { --row-h: 46px; width: 100%; min-width: 440px; font-size: 14px; font-variant-numeric: tabular-nums; }
.r { display: grid; grid-template-columns: 64px minmax(120px, 1.6fr) repeat(3, minmax(72px, 1fr)); align-items: center;
  height: var(--row-h); border-bottom: 1px solid var(--border); }
.r > span { padding: 0 12px; min-width: 0; }
.r.head { height: 38px; font-size: 12px; font-weight: 500; color: var(--muted); }
.r.me { background: var(--accent-soft); font-weight: 600; }
.who { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.pinned .r { border-bottom: 2px solid color-mix(in oklch, var(--accent) 35%, var(--border)); }
.viewport { position: relative; }
.viewport.capped { height: calc(var(--row-h) * 8); overflow: hidden;
  mask-image: linear-gradient(to bottom, transparent 0, #000 12px, #000 calc(100% - 12px), transparent 100%); }
.viewport.manual { overflow-y: auto; mask-image: none; }
.viewport:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.track.rolling { animation: roll-up var(--roll-duration) linear infinite; }
.viewport:hover .track, .viewport:focus-within .track { animation-play-state: paused; }
@keyframes roll-up { from { transform: translateY(0); } to { transform: translateY(-50%); } }
@media (prefers-reduced-motion: reduce) { .track.rolling { animation: none; } .track .copy { display: none; } .viewport.capped { overflow-y: auto; } }
.roll-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: 0 0 8px; font-size: 12px; color: var(--muted); }
.roll-toggle { height: 30px; padding: 0 12px; font-size: 12px; }
.rank { display: inline-grid; place-items: center; min-width: 26px; height: 26px; border-radius: 50%; font-weight: 600; }
.rank.top { background: var(--accent); color: #fff; }
.you { font-weight: 400; color: var(--muted); }
.error { color: var(--danger); margin: 0; }
.empty { color: var(--muted); margin: 0; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
@media (max-width: 640px) {
  .hero { padding: 16px; grid-template-columns: minmax(0, 1fr); }
  .refresh { justify-self: start; }
  .me { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .me dd { font-size: 20px; }
  .tabs button { padding: 0 12px; }
}
</style>
