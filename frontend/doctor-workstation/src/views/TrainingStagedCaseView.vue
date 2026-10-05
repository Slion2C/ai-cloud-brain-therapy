<template>
  <TrainingCaseShell :track="data?.track" :code="data?.caseCode" :title="data?.title" :ready="!!data" :loading="loading" :error="error"
    :has-aside="anySubmitted" @retry="load">
    <template v-if="data" #meta>
        <p class="meta">{{ groupLabel(data.track, data.group) || '临床思维' }} · <DifficultyStars :value="data.difficulty" /> · 分阶段病例 ·
          来源类型：{{ data.provenanceType ? TRAINING_PROVENANCE_LABEL[data.provenanceType] : '未注明' }}</p>
        <p v-if="data.topic" class="meta">所属系统：{{ TRAINING_TOPIC_LABEL[data.topic] }}</p>
    </template>

    <template v-if="data">
      <div v-if="!attemptStarted(data.attemptStatus)" class="panel">
        <p>按接诊顺序完成：问诊查体（或阅读问诊记录）写初步判断 → 选择要开的检查检验 → 判断检查所见和检验结果 → 与教师答案对照。</p>
        <p class="small">每个阶段提交后不能修改，并立即显示教师答案；下一阶段统一使用教师的开单结果。</p>
        <button type="button" class="primary" :disabled="busy" @click="start">开始作答</button>
      </div>

      <template v-else>
        <nav class="step-nav" aria-label="阶段切换">
          <button v-for="(t, i) in STEP_TITLES" :key="t" type="button" :aria-current="view === i ? 'step' : undefined"
            :class="[stepStatus(i), { on: view === i }]" :disabled="!reachable(i)" @click="view = i">
            <span class="dot" aria-hidden="true">{{ stepStatus(i) === 'success' ? '✓' : i + 1 }}</span>
            <span class="label">{{ t }}<span v-if="stepStatus(i) === 'success'" class="sr-only">（已完成）</span></span>
          </button>
        </nav>

        <!-- 1 问诊 -->
        <section v-if="view === 0 && consult" class="panel" aria-labelledby="s1">
          <h3 id="s1">阶段 1 · {{ realCase ? '真实病例对话' : questions.length ? '模拟接诊问诊' : '问诊记录' }}</h3>
          <PatientDoctorDialogue v-if="realCase" :record="consult.content as ConsultContent" :questions="questions" />
          <ConsultRecordCard v-if="!realCase && !questions.length" :record="consult.content as ConsultContent" />
          <FreeConsultPanel v-if="!realCase && questions.length" :case-id="caseId" :questions="questions" :asked="askedIds"
            :opening="(consult.content as ConsultContent).chiefComplaint"
            :key-questions="(consult.key as ConsultKey | null)?.keyQuestions" :submitted="consult.status !== 'OPEN'" :busy="busy"
            @ask="ask" @detail="keepImpression" />
          <div v-if="realCase" class="real-challenge" role="note">
            <strong>真实病例综合判断</strong>
            <span>请写出首要诊断、至少一个鉴别诊断，以及下一步检查或处理计划。对话不会额外提示关键问题。</span>
          </div>
          <div v-if="consult.status === 'OPEN' && followUps.length" class="follow" aria-live="polite">
            <p class="small">患者的回答里有新线索，可以接着问：</p>
            <ul>
              <li v-for="q in followUps" :key="q.id">
                <button type="button" class="ask" :disabled="busy || askedIds.includes(q.id)" @click="ask(q.id)">{{ q.prompt }}</button>
              </li>
            </ul>
          </div>
          <label class="field">你的初步判断
            <textarea v-model="impression" rows="3" maxlength="500" :disabled="consult.status !== 'OPEN' || busy"
              :placeholder="realCase ? '首要诊断；鉴别诊断；下一步检查或处理计划' : questions.length ? '问诊和查体后，写下初步诊断或需要鉴别的方向' : '根据问诊记录写下初步诊断或需要鉴别的方向'" />
          </label>
          <div v-if="consult.status === 'OPEN'" class="actions">
            <button type="button" :disabled="busy" @click="saveDraft(1)">保存草稿</button>
            <button type="button" class="primary" :disabled="busy || !impressionReady || (interactiveConsult && !askedIds.length)" @click="submit(1)">提交本阶段</button>
          </div>
          <div v-else-if="consult.key" class="key">
            <p v-if="consultScore"><strong>关键问题问到 {{ consultScore.keyAsked }} / {{ consultScore.keyTotal }}</strong>，共问 {{ consultScore.totalAsked }} / {{ consultScore.questionTotal }} 项</p>
            <p v-if="missedKeyPrompts" class="missed">漏问的关键问题：{{ missedKeyPrompts }}</p>
            <p><strong>教师的初步判断：</strong>{{ (consult.key as ConsultKey).impression || '—' }}</p>
            <p v-if="(consult.key as ConsultKey).note" class="small">{{ (consult.key as ConsultKey).note }}</p>
            <button v-if="data.currentStage >= 2 && !finished" type="button" class="primary" @click="view = 1">进入开单阶段</button>
          </div>
        </section>

        <!-- 2 开单 -->
        <section v-if="view === 1 && order" class="panel" aria-labelledby="s2">
          <h3 id="s2">阶段 2 · 开立检查检验</h3>
          <p class="small">只选你认为本次就诊需要的项目。漏开必要项目和多开不必要项目都会计入对照。</p>
          <OrderItemPicker v-if="order.status === 'OPEN'" v-model="picks" :options="orderOptions" :disabled="busy" />
          <div v-if="order.status === 'OPEN'" class="actions">
            <button type="button" :disabled="busy" @click="saveDraft(2)">保存草稿</button>
            <button type="button" class="primary" :disabled="busy || !picks.length" @click="submit(2)">提交本阶段</button>
          </div>
          <template v-else-if="order.key">
            <OrderCompare :rows="orderRows" :score="order.score as OrderScore | null" />
            <p v-if="(order.key as OrderKey).note" class="small">教师说明：{{ (order.key as OrderKey).note }}</p>
            <p class="small">下一阶段按教师的开单给出结果，与你的选择无关。</p>
            <button v-if="!finished" type="button" class="primary" @click="view = 2">查看检查检验结果</button>
          </template>
        </section>

        <!-- 3 结果判断：切换阶段时只隐藏，未保存的所见判断不丢 -->
        <section v-if="result && resultContent" v-show="view === 2" class="result" aria-labelledby="s3">
          <h3 id="s3" class="stage-title">阶段 3 · 结果判断</h3>
          <FindingJudgePanel v-for="ex in resultContent.exams" :key="ex.firstIndex" :title="ex.itemName"
            :case-id="caseId" :sources="ex.sources" :findings="ex.findings" :first-index="ex.firstIndex"
            :quality-issues="ex.qualityIssues" :missing-information="ex.missingInformation"
            :answers="data.findingAnswers" :previewed-refs="data.previewedRefs" :answer-key="resultKey?.findings || null"
            :submitted="result.status === 'SUBMITTED'" :busy="busy" :save="saveFinding"
            @previewed="markPreviewed" @error="m => error = m" @dirty="n => dirtyFindings[ex.firstIndex] = n" />
          <section v-if="resultContent.labs.length" class="panel" aria-labelledby="s3-lab">
            <h3 id="s3-lab">检验结果：判断每项是否异常</h3>
            <LabResultTable v-model="labJudges" :blocks="resultContent.labs" :keys="resultKey?.labs" :disabled="result.status !== 'OPEN' || busy" />
          </section>
          <p v-if="!resultContent.exams.length && !resultContent.labs.length" class="panel small">教师的开单没有可展示的结果。</p>
          <div v-if="result.status === 'OPEN'" class="actions">
            <span class="small">所见已保存 {{ data.findingAnswers.length }} / {{ findingTotal }} 条 · 检验已判断 {{ labJudges.length }} / {{ labTotal }} 项</span>
            <button type="button" :disabled="busy" @click="saveDraft(3)">保存检验判断</button>
            <button type="button" class="primary" :disabled="busy || unsavedFindings > 0 || data.findingAnswers.length < findingTotal || labJudges.length < labTotal"
              @click="submit(3)">提交本阶段</button>
          </div>
          <div v-else class="actions"><button type="button" class="primary" @click="view = 3">查看总对照</button></div>
        </section>

        <!-- 4 对照 -->
        <section v-if="view === 3 && finished" class="panel" aria-labelledby="s4">
          <h3 id="s4">对照：你的答案与教师答案</h3>
          <ChallengeScore :score-rate="data.scoreRate" :points="data.points" :difficulty="data.difficulty" />
          <div class="scroll-x"><table class="summary">
            <thead><tr><th scope="col">阶段</th><th scope="col">你的答案</th><th scope="col">教师答案</th><th scope="col">结果</th></tr></thead>
            <tbody>
              <tr>
                <td>1 问诊</td><td>{{ (consult?.answer as ConsultAnswer | null)?.impression || '—' }}</td>
                <td>{{ (consult?.key as ConsultKey | null)?.impression || '—' }}</td>
                <td v-if="consultScore">关键问题 {{ consultScore.keyAsked }}/{{ consultScore.keyTotal }}<template v-if="missedKeyPrompts">，漏问：{{ missedKeyPrompts }}</template></td>
                <td v-else class="small">不评分，自行对照</td>
              </tr>
              <tr>
                <td>2 开单</td><td>{{ pickedNames || '—' }}</td><td>{{ requiredNames || '—' }}</td>
                <td>{{ orderScoreText }}</td>
              </tr>
              <tr>
                <td>3 结果判断</td><td colspan="2" class="small">逐条见阶段 3</td>
                <td>{{ resultScoreText }}</td>
              </tr>
            </tbody>
          </table></div>
          <template v-if="resultKey?.teacherFindings?.length">
            <h4>教师确认版所见</h4>
            <div v-for="ex in resultKey.teacherFindings" :key="ex.itemName">
              <p class="small">{{ ex.itemName }}</p>
              <ul><li v-for="(f, i) in ex.findings" :key="i"><strong>{{ f.structure }}</strong>：{{ f.description }}<template v-if="f.measurement">（{{ f.measurement }}）</template></li></ul>
            </div>
          </template>
          <p v-if="data.disagreementNote" class="small">教师说明：{{ data.disagreementNote }}</p>
        </section>
      </template>
    </template>

    <template #aside>
      <AiExplainPanel :case-id="caseId" :stage-no="aiStage" :submitted="stage(aiStage)?.status === 'SUBMITTED'"
        :stage-label="`阶段 ${aiStage} · ${STEP_TITLES[aiStage - 1]}`" />
    </template>
  </TrainingCaseShell>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import TrainingCaseShell from '@/components/training/TrainingCaseShell.vue'
import AiExplainPanel from '@/components/training/AiExplainPanel.vue'
import FreeConsultPanel from '@/components/training/FreeConsultPanel.vue'
import ConsultRecordCard from '@/components/training/ConsultRecordCard.vue'
import PatientDoctorDialogue from '@/components/training/PatientDoctorDialogue.vue'
import OrderItemPicker from '@/components/training/OrderItemPicker.vue'
import OrderCompare from '@/components/training/OrderCompare.vue'
import LabResultTable from '@/components/training/LabResultTable.vue'
import FindingJudgePanel from '@/components/training/FindingJudgePanel.vue'
import DifficultyStars from '@/components/training/DifficultyStars.vue'
import ChallengeScore from '@/components/training/ChallengeScore.vue'
import { guardUnsaved, sameLabs, useTrainingCase } from '@/composables/useTrainingCase'
import {
  askConsultQuestion, fetchStagedCase, reportTrainingEvent, saveStageAnswer, saveTrainingAnswer, startStagedAttempt, submitStage,
} from '@/composables/useTraining'
import { TRAINING_PROVENANCE_LABEL, TRAINING_TOPIC_LABEL, attemptStarted, groupLabel } from '@/types/training'
import type {
  ConsultAnswer, ConsultContent, ConsultKey, ConsultScore, LabJudge, OrderAnswer, OrderContent, OrderKey, OrderPick, OrderScore,
  ResultAnswer, ResultContent, ResultKeyView, ResultScore, StagedDetail, TrainingAnswerInput,
} from '@/types/training'

const STEP_TITLES = ['问诊', '开单', '结果判断', '对照']

const view = ref(0)
const impression = ref(''), picks = ref<OrderPick[]>([]), labJudges = ref<LabJudge[]>([])
const dirtyFindings = reactive<Record<number, number>>({})

const { caseId, data, loading, busy, error, apply, run, load, start, markPreviewed, confirmSubmit } = useTrainingCase<StagedDetail>({
  fetch: fetchStagedCase, start: startStagedAttempt,
  onApply: (next, _prev, focus) => {
    impression.value = (stage(1)?.answer as ConsultAnswer | null)?.impression || ''
    picks.value = [...((stage(2)?.answer as OrderAnswer | null)?.picks || [])]
    labJudges.value = [...((stage(3)?.answer as ResultAnswer | null)?.labs || [])]
    if (focus) view.value = next.attemptStatus === 'SUBMITTED' ? 3 : next.currentStage - 1
  },
})

const stage = (no: number) => data.value?.stages.find(s => s.stageNo === no)
const consult = computed(() => stage(1))
const order = computed(() => stage(2))
const result = computed(() => stage(3))
const finished = computed(() => data.value?.attemptStatus === 'SUBMITTED')
const orderOptions = computed(() => (order.value?.content as OrderContent | null)?.options || [])
const resultContent = computed(() => result.value?.content as ResultContent | null)
const resultKey = computed(() => result.value?.key as ResultKeyView | null)
const findingTotal = computed(() => (resultContent.value?.exams || []).reduce((n, e) => n + e.findings.length, 0))
const labTotal = computed(() => (resultContent.value?.labs || []).reduce((n, b) => n + b.metrics.length, 0))
const anySubmitted = computed(() => !!data.value?.stages.some(s => s.status === 'SUBMITTED'))
/**
 * The tutor follows the stage on screen (the summary step talks about stage 3); while that stage is still open
 * it falls back to the latest submitted stage, so the explanation stays visible.
 */
const aiStage = computed(() => {
  const onScreen = Math.min(view.value + 1, 3)
  if (stage(onScreen)?.status === 'SUBMITTED') return onScreen
  for (let no = onScreen - 1; no >= 1; no--) if (stage(no)?.status === 'SUBMITTED') return no
  return onScreen
})
const unsavedFindings = computed(() => Object.values(dirtyFindings).reduce((a, b) => a + b, 0))

const questions = computed(() => (consult.value?.content as ConsultContent | null)?.questions || [])
const askedIds = computed(() => (consult.value?.answer as ConsultAnswer | null)?.asked || [])
const realCase = computed(() => data.value?.provenanceType === 'AUTHORIZED_DEIDENTIFIED')
const interactiveConsult = computed(() => !realCase.value && questions.value.length > 0)
const impressionReady = computed(() => realCase.value ? impression.value.trim().length >= 30 : !!impression.value.trim())
const consultScore = computed(() => consult.value?.score as ConsultScore | null)
const missedKeyPrompts = computed(() => (consultScore.value?.missedKey || [])
  .map(id => questions.value.find(q => q.id === id)?.prompt || id).join('、'))

const nameOf = (code: string) => orderOptions.value.find(o => o.code === code)?.name || code
const orderRows = computed(() => {
  const key = order.value?.key as OrderKey | null
  const mine = (order.value?.answer as OrderAnswer | null)?.picks || []
  return (key?.items || [])
    .map(k => ({ code: k.code, name: nameOf(k.code), level: k.level, reason: k.reason, picked: mine.some(p => p.code === k.code), myReason: mine.find(p => p.code === k.code)?.reason || null }))
    .filter(r => r.picked || r.level !== 'UNNECESSARY')
})
const pickedNames = computed(() => ((order.value?.answer as OrderAnswer | null)?.picks || []).map(p => nameOf(p.code)).join('、'))
const requiredNames = computed(() => ((order.value?.key as OrderKey | null)?.items || []).filter(k => k.level === 'REQUIRED').map(k => nameOf(k.code)).join('、'))
const orderScoreText = computed(() => {
  const s = order.value?.score as OrderScore | null
  return s ? `必开 ${s.requiredHit}/${s.requiredTotal}，多开不必要 ${s.unnecessaryPicked.length} 项` : '—'
})
const resultScoreText = computed(() => {
  const s = result.value?.score as ResultScore | null
  return s ? `所见 ${s.findingMatched}/${s.findingTotal}，检验 ${s.labMatched}/${s.labTotal}` : '—'
})

function stepStatus(i: number) {
  if (i < 3) {
    const s = stage(i + 1)?.status
    return s === 'SUBMITTED' ? 'success' : s === 'OPEN' ? 'process' : 'wait'
  }
  return finished.value ? 'success' : 'wait'
}
function reachable(i: number) { return i < 3 ? stage(i + 1)?.status !== 'LOCKED' : finished.value }

/** Follow-up questions the last answer unlocked; the server only lists a question once one of its prerequisites was asked. */
const followUpIds = ref<string[]>([])
const followUps = computed(() => questions.value.filter(q => followUpIds.value.includes(q.id)))

// Asking keeps the impression the student is typing; the server only returns the saved draft.
function keepImpression(next: StagedDetail) {
  const typed = impression.value
  const before = new Set(questions.value.map(q => q.id))
  apply(next)
  impression.value = typed
  const added = questions.value.filter(q => !before.has(q.id)).map(q => q.id)
  // a new unlock replaces the hint; an answer that unlocked nothing keeps the still-unasked suggestions
  followUpIds.value = added.length ? added : followUpIds.value.filter(id => !askedIds.value.includes(id))
}
function ask(questionId: string) {
  return run(async () => { keepImpression(await askConsultQuestion(caseId, questionId)) })
}

function draftBody(no: number) {
  if (no === 1) return { impression: impression.value.trim() }
  if (no === 2) return { picks: picks.value.map(p => ({ code: p.code, reason: p.reason?.trim() || null })) }
  return { labs: labJudges.value }
}

function saveDraft(no: number) {
  return run(async () => { apply(await saveStageAnswer(caseId, no, draftBody(no))) })
}

async function submit(no: number) {
  if (!await confirmSubmit(`提交阶段 ${no}`)) return
  // The draft is saved in the same step so the server scores exactly what is on screen.
  await run(async () => {
    await saveStageAnswer(caseId, no, draftBody(no))
    apply(await submitStage(caseId, no))
    void reportTrainingEvent(caseId, 'KEY_VIEWED', undefined, { stage: no })
    if (no === 3) view.value = 3
  })
}

// Findings are stored one by one through the single-exam endpoint, which answers with the saved findings;
// patch them in place so unsaved lab judgements and the typed impression stay as they are.
function saveFinding(i: number, input: TrainingAnswerInput) {
  return run(async () => {
    const res = await saveTrainingAnswer(caseId, i, input)
    if (data.value) { data.value.findingAnswers = res.answers; data.value.previewedRefs = res.previewedRefs }
  })
}

/** Picks compared by value: the order does not matter and a blank reason counts as none. */
const pickKey = (ps: OrderPick[]) => JSON.stringify(ps.map(p => [p.code, p.reason?.trim() || '']).sort())
// Only the open stage can hold unsaved input; it is compared with the saved draft, so a reload or an ask does not count.
const unsaved = computed(() =>
  (consult.value?.status === 'OPEN' && impression.value.trim() !== ((consult.value.answer as ConsultAnswer | null)?.impression || '').trim())
  || (order.value?.status === 'OPEN' && pickKey(picks.value) !== pickKey((order.value.answer as OrderAnswer | null)?.picks || []))
  || (result.value?.status === 'OPEN' && (unsavedFindings.value > 0 || !sameLabs(labJudges.value, (result.value.answer as ResultAnswer | null)?.labs || []))))
guardUnsaved(() => unsaved.value)

onMounted(load)
</script>

<style scoped>
.small { margin: 0; font-size: 13px; color: var(--muted); }
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; display: flex; flex-direction: column; gap: 10px; }
.panel h3, .stage-title { margin: 0; font-size: 16px; }
.panel p { margin: 0; }
.result { display: flex; flex-direction: column; gap: 14px; }
/* 步骤条：每个阶段一个按钮，圆点之间用连线连起来；可以点击切换已解锁的阶段 */
.step-nav { display: flex; padding: 14px 8px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); }
.step-nav button { position: relative; flex: 1 1 0; min-width: 0; height: auto; padding: 4px 2px; border: 0; background: none;
  display: flex; flex-direction: column; align-items: center; gap: 6px; color: var(--muted); font-size: 14px; }
.step-nav button + button::before { content: ''; position: absolute; top: 18px; right: calc(50% + 22px); left: calc(-50% + 22px);
  height: 2px; border-radius: 1px; background: var(--border); }
.step-nav button.success + button::before { background: var(--accent); }
.step-nav .dot { position: relative; z-index: 1; display: grid; place-items: center; width: 28px; height: 28px; border-radius: 50%;
  border: 2px solid var(--border); background: var(--surface); font-weight: 600; font-size: 13px; font-variant-numeric: tabular-nums; }
.step-nav .label { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%; }
.step-nav button.success { color: var(--fg); }
.step-nav button.success .dot { border-color: var(--accent); background: var(--accent); color: #fff; }
.step-nav button.process { color: var(--accent); }
.step-nav button.process .dot { border-color: var(--accent); color: var(--accent); }
.step-nav button.on .label { font-weight: 700; color: var(--accent); }
.step-nav button.on .dot { box-shadow: 0 0 0 4px var(--accent-soft); }
.step-nav button:hover:not(:disabled) .label { color: var(--accent); }
.step-nav button:disabled { opacity: 1; color: var(--muted); }
.step-nav button:disabled .dot { color: var(--muted); }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
@media (max-width: 640px) {
  .step-nav { padding: 10px 4px; }
  .step-nav button { font-size: 12px; }
  .step-nav .dot { width: 24px; height: 24px; font-size: 12px; }
  .step-nav button + button::before { top: 16px; right: calc(50% + 16px); left: calc(-50% + 16px); }
}
.field { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
textarea { font: inherit; font-size: 14px; padding: 6px 8px; border: 1px solid var(--border); border-radius: var(--radius-sm); resize: vertical; color: var(--fg); background: var(--surface); }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:focus-visible, textarea:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.actions { display: flex; justify-content: flex-end; align-items: center; gap: 10px; flex-wrap: wrap; }
.key { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--accent-soft); display: flex; flex-direction: column; gap: 6px; align-items: flex-start; }
.summary { width: 100%; border-collapse: collapse; font-size: 13px; }
.summary th, .summary td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--border); vertical-align: top; }
h4 { margin: 6px 0 0; font-size: 14px; }
ul { margin: 4px 0 0; padding-left: 18px; font-size: 14px; line-height: 1.8; }
.scroll-x { overflow-x: auto; }
.summary { min-width: 520px; }
.missed { color: var(--danger); font-size: 13px; }
.follow { display: flex; flex-direction: column; gap: 6px; padding: 8px 10px; border: 1px dashed var(--accent); border-radius: var(--radius-sm); }
.follow ul { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 6px; }
.follow .ask { height: auto; min-height: 28px; padding: 2px 10px; border: 1px solid var(--accent); border-radius: var(--radius-sm); background: var(--surface); color: var(--accent); text-align: left; font: inherit; font-size: 14px; }
.real-challenge { display: flex; flex-direction: column; gap: 3px; padding: 10px 12px; border-left: 3px solid var(--accent); background: var(--accent-soft); font-size: 13px; line-height: 1.6; }
.real-challenge strong { color: var(--accent); }
</style>
