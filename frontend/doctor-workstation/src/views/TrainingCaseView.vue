<template>
  <TrainingCaseShell :track="data?.track" :code="data?.caseCode" :title="data?.title" :ready="!!data" :loading="loading" :error="error"
    :has-aside="submitted" @retry="load">
    <template v-if="data" #meta>
      <p class="meta">{{ TRAINING_TRACK_LABEL[data.track] }}<template v-if="data.group"> · {{ groupLabel(data.track, data.group) }}</template> · <DifficultyStars :value="data.difficulty" /> · {{ data.aiFindings.length }} 条 AI 所见 · 来源类型：{{ data.provenanceType ? TRAINING_PROVENANCE_LABEL[data.provenanceType] : '未注明' }}</p>
      <p v-if="data.topic" class="meta">所属系统：{{ TRAINING_TOPIC_LABEL[data.topic] }}</p>
    </template>

    <template v-if="data">
      <div v-if="!attemptStarted(data.attemptStatus)" class="start">
        <p>开始后将记录作答过程。每条所见须先查看其来源原图再判断；提交后不能修改。</p>
        <button type="button" class="primary" :disabled="busy" @click="start">开始作答</button>
      </div>

      <template v-else>
        <FindingJudgePanel :case-id="caseId" :sources="data.sources" :findings="data.aiFindings"
          :quality-issues="data.qualityIssues" :missing-information="data.missingInformation"
          :answers="data.answers" :previewed-refs="data.previewedRefs" :answer-key="data.answerKey"
          :submitted="submitted" :busy="busy" :save="save"
          @previewed="markPreviewed" @error="m => error = m" @dirty="n => dirtyCount = n" />

        <div v-if="!submitted" class="submit-row">
          <span class="small">已保存 {{ data.answers.length }} / {{ data.aiFindings.length }} 条</span>
          <button type="button" class="primary" :disabled="busy || dirtyCount > 0 || data.answers.length < data.aiFindings.length" @click="submit">提交作答</button>
        </div>

        <ChallengeScore v-if="submitted" :score-rate="data.scoreRate" :points="data.points" :difficulty="data.difficulty" />
        <section v-if="submitted" class="panel reveal" aria-labelledby="t-title">
          <h3 id="t-title">教师确认版所见</h3>
          <ul>
            <li v-for="(f, i) in data.teacherFindings || []" :key="i">
              <strong>{{ f.structure }}</strong>：{{ f.description }}<template v-if="f.measurement">（{{ f.measurement }}）</template>
            </li>
          </ul>
          <p v-if="data.disagreementNote" class="note">教师说明：{{ data.disagreementNote }}</p>
        </section>
      </template>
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
import FindingJudgePanel from '@/components/training/FindingJudgePanel.vue'
import DifficultyStars from '@/components/training/DifficultyStars.vue'
import ChallengeScore from '@/components/training/ChallengeScore.vue'
import { guardUnsaved, useTrainingCase } from '@/composables/useTrainingCase'
import { fetchTrainingCase, reportTrainingEvent, saveTrainingAnswer, startTrainingAttempt, submitTrainingAttempt } from '@/composables/useTraining'
import { TRAINING_PROVENANCE_LABEL, TRAINING_TOPIC_LABEL, TRAINING_TRACK_LABEL, attemptStarted, groupLabel } from '@/types/training'
import type { TrainingAnswerInput, TrainingCaseDetail } from '@/types/training'

const dirtyCount = ref(0)
const { caseId, data, loading, busy, error, apply, run, load, start, markPreviewed, confirmSubmit } = useTrainingCase<TrainingCaseDetail>({
  fetch: fetchTrainingCase, start: startTrainingAttempt,
  // The key becomes visible with this response; a page opened after submitting does not count again.
  onApply: (next, prev) => {
    if (prev && prev.attemptStatus !== 'SUBMITTED' && next.attemptStatus === 'SUBMITTED' && next.answerKey) void reportTrainingEvent(caseId, 'KEY_VIEWED')
  },
})

const submitted = computed(() => data.value?.attemptStatus === 'SUBMITTED')

function save(i: number, input: TrainingAnswerInput) {
  return run(async () => { apply(await saveTrainingAnswer(caseId, i, input)) })
}

async function submit() {
  if (!await confirmSubmit('提交作答')) return
  await run(async () => { apply(await submitTrainingAttempt(caseId)) })
}

// FindingJudgePanel reports the decisions changed since their last save; nothing is editable after submitting.
guardUnsaved(() => !submitted.value && dirtyCount.value > 0)

onMounted(load)
</script>

<style scoped>
.small { margin: 0; font-size: 13px; color: var(--muted); }
.panel, .start { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; }
.start p { margin: 0 0 10px; }
.panel h3 { margin: 0 0 10px; font-size: 16px; }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.note { margin: 8px 0 0; font-size: 13px; color: var(--muted); }
.submit-row { display: flex; justify-content: flex-end; align-items: center; gap: 12px; flex-wrap: wrap; }
.reveal ul { margin: 0; padding-left: 18px; font-size: 14px; line-height: 1.8; }
</style>
