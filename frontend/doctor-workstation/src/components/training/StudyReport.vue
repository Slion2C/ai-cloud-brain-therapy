<template>
  <div class="study-report">
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading && !report" role="status">正在读取学习报告…</p>

    <template v-if="report">
      <p v-if="!report.stats.submitted" class="empty">还没有提交过题目。完成几道题后，这里会汇总你的薄弱点。</p>
      <template v-else>
        <section class="block" aria-labelledby="r-groups">
          <h3 id="r-groups">各分组得分率 <span class="count">共提交 {{ report.stats.submitted }} 题 · 平均 {{ pct(report.stats.avgRate) }}</span></h3>
          <div class="scroll-x">
            <table class="groups">
              <thead><tr><th scope="col">专栏</th><th scope="col">分组</th><th scope="col">提交</th><th scope="col">平均得分率</th></tr></thead>
              <tbody>
                <tr v-for="g in report.stats.groups" :key="`${g.track}/${g.group}`" :class="{ weak: g.avgRate < 0.8 }">
                  <td>{{ g.trackLabel }}</td><td>{{ g.groupLabel }}</td><td>{{ g.submitted }}</td><td>{{ pct(g.avgRate) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <section v-if="countBlocks.length || findingErrors" class="block" aria-labelledby="r-errors">
          <h3 id="r-errors">常见失误</h3>
          <div class="facts">
            <div v-for="b in countBlocks" :key="b.title" class="fact">
              <h4>{{ b.title }}</h4>
              <ul><li v-for="c in b.items" :key="c.label">{{ c.label }}<span class="n">{{ c.count }} 次</span></li></ul>
            </div>
            <div v-if="findingErrors" class="fact">
              <h4>AI 所见判断</h4>
              <ul>
                <li>不该采纳却采纳<span class="n">{{ report.stats.findingWrongAccept }} 次</span></li>
                <li>该采纳却拒绝<span class="n">{{ report.stats.findingWrongReject }} 次</span></li>
              </ul>
            </div>
          </div>
        </section>

        <section class="block ai" aria-labelledby="r-ai">
          <h3 id="r-ai">AI 学习建议</h3>
          <p class="notice">{{ TRAINING_AI_NOTICE }} 上面的统计由系统直接计算，不经过 AI。</p>
          <template v-if="report.content">
            <p class="summary">{{ report.content.summary }}</p>
            <template v-if="report.content.weaknesses.length">
              <h4>薄弱点</h4>
              <ul class="list"><li v-for="w in report.content.weaknesses" :key="w.title"><strong>{{ w.title }}</strong>：{{ w.text }}</li></ul>
            </template>
            <template v-if="report.content.suggestions.length">
              <h4>建议</h4>
              <ul class="list"><li v-for="s in report.content.suggestions" :key="s">{{ s }}</li></ul>
            </template>
            <p class="small">生成于 {{ when(report.generatedAt) }}（当时已提交 {{ report.generatedAtSubmitted }} 题）</p>
          </template>
          <div class="gen">
            <button type="button" class="primary" :disabled="busy || !report.canGenerate" @click="generate">
              {{ busy ? '正在生成…' : report.content ? '更新报告' : '生成报告' }}
            </button>
            <span v-if="report.blockedReason" class="small">{{ report.blockedReason }}</span>
          </div>
        </section>
      </template>

      <section v-if="report.recommendations.length" class="block" aria-labelledby="r-rec">
        <h3 id="r-rec">推荐练习 <span class="count">从薄弱分组中选出、你还没做过的题</span></h3>
        <ul class="cards">
          <li v-for="c in report.recommendations" :key="c.id">
            <router-link :to="trainingCaseRoute(c)" class="card">
              <span class="code">{{ c.caseCode }}</span>
              <strong>{{ c.title }}</strong>
              <span class="meta">{{ TRAINING_TRACK_LABEL[c.track] }} · {{ c.groupLabel }} · <DifficultyStars :value="c.difficulty" /></span>
            </router-link>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
/** Stats and recommendations come from the server as they are; the model only writes the summary text. */
import { computed, onMounted, ref } from 'vue'
import DifficultyStars from './DifficultyStars.vue'
import { fetchStudyReport, generateStudyReport } from '@/composables/useTraining'
import { TRAINING_AI_NOTICE, TRAINING_TRACK_LABEL, trainingCaseRoute } from '@/types/training'
import type { TrainingCount, TrainingStudyReport } from '@/types/training'

const report = ref<TrainingStudyReport | null>(null)
const loading = ref(false), busy = ref(false), error = ref('')

const countBlocks = computed(() => {
  const s = report.value?.stats
  if (!s) return []
  const blocks: { title: string; items: TrainingCount[] }[] = [
    { title: '漏问的关键问题', items: s.missedQuestions },
    { title: '漏问类别', items: s.missedQuestionCategories },
    { title: '漏开的必要项目', items: s.missedOrders },
    { title: '检验误判', items: s.labErrors },
  ]
  return blocks.filter(b => b.items.length)
})
const findingErrors = computed(() => !!report.value && report.value.stats.findingWrongAccept + report.value.stats.findingWrongReject > 0)

function pct(v: number | null) { return v == null ? '—' : `${Math.round(v * 100)}%` }
function when(iso: string | null) { return iso ? iso.slice(0, 16).replace('T', ' ') : '—' }

async function load() {
  loading.value = true; error.value = ''
  try { report.value = await fetchStudyReport() } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}
async function generate() {
  busy.value = true; error.value = ''
  try { report.value = await generateStudyReport() } catch (e) { error.value = (e as Error).message } finally { busy.value = false }
}
onMounted(load)
defineExpose({ load })
</script>

<style scoped>
.study-report { display: flex; flex-direction: column; gap: 16px; }
.block { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 14px 16px; display: flex; flex-direction: column; gap: 10px; }
h3 { margin: 0; font-size: 15px; }
h4 { margin: 0; font-size: 14px; }
p { margin: 0; }
.count { font-size: 12px; font-weight: 400; color: var(--muted); }
.scroll-x { overflow-x: auto; }
.groups { width: 100%; min-width: 420px; border-collapse: collapse; font-size: 14px; font-variant-numeric: tabular-nums; }
.groups th, .groups td { text-align: left; padding: 6px 10px; border-bottom: 1px solid var(--border); }
.groups th { font-size: 12px; font-weight: 500; color: var(--muted); }
.groups tr.weak td:last-child { color: var(--danger); font-weight: 600; }
.facts { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 12px; }
.fact { display: flex; flex-direction: column; gap: 4px; }
.fact ul { margin: 0; padding: 0; list-style: none; font-size: 13px; line-height: 1.8; }
.fact li { display: flex; justify-content: space-between; gap: 8px; border-bottom: 1px dashed var(--border); }
.n { color: var(--muted); font-variant-numeric: tabular-nums; white-space: nowrap; }
.notice { font-size: 12px; color: var(--muted); padding: 6px 8px; border-radius: var(--radius-sm); background: var(--accent-soft); }
.summary { font-size: 14px; line-height: 1.7; }
.list { margin: 0; padding-left: 18px; font-size: 14px; line-height: 1.7; }
.gen { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.small { font-size: 12px; color: var(--muted); }
button { height: 32px; padding: 0 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:focus-visible, .card:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.cards { list-style: none; padding: 0; margin: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 12px; }
.card { display: flex; flex-direction: column; gap: 6px; padding: 12px 14px; border: 1px solid var(--border); border-radius: var(--radius-md); color: var(--fg); text-decoration: none; height: 100%; }
.card:hover { border-color: var(--accent); }
.code { font-family: var(--font-mono); font-size: 12px; color: var(--muted); }
.meta { font-size: 13px; color: var(--muted); }
.error { color: var(--danger); }
.empty { color: var(--muted); }
</style>
