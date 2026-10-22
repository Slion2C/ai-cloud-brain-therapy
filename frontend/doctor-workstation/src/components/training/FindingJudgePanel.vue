<template>
  <div class="judge">
    <section class="panel" :aria-labelledby="`src-${uid}`">
      <h3 :id="`src-${uid}`">{{ title ? `${title} · 检查资料` : '检查资料' }}</h3>
      <ul class="sources">
        <li v-for="s in sources" :key="s.ref">
          <span>{{ s.ref }} · {{ s.organ || '—' }} · {{ s.view || '—' }}</span>
          <button type="button" @click="openPreview(s.ref)">查看原图</button>
          <span v-if="previewed.has(s.ref)" class="seen">已查看</span>
        </li>
      </ul>
      <p v-if="qualityIssues.length" class="note">AI 质量提示：{{ qualityIssues.join('；') }}</p>
      <p v-if="missingInformation.length" class="note">AI 标注的缺失资料：{{ missingInformation.join('；') }}</p>
    </section>

    <section v-if="findings.length && !readingOnly" class="panel" :aria-labelledby="`f-${uid}`">
      <h3 :id="`f-${uid}`">逐条判断 AI 所见</h3>
      <article v-for="(f, n) in findings" :key="firstIndex + n" class="finding" :class="resultClass(firstIndex + n)">
        <template v-for="i in [firstIndex + n]" :key="i">
          <header>
            <strong>第 {{ i + 1 }} 条 · {{ f.structure }}</strong>
            <span class="tag">{{ STATUS_LABEL[f.status] || f.status }}</span>
          </header>
          <p>{{ f.description }}<template v-if="f.measurement">（{{ f.measurement }}）</template></p>
          <p class="small">出处类型：{{ ORIGIN_LABEL[f.origin] || f.origin || '未标注' }}<template v-if="f.limitation"> · 局限：{{ f.limitation }}</template></p>
          <div class="refs">
            <span class="small">标注来源：</span>
            <template v-if="f.sourceRefs?.length">
              <button v-for="r in f.sourceRefs" :key="r" type="button" @click="openPreview(r, i)">{{ r }} 查看原图</button>
            </template>
            <span v-else class="small warn">未标注来源</span>
          </div>

          <fieldset :disabled="submitted || !unlocked(f) || busy">
            <legend class="sr-only">第 {{ i + 1 }} 条的判断</legend>
            <p v-if="!submitted && !unlocked(f)" class="lock" role="note">请先查看本条标注的原图，再作答</p>
            <div class="decision">
              <label><input v-model="draft(i).decision" type="radio" :name="`d${uid}-${i}`" value="ACCEPT" @change="touch(i)" /> 采纳</label>
              <label><input v-model="draft(i).decision" type="radio" :name="`d${uid}-${i}`" value="REJECT" @change="touch(i)" /> 拒绝</label>
            </div>
            <div class="reasons" role="group" :aria-label="`第 ${i + 1} 条的理由`">
              <label v-for="(label, code) in TRAINING_REASON_LABEL" :key="code">
                <input v-model="draft(i).reasons" type="checkbox" :value="code" @change="touch(i)" /> {{ label }}
              </label>
            </div>
            <label class="note-field">说明（选填，最多 200 字）
              <textarea v-model="draft(i).note" maxlength="200" rows="2" @input="touch(i)" />
            </label>
            <div v-if="!submitted" class="row">
              <button type="button" :disabled="!draft(i).decision || !dirty.has(i)" @click="saveOne(i)">保存本条</button>
              <span v-if="answerFor(i) && !dirty.has(i)" class="seen">已保存</span>
              <span v-else-if="dirty.has(i)" class="small">未保存</span>
            </div>
          </fieldset>

          <div v-if="submitted && keyFor(i)" class="key">
            <p><strong>答案键：应{{ keyFor(i)!.expected === 'ACCEPT' ? '采纳' : '拒绝' }}</strong>
              · 你的判断：{{ answerFor(i)?.decision === 'ACCEPT' ? '采纳' : '拒绝' }}
              · {{ answerFor(i)?.decision === keyFor(i)!.expected ? '一致' : '不一致' }}</p>
            <p v-if="keyFor(i)!.keyReasons.length" class="small">关键理由：{{ keyFor(i)!.keyReasons.map(r => TRAINING_REASON_LABEL[r] || r).join('、') }}</p>
            <p v-if="keyFor(i)!.note" class="small">{{ keyFor(i)!.note }}</p>
          </div>
        </template>
      </article>
    </section>

    <section v-if="readingOnly && findings.length" class="panel">
      <h3>检查所见与资料局限</h3>
      <article v-for="(f, n) in findings" :key="n">
        <strong>{{ f.structure }} · {{ STATUS_LABEL[f.status] || f.status }}</strong>
        <p>{{ f.description }}<template v-if="f.measurement">（{{ f.measurement }}）</template></p>
        <p v-if="f.limitation" class="small">局限：{{ f.limitation }}</p>
      </article>
    </section>
    <el-dialog v-model="previewOpen" title="检查资料原图" :width="narrow ? '95vw' : '80%'" append-to-body>
      <p v-if="previewLoading" role="status">正在读取原图…</p>
      <div v-else-if="preview" class="page-image"><img :src="preview.dataUrl" :alt="`案例原图 ${previewRef}`" /></div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * Per-finding ACCEPT/REJECT judging shared by the single-exam case and stage 3 of a staged case.
 * Findings carry a global index (firstIndex + position) so several exams can share one answer list.
 * The server records SOURCE_PREVIEWED itself; the panel only reports the ref back so the answer area unlocks.
 */
import { computed, reactive, ref, watch } from 'vue'
import { previewTrainingSource, reportTrainingEvent } from '@/composables/useTraining'
import { useNarrow } from '@/composables/useTrainingCase'
import { TRAINING_REASON_LABEL } from '@/types/training'
import type { TrainingAnswer, TrainingAnswerInput, TrainingAnswerKey } from '@/types/training'
import type { ExamPreview, Finding, Source } from '@/types/examAi'

const props = withDefaults(defineProps<{
  caseId: number
  sources: Source[]
  findings: Finding[]
  firstIndex?: number
  qualityIssues?: string[]
  missingInformation?: string[]
  answers: TrainingAnswer[]
  previewedRefs: string[]
  answerKey: TrainingAnswerKey[] | null
  readingOnly?: boolean
  submitted: boolean
  busy: boolean
  title?: string
  /** Resolves true when the answer was stored, so the row can drop its unsaved mark. */
  save: (index: number, input: TrainingAnswerInput) => Promise<boolean>
}>(), { firstIndex: 0, qualityIssues: () => [], missingInformation: () => [], title: '' })

const emit = defineEmits<{ previewed: [ref: string]; error: [message: string]; dirty: [count: number] }>()
const narrow = useNarrow()

const STATUS_LABEL: Record<string, string> = { ABNORMAL: '可见异常', NORMAL_VISIBLE: '可见范围未见异常', NOT_EVALUABLE: '无法评价／未提供' }
const ORIGIN_LABEL: Record<string, string> = { MODEL_OBSERVATION: '模型图像观察', DEVICE_TEXT: '设备打印参数', EXISTING_REPORT: '已有报告文字', DOCTOR: '医生录入' }

const uid = Math.random().toString(36).slice(2, 8)
const drafts = reactive<Record<number, TrainingAnswerInput>>({})
const dirty = reactive(new Set<number>())
const viewed = new Set<number>()
const previewOpen = ref(false), previewLoading = ref(false), preview = ref<ExamPreview>(), previewRef = ref('')
const previewed = computed(() => new Set(props.previewedRefs))

watch(() => dirty.size, n => emit('dirty', n))

function answerFor(i: number) { return props.answers.find(a => a.findingIndex === i) }
function keyFor(i: number) { return props.answerKey?.find(k => k.findingIndex === i) }
function draft(i: number): TrainingAnswerInput {
  if (!drafts[i]) {
    const a = answerFor(i)
    drafts[i] = { decision: a?.decision as TrainingAnswerInput['decision'], reasons: [...(a?.reasons || [])], note: a?.note || '' }
  }
  return drafts[i]
}
function unlocked(f: Finding) {
  const refs = f.sourceRefs || []
  return !refs.length || refs.some(r => previewed.value.has(r))
}
function resultClass(i: number) {
  if (!props.submitted || !keyFor(i)) return ''
  return answerFor(i)?.decision === keyFor(i)!.expected ? 'match' : 'mismatch'
}
function touch(i: number) {
  dirty.add(i)
  if (!viewed.has(i)) { viewed.add(i); void reportTrainingEvent(props.caseId, 'FINDING_VIEWED', i) }
}

async function openPreview(ref: string, findingIndex?: number) {
  previewRef.value = ref; previewOpen.value = true; previewLoading.value = true; preview.value = undefined
  if (findingIndex !== undefined && !viewed.has(findingIndex)) { viewed.add(findingIndex); void reportTrainingEvent(props.caseId, 'FINDING_VIEWED', findingIndex) }
  try {
    preview.value = await previewTrainingSource(props.caseId, ref)
    emit('previewed', ref)
  } catch (e) {
    previewOpen.value = false; emit('error', (e as Error).message)
  } finally { previewLoading.value = false }
}

async function saveOne(i: number) {
  const d = draft(i)
  if (await props.save(i, { decision: d.decision, reasons: d.reasons, note: d.note.trim() })) dirty.delete(i)
}
</script>

<style scoped>
.judge { display: flex; flex-direction: column; gap: 14px; }
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; }
.panel h3 { margin: 0 0 10px; font-size: 16px; }
.sources { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 6px; }
.sources li { display: flex; align-items: center; gap: 10px; font-size: 13px; }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, input:focus-visible, textarea:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.seen { font-size: 12px; color: var(--success); }
.warn { color: var(--warning); }
.small { margin: 0; font-size: 13px; color: var(--muted); }
.note { margin: 8px 0 0; font-size: 13px; color: var(--muted); }
.finding { border: 1px solid var(--border); border-radius: var(--radius-sm); padding: 12px; margin-top: 10px; }
.finding.match { border-color: var(--success); }
.finding.mismatch { border-color: var(--danger); }
.finding header { display: flex; justify-content: space-between; gap: 8px; }
.finding p { margin: 6px 0; }
.tag { font-size: 12px; padding: 1px 8px; border-radius: 999px; background: var(--info-soft); color: var(--info); }
.refs { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-bottom: 8px; }
fieldset { border: 0; padding: 8px 0 0; margin: 0; border-top: 1px dashed var(--border); }
fieldset:disabled { opacity: 0.7; }
.lock { margin: 0 0 6px; font-size: 13px; color: var(--warning); }
.decision, .reasons { display: flex; flex-wrap: wrap; gap: 12px; font-size: 14px; margin-bottom: 6px; }
.reasons { font-size: 13px; gap: 10px; }
.note-field { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
textarea { font: inherit; padding: 6px 8px; border: 1px solid var(--border); border-radius: var(--radius-sm); resize: vertical; }
.row { display: flex; align-items: center; gap: 10px; margin-top: 8px; }
.key { margin-top: 8px; padding: 8px 10px; border-radius: var(--radius-sm); background: var(--accent-soft); }
.page-image img { max-width: 100%; height: auto; display: block; margin: 0 auto; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
