<template>
  <TrainingCaseShell :track="data?.track ?? 'LAB'" :code="data?.caseCode" :title="data?.title" :ready="!!data" :loading="loading" :error="error"
    :has-aside="submitted" @retry="load">
    <template v-if="data" #meta>
      <p class="meta">检验判读 · {{ groupLabel(data.track, data.group) || '其他' }} · <DifficultyStars :value="data.difficulty" /> ·
        来源类型：{{ data.provenanceType ? TRAINING_PROVENANCE_LABEL[data.provenanceType] : '未注明' }}</p>
      <p v-if="data.topic" class="meta">所属系统：{{ TRAINING_TOPIC_LABEL[data.topic] }}</p>
    </template>

    <template v-if="data">
      <div v-if="!attemptStarted(data.attemptStatus)" class="panel">
        <p>只给一份检验报告。按步骤作答：先找关键异常，再归类、推算或判断下一步，你的选择会决定接下来看到哪些结果。</p>
        <p class="small">每一步确认后不能修改；难度越高，参考范围越晚显示。全部步骤完成后提交，显示教师说明。</p>
        <button type="button" class="primary" :disabled="busy" @click="start">开始作答</button>
      </div>

      <section v-else-if="lab && reading" class="panel" aria-labelledby="lab-title">
        <h3 id="lab-title">检验报告</h3>
        <p class="scene">
          <span class="chip">{{ reading.gender || '性别未注明' }}</span><span v-if="reading.age != null" class="chip">{{ reading.age }} 岁</span>
          <span v-if="reading.context" class="ctx">{{ reading.context }}</span>
        </p>
        <LabScriptPlayer :view="reading" :busy="busy || lab.status !== 'OPEN'" @step="step" @dirty="d => scriptDirty = d" />
        <div v-if="lab.status === 'OPEN'" class="actions">
          <span class="small">已完成 {{ reading.steps.length }} / {{ reading.total }} 步</span>
          <button type="button" class="primary" :disabled="busy || !!reading.current" @click="submit">提交</button>
        </div>
        <template v-else>
          <p v-if="readingScore"><strong>满分步骤 {{ readingScore.steps.filter(x => x.rate >= 1).length }} / {{ readingScore.steps.length }}</strong></p>
          <p v-if="key?.note" class="small">教师说明：{{ key.note }}</p>
          <ChallengeScore :score-rate="data.scoreRate" :points="data.points" :difficulty="data.difficulty" />
        </template>
      </section>

      <section v-else-if="lab && content" class="panel" aria-labelledby="lab-title">
        <h3 id="lab-title">检验报告</h3>
        <p class="scene">
          <span class="chip">{{ content.gender || '性别未注明' }}</span><span v-if="content.age != null" class="chip">{{ content.age }} 岁</span>
          <span v-if="content.context" class="ctx">{{ content.context }}</span>
        </p>
        <LabResultTable v-model="judges" :blocks="content.labs" :keys="key?.labs" :disabled="lab.status !== 'OPEN' || busy" />
        <div v-if="lab.status === 'OPEN'" class="actions">
          <span class="small">已判断 {{ judges.length }} / {{ total }} 项</span>
          <button type="button" :disabled="busy" @click="saveDraft">保存草稿</button>
          <button type="button" class="primary" :disabled="busy || judges.length < total" @click="submit">提交</button>
        </div>
        <template v-else>
          <p v-if="score"><strong>判断一致 {{ score.labMatched }} / {{ score.labTotal }} 项</strong></p>
          <p v-if="key?.note" class="small">教师说明：{{ key.note }}</p>
          <ChallengeScore :score-rate="data.scoreRate" :points="data.points" :difficulty="data.difficulty" />
        </template>
      </section>
    </template>

    <template #aside>
      <AiExplainPanel :case-id="caseId" :stage-no="null" :submitted="submitted" />
    </template>
  </TrainingCaseShell>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import TrainingCaseShell from '@/components/training/TrainingCaseShell.vue'
import AiExplainPanel from '@/components/training/AiExplainPanel.vue'
import LabResultTable from '@/components/training/LabResultTable.vue'
import LabScriptPlayer from '@/components/training/LabScriptPlayer.vue'
import DifficultyStars from '@/components/training/DifficultyStars.vue'
import ChallengeScore from '@/components/training/ChallengeScore.vue'
import { guardUnsaved, sameLabs, useTrainingCase } from '@/composables/useTrainingCase'
import { fetchStagedCase, reportTrainingEvent, saveStageAnswer, startStagedAttempt, stepLabReading, submitStage } from '@/composables/useTraining'
import { TRAINING_PROVENANCE_LABEL, TRAINING_TOPIC_LABEL, attemptStarted, groupLabel, isReadingView } from '@/types/training'
import type { LabJudge, ReadingContent, ReadingKey, ReadingScore, ReadingView, ResultAnswer, ResultScore, StagedDetail, StepChoice } from '@/types/training'

const judges = ref<LabJudge[]>([])
const scriptDirty = ref(false)
const { caseId, data, loading, busy, error, apply, run, load, start, confirmSubmit } = useTrainingCase<StagedDetail>({
  fetch: fetchStagedCase, start: startStagedAttempt,
  onApply: next => { judges.value = [...((next.stages.find(s => s.stageNo === 1)?.answer as ResultAnswer | null)?.labs || [])] },
})

const lab = computed(() => data.value?.stages.find(s => s.stageNo === 1))
/** Scripted cases come as the server-built step view; anything else is the legacy per-metric reading. */
const reading = computed(() => isReadingView(lab.value?.content) ? lab.value!.content as ReadingView : null)
const readingScore = computed(() => reading.value ? lab.value?.score as ReadingScore | null : null)
const content = computed(() => reading.value ? null : lab.value?.content as ReadingContent | null)
const key = computed(() => lab.value?.key as ReadingKey | null)
const score = computed(() => lab.value?.score as ResultScore | null)
const total = computed(() => (content.value?.labs || []).reduce((n, b) => n + b.metrics.length, 0))
const submitted = computed(() => lab.value?.status === 'SUBMITTED')

function saveDraft() {
  return run(async () => { apply(await saveStageAnswer(caseId, 1, { labs: judges.value })) })
}

function step(choice: StepChoice) {
  return run(async () => { apply(await stepLabReading(caseId, choice)) })
}

async function submit() {
  if (!await confirmSubmit('提交检验判读')) return
  // Legacy: save first so the server scores exactly what is on screen; scripted steps are already stored.
  await run(async () => {
    if (!reading.value) await saveStageAnswer(caseId, 1, { labs: judges.value })
    apply(await submitStage(caseId, 1))
    void reportTrainingEvent(caseId, 'KEY_VIEWED', undefined, { stage: 1 })
  })
}

// Legacy readings compare the judgements with the saved draft; scripted ones only hold the unsent choice of the current step.
guardUnsaved(() => lab.value?.status === 'OPEN'
  && (reading.value ? scriptDirty.value : !sameLabs(judges.value, (lab.value.answer as ResultAnswer | null)?.labs || [])))

onMounted(load)
</script>

<style scoped>
.small { margin: 0; font-size: 13px; color: var(--muted); }
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; display: flex; flex-direction: column; gap: 10px; }
.panel h3 { margin: 0; font-size: 16px; }
.panel p { margin: 0; }
.scene { font-size: 14px; display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
.chip { padding: 1px 10px; border-radius: 999px; background: var(--accent-soft); color: var(--accent); font-size: 13px; font-weight: 500; }
.ctx { color: var(--muted); overflow-wrap: anywhere; }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; align-self: flex-start; }
.actions button.primary { align-self: auto; }
button:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.actions { display: flex; justify-content: flex-end; align-items: center; gap: 10px; flex-wrap: wrap; }
</style>
