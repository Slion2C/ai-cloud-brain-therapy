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
            :class="[stepStatus(i), { on: view === i }]" :disabled="!reachable(i) || busy" @click="changeView(i)">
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
            <strong>提交本阶段的格式</strong>
            <span>下面三项都要填写，每一项至少 2 个字。填完才能提交。</span>
          </div>
          <div v-if="consult.status === 'OPEN' && followUps.length" class="follow" aria-live="polite">
            <p class="small">患者的回答里有新线索，可以接着问：</p>
            <ul>
              <li v-for="q in followUps" :key="q.id">
                <button type="button" class="ask" :disabled="busy || askedIds.includes(q.id)" @click="ask(q.id)">{{ q.prompt }}</button>
              </li>
            </ul>
          </div>
          <div v-if="realCase" class="real-parts">
            <label class="field">首要诊断
              <input v-model="primaryDx" maxlength="200" :disabled="consult.status !== 'OPEN' || busy" placeholder="例如：急性脑梗死" />
            </label>
            <label class="field">鉴别诊断
              <input v-model="differentialDx" maxlength="200" :disabled="consult.status !== 'OPEN' || busy" placeholder="例如：脑出血、低血糖" />
            </label>
            <label class="field">下一步检查或处理计划
              <textarea v-model="nextPlan" rows="2" maxlength="300" :disabled="consult.status !== 'OPEN' || busy" placeholder="例如：完善头颅 CT，监测血压和肢体肌力" />
            </label>
            <p v-if="consult.status === 'OPEN'" class="format-count" :class="{ ready: impressionReady }" aria-live="polite">
              {{ impressionReady ? '三项都已填写，可以提交。' : `还需要填写：${missingRealParts.join('、')}` }}
            </p>
          </div>
          <label v-else class="field">你的初步判断
            <textarea v-model="impression" rows="3" maxlength="500" :disabled="consult.status !== 'OPEN' || busy"
              :placeholder="questions.length ? '问诊和查体后，写下初步诊断或需要鉴别的方向' : '根据问诊记录写下初步诊断或需要鉴别的方向'" />
          </label>
          <TrainingReasoningEditor v-if="realCase && learningEnabled" :case-id="caseId" :stage-no="1" :source-text="currentImpression()" :submitted="consult.status === 'SUBMITTED'" :disabled="busy" :prepare="() => prepareReasoning(1)" @dirty="learningDirty.initial = $event" />
          <div v-if="consult.status === 'OPEN'" class="actions">
            <button type="button" :disabled="busy" @click="saveDraft(1)">保存草稿</button>
            <button type="button" class="primary" :disabled="busy || !impressionReady || (interactiveConsult && !askedIds.length)"
              :title="submitStageTitle(1)" @click="submit(1)">提交本阶段</button>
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
            :submitted="result.status === 'SUBMITTED'" :reading-only="realCase" :busy="busy" :save="saveFinding"
            @previewed="markPreviewed" @error="m => error = m" @dirty="n => dirtyFindings[ex.firstIndex] = n" />
          <section v-if="resultContent.labs.length" class="panel" aria-labelledby="s3-lab">
            <h3 id="s3-lab">{{ realCase ? '检验结果' : '检验结果：判断每项是否异常' }}</h3>
            <LabResultTable v-model="labJudges" :blocks="resultContent.labs" :reading-only="realCase" :keys="realCase ? null : resultKey?.labs" :disabled="result.status !== 'OPEN' || busy" />
          </section>
          <p v-if="!resultContent.exams.length && !resultContent.labs.length" class="panel small">教师的开单没有可展示的结果。</p>
          <section v-if="realCase" class="panel synthesis" aria-labelledby="s3-summary">
            <h3 id="s3-summary">综合分析与可能病症</h3>
            <p class="small">结合具体数值、症状查体和初步判断，说明可能病症、支持依据、尚缺的证据及下一步评估。</p>
            <details class="prior-context">
              <summary>回顾症状与初步判断</summary>
              <p>{{ (consult?.content as ConsultContent | null)?.chiefComplaint }}</p>
              <p>{{ (consult?.content as ConsultContent | null)?.physicalExam }}</p>
              <p class="prose"><strong>你的初步判断：</strong>{{ (consult?.answer as ConsultAnswer | null)?.impression || '—' }}</p>
              <p><strong>教师初步判断：</strong>{{ (consult?.key as ConsultKey | null)?.impression || '—' }}</p>
            </details>
            <template v-if="result.status === 'OPEN'">
              <div class="actions">
                <button type="button" :disabled="busy" @click="generateSummary">{{ busy ? '处理中…' : '生成综合总结草稿' }}</button>
              </div>
              <label class="field">你的结果判断总结
                <textarea v-model="resultSummary" rows="12" maxlength="3000" :disabled="busy"
                  placeholder="关键结果与意义：引用具体数值和单位。
可能病症及依据：结合症状和前面的初步判断。
尚不能确定的事项：说明缺失结果和需要鉴别的方向。
下一步评估：列出需要补充的证据。" />
              </label>
              <p class="small" aria-live="polite">{{ resultSummary.trim().length }} / 3000 字，至少 20 字。生成的草稿可修改，核对后保存或提交。</p>
              <p v-if="summaryGenerated" class="small" role="status">草稿已生成，请核对数值和依据。AI 内容仅供学习参考。</p>
            </template>
            <p v-else class="prose">{{ resultSummary || '此前已提交逐项判断，可结合本阶段结果复盘。' }}</p>
            <p class="small">综合总结供教师复核与自行复盘；本题自动得分来自开单阶段。</p>
          </section>
          <TrainingReasoningEditor v-if="realCase && learningEnabled" :case-id="caseId" :stage-no="3" :source-text="resultSummary" :submitted="result.status === 'SUBMITTED'" :disabled="busy" :prepare="() => prepareReasoning(3)" @dirty="learningDirty.result = $event" />
          <div v-if="result.status === 'OPEN' && realCase" class="actions">
            <button type="button" :disabled="busy" @click="saveDraft(3)">保存总结草稿</button>
            <button type="button" class="primary" :disabled="busy || resultSummary.trim().length < 20" @click="submit(3)">提交本阶段</button>
          </div>
          <div v-else-if="result.status === 'OPEN'" class="actions">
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
          <div class="compare-legend" aria-label="对照标注说明"><span class="literal">文字不同：仅提示表述差异</span><span class="flagged">漏开、多开或 AI 引用的待核验问题</span><span class="uncertain">证据不足</span></div>
          <ChallengeScore :score-rate="data.scoreRate" :points="data.points" :difficulty="data.difficulty" />
          <div class="scroll-x"><table class="summary">
            <thead><tr><th scope="col">阶段</th><th scope="col">你的答案</th><th scope="col">教师答案</th><th scope="col">结果</th></tr></thead>
            <tbody>
              <tr>
                <td>1 问诊</td><td><TextDifference :text="(consult?.answer as ConsultAnswer | null)?.impression || ''" :other="(consult?.key as ConsultKey | null)?.impression || ''" /></td>
                <td><TextDifference :text="(consult?.key as ConsultKey | null)?.impression || ''" :other="(consult?.answer as ConsultAnswer | null)?.impression || ''" /></td>
                <td v-if="consultScore">关键问题 {{ consultScore.keyAsked }}/{{ consultScore.keyTotal }}<template v-if="missedKeyPrompts">，漏问：{{ missedKeyPrompts }}</template></td>
                <td v-else class="small">不评分，自行对照</td>
              </tr>
              <tr>
                <td>2 开单</td><td><span v-for="p in comparedPicks" :key="p.code" class="order-chip" :class="{ difference: p.extra }">{{ p.name }}<small v-if="p.extra"> · 多开</small></span><span v-if="!comparedPicks.length">—</span></td>
                <td><span v-for="p in comparedRequired" :key="p.code" class="order-chip" :class="{ difference: p.missing }">{{ p.name }}<small v-if="p.missing"> · 漏开</small></span><span v-if="!comparedRequired.length">—</span></td>
                <td>{{ orderScoreText }}</td>
              </tr>
              <tr>
                <td>3 结果判断</td><td colspan="2" :class="realCase ? 'prose' : 'small'">{{ realCase ? (resultSummary || '此前已提交逐项判断，见阶段 3') : '逐条见阶段 3' }}</td>
                <td>{{ resultScoreText }}</td>
              </tr>
            </tbody>
          </table></div>
          <TrainingResultReview v-if="realCase" :case-id="caseId" />
          <TrainingLearningRevisions v-if="realCase && learningEnabled" :case-id="caseId" @dirty="learningDirty.revision = $event" />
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
      <AiExplainPanel v-if="!realCase || view < 2" :case-id="caseId" :stage-no="aiStage" :submitted="stage(aiStage)?.status === 'SUBMITTED'"
        :stage-label="`阶段 ${aiStage} · ${STEP_TITLES[aiStage - 1]}`" />
      <section v-else class="panel">
        <h3>综合判断提示</h3>
        <p class="small">先回顾症状和初步判断，再引用检查数值说明可能病症。生成草稿后可补充或修正依据。</p>
        <p class="small">资料不足时，写明尚不能确定什么，以及还需要哪些检查。综合总结由教师复核。</p>
      </section>
    </template>
  </TrainingCaseShell>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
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
import TrainingResultReview from '@/components/training/TrainingResultReview.vue'
import TrainingReasoningEditor from '@/components/training/TrainingReasoningEditor.vue'
import TrainingLearningRevisions from '@/components/training/TrainingLearningRevisions.vue'
import TextDifference from '@/components/training/TextDifference.vue'
import { guardUnsaved, sameLabs, useTrainingCase } from '@/composables/useTrainingCase'
import {
  askConsultQuestion, fetchLearningCapability, fetchStagedCase, generateResultSynthesis, reportTrainingEvent, saveStageAnswer, saveTrainingAnswer, startStagedAttempt, submitStage,
} from '@/composables/useTraining'
import { TRAINING_PROVENANCE_LABEL, TRAINING_TOPIC_LABEL, attemptStarted, groupLabel } from '@/types/training'
import type {
  ConsultAnswer, ConsultContent, ConsultKey, ConsultScore, LabJudge, OrderAnswer, OrderContent, OrderKey, OrderPick, OrderScore,
  ResultAnswer, ResultContent, ResultKeyView, ResultScore, StagedDetail, TrainingAnswerInput,
} from '@/types/training'

const STEP_TITLES = ['问诊', '开单', '结果判断', '对照']

const view = ref(0)
const learningEnabled = ref(false)
const learningDirty = reactive({ initial: false, result: false, revision: false })
const hasLearningChanges = computed(() => Object.values(learningDirty).some(Boolean))
const impression = ref(''), primaryDx = ref(''), differentialDx = ref(''), nextPlan = ref('')
const picks = ref<OrderPick[]>([]), labJudges = ref<LabJudge[]>([])
const dirtyFindings = reactive<Record<number, number>>({})
const resultSummary = ref(''), summaryGenerated = ref(false)

const { caseId, data, loading, busy, error, apply, run, load, start, markPreviewed, confirmSubmit } = useTrainingCase<StagedDetail>({
  fetch: fetchStagedCase, start: startStagedAttempt,
  onApply: (next, _prev, focus) => {
    loadImpression((stage(1)?.answer as ConsultAnswer | null)?.impression || '')
    picks.value = [...((stage(2)?.answer as OrderAnswer | null)?.picks || [])]
    labJudges.value = [...((stage(3)?.answer as ResultAnswer | null)?.labs || [])]
    resultSummary.value = (stage(3)?.answer as ResultAnswer | null)?.summary || ''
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
watch(realCase, async enabled => {
  learningEnabled.value = false
  if (enabled) {
    try { learningEnabled.value = (await fetchLearningCapability(caseId)).enabled } catch { /* Existing practice remains available. */ }
  }
}, { immediate: true })
const interactiveConsult = computed(() => !realCase.value && questions.value.length > 0)
const REAL_PARTS = [
  ['首要诊断', primaryDx],
  ['鉴别诊断', differentialDx],
  ['下一步', nextPlan],
] as const
function partBody(text: string, label: string) {
  const lines = text.split(/\r?\n/)
  const start = lines.findIndex(item => item.trim().startsWith(`${label}：`) || item.trim().startsWith(`${label}:`))
  if (start < 0) return ''
  const first = lines[start].trim().slice(label.length + 1)
  const rest = lines.slice(start + 1)
  const end = rest.findIndex(item => REAL_PARTS.some(([part]) => item.trim().startsWith(`${part}：`) || item.trim().startsWith(`${part}:`)))
  return [first, ...rest.slice(0, end < 0 ? rest.length : end)].join('\n').trim()
}
function loadImpression(text: string) {
  if (data.value?.provenanceType === 'AUTHORIZED_DEIDENTIFIED') {
    const primary = partBody(text, '首要诊断')
    const differential = partBody(text, '鉴别诊断')
    const plan = partBody(text, '下一步')
    if (primary || differential || plan) {
      primaryDx.value = primary
      differentialDx.value = differential
      nextPlan.value = plan
    } else {
      primaryDx.value = text.trim()
      differentialDx.value = ''
      nextPlan.value = ''
    }
    impression.value = composeRealImpression()
    return
  }
  impression.value = text
}
function composeRealImpression() {
  return REAL_PARTS.map(([label, field]) => `${label}：${field.value.trim()}`).join('\n')
}
const missingRealParts = computed(() => REAL_PARTS.filter(([, field]) => field.value.trim().length < 2).map(([label]) => label))
const impressionReady = computed(() => realCase.value ? missingRealParts.value.length === 0 : !!impression.value.trim())
function currentImpression() {
  if (!realCase.value) return impression.value.trim()
  return REAL_PARTS.some(([, field]) => field.value.trim()) ? composeRealImpression() : ''
}
function submitStageTitle(no: number) {
  if (no !== 1 || !realCase.value || impressionReady.value) return undefined
  return `还需要填写：${missingRealParts.value.join('、')}。每一项至少 2 个字。`
}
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
const comparedPicks = computed(() => ((order.value?.answer as OrderAnswer | null)?.picks || []).map(p => ({ code: p.code, name: nameOf(p.code), extra: ((order.value?.key as OrderKey | null)?.items || []).some(k => k.code === p.code && k.level === 'UNNECESSARY') })))
const comparedRequired = computed(() => ((order.value?.key as OrderKey | null)?.items || []).filter(k => k.level === 'REQUIRED').map(k => ({ code: k.code, name: nameOf(k.code), missing: !((order.value?.answer as OrderAnswer | null)?.picks || []).some(p => p.code === k.code) })))
const requiredNames = computed(() => ((order.value?.key as OrderKey | null)?.items || []).filter(k => k.level === 'REQUIRED').map(k => nameOf(k.code)).join('、'))
const orderScoreText = computed(() => {
  const s = order.value?.score as OrderScore | null
  return s ? `必开 ${s.requiredHit}/${s.requiredTotal}，多开不必要 ${s.unnecessaryPicked.length} 项` : '—'
})
const resultScoreText = computed(() => {
  const s = result.value?.score as ResultScore | null
  if (s?.assessment === 'UNSCORABLE') return '综合总结已提交，待教师复核'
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
  const typed = currentImpression()
  const parts = { primary: primaryDx.value, differential: differentialDx.value, plan: nextPlan.value }
  const before = new Set(questions.value.map(q => q.id))
  apply(next)
  impression.value = typed
  primaryDx.value = parts.primary
  differentialDx.value = parts.differential
  nextPlan.value = parts.plan
  const added = questions.value.filter(q => !before.has(q.id)).map(q => q.id)
  // a new unlock replaces the hint; an answer that unlocked nothing keeps the still-unasked suggestions
  followUpIds.value = added.length ? added : followUpIds.value.filter(id => !askedIds.value.includes(id))
}
function ask(questionId: string) {
  return run(async () => { keepImpression(await askConsultQuestion(caseId, questionId)) })
}

function draftBody(no: number) {
  if (no === 1) return { impression: currentImpression() }
  if (no === 2) return { picks: picks.value.map(p => ({ code: p.code, reason: p.reason?.trim() || null })) }
  return realCase.value ? { labs: labJudges.value, summary: resultSummary.value.trim() } : { labs: labJudges.value }
}

function saveDraft(no: number) {
  return run(async () => { apply(await saveStageAnswer(caseId, no, draftBody(no))) })
}

async function prepareReasoning(no: number) {
  if (stage(no)?.status !== 'OPEN') return
  const saved = await run(async () => { apply(await saveStageAnswer(caseId, no, draftBody(no))) })
  if (!saved) throw new Error('正文尚未保存，请稍后重试。')
}
async function changeView(next: number) {
  if (hasLearningChanges.value) {
    try { await ElMessageBox.confirm('学习记录有未保存的修改，确定切换阶段吗？', '切换阶段', { confirmButtonText: '切换', cancelButtonText: '继续编辑' }) } catch { return }
  }
  view.value = next
}

async function generateSummary() {
  if (resultSummary.value.trim()) {
    try {
      await ElMessageBox.confirm('生成后将替换当前总结，请先确认已保留需要的内容。', '重新生成总结', { confirmButtonText: '重新生成', cancelButtonText: '保留当前内容' })
    } catch { return }
  }
  await run(async () => {
    const generated = await generateResultSynthesis(caseId)
    resultSummary.value = generated.summary
    summaryGenerated.value = true
  })
}

async function submit(no: number) {
  if (hasLearningChanges.value) { error.value = '请先保存或确认修改过的依据整理。'; return }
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
  (consult.value?.status === 'OPEN' && currentImpression() !== ((consult.value.answer as ConsultAnswer | null)?.impression || '').trim())
  || (order.value?.status === 'OPEN' && pickKey(picks.value) !== pickKey((order.value.answer as OrderAnswer | null)?.picks || []))
  || (result.value?.status === 'OPEN' && (realCase.value
    ? resultSummary.value.trim() !== ((result.value.answer as ResultAnswer | null)?.summary || '').trim()
    : unsavedFindings.value > 0 || !sameLabs(labJudges.value, (result.value.answer as ResultAnswer | null)?.labs || []))))
guardUnsaved(() => unsaved.value || hasLearningChanges.value)

onMounted(load)
</script>

<style scoped>
.small { margin: 0; font-size: 13px; color: var(--muted); }
.compare-legend { display: flex; flex-wrap: wrap; gap: 8px 14px; font-size: 11px; color: var(--muted); }
.compare-legend span::before { content: ''; display: inline-block; width: 7px; height: 7px; margin-right: 5px; border-radius: 50%; vertical-align: 1px; background: #9aa7a0; }
.compare-legend .flagged::before { background: var(--danger, #b42318); }
.compare-legend .uncertain::before { background: #bd8a29; }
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
.real-challenge ol { margin: 4px 0 0; padding-left: 1.2em; }
.format-count { margin: 4px 0 0; font-size: 13px; color: var(--warning, #9a6700); }
.format-count.ready { color: var(--success, #21663c); }
.real-parts { display: flex; flex-direction: column; gap: 8px; margin-top: 8px; }
.real-parts input, .real-parts textarea { width: 100%; }
.prose { white-space: pre-wrap; line-height: 1.8; overflow-wrap: anywhere; }
.prior-context { padding: 10px 12px; background: var(--accent-soft); border-radius: var(--radius-sm); }
.prior-context summary { cursor: pointer; font-size: 13px; font-weight: 600; }
.prior-context p { margin-top: 8px; font-size: 13px; line-height: 1.7; }
.synthesis textarea { line-height: 1.8; }
.order-chip { display: inline-block; margin: 2px 5px 2px 0; padding: 3px 7px; border-radius: 5px; background: var(--accent-soft); }
.order-chip.difference { color: var(--danger, #b42318); background: #fff1f0; border: 1px solid #f4c4bd; }
</style>
