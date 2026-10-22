<template>
  <div class="staged-editor">
    <section v-if="c.capturedVisit" class="stage" aria-label="AI 脱敏复核结果">
      <h4>真实病例脱敏结果 · 待医生复核</h4>
      <p class="small">原始临床数值和证据关系保留在各阶段，AI 摘要需要与下方记录核对。</p>
      <p v-if="c.deidentifyReport?.reports">{{ c.deidentifyReport.reports }}</p>
      <ul><li v-for="prompt in c.deidentifyReport?.reviewPrompts" :key="prompt">{{ prompt }}</li></ul>
      <details v-if="c.captureTimeline?.length"><summary>教师内部来源时间线</summary>
        <ol><li v-for="event in c.captureTimeline" :key="`${event.eventType}-${event.createdAt}`">{{ event.summary }} · 来源 {{ event.sourceCount }} 项 · {{ event.createdAt.replace('T', ' ').slice(0, 16) }}<small v-if="event.versionHash"> · 版本 {{ event.versionHash.slice(0, 12) }}</small></li></ol>
      </details>
    </section>
    <fieldset :disabled="!editable || busy" class="stage">
      <legend>脱敏标题与教学提示</legend>
      <label>脱敏标题 <input v-model="caseText.title" maxlength="128" /></label>
      <label>教学提示 <textarea v-model="caseText.derivationNote" rows="2" maxlength="500" placeholder="需要时再填写，留空即可" /></label>
      <button v-if="editable" type="button" @click="saveCaseText">保存标题与教学提示</button>
    </fieldset>
    <section v-if="editable" class="ai-draft" aria-labelledby="ai-draft-title">
      <div class="ai-head">
        <div>
          <h4 id="ai-draft-title">AI 先生成模拟对话草案</h4>
          <p class="small">生成后会直接填入阶段 1 的问诊、阶段 2 的开单判断，以及阶段 3 的检验应判结果。请分别核对后保存。</p>
        </div>
        <button type="button" class="primary" :disabled="busy" @click="generateDraft">生成 AI 草案</button>
      </div>
      <p v-if="c.provenanceType === 'AUTHORIZED_DEIDENTIFIED'" class="consent-hint">
        真实脱敏病例：采纳草案会产生新的内容版本，当前患者授权将失效，需要重新申请授权。
      </p>
      <div v-if="draft" class="draft-body">
        <div class="draft-summary">
          <div><span class="small">建议标题</span><strong>{{ draft.suggestedTitle }}</strong></div>
          <div v-if="draft.scenario"><span class="small">教学场景</span><strong>{{ draft.scenario }}</strong></div>
          <div><span class="small">首要判断</span><strong>{{ draft.impression }}</strong></div>
          <div><span class="small">难度建议</span><strong>{{ '★'.repeat(draft.difficulty) }} <span class="small">{{ draft.difficultyReasons.join('；') }}</span></strong></div>
        </div>
        <div class="draft-columns">
          <div>
            <h5>模拟对话（{{ draft.questions.length }} 个问题）</h5>
            <ol class="draft-questions">
              <li v-for="q in draft.questions" :key="q.id"><strong>{{ q.category }} · {{ q.prompt }}</strong><span>{{ q.answer }}</span><em v-if="q.key">关键问题</em></li>
            </ol>
          </div>
          <div>
            <h5>医生发布前复核清单</h5>
            <div class="checklist"><label v-for="(item, i) in draft.reviewChecklist" :key="item"><input v-model="reviewChecks[i]" type="checkbox" /> <span>{{ item }}</span></label></div>
          </div>
        </div>
        <button type="button" class="primary" :disabled="busy || !reviewReady" @click="applyDraft">采纳草案并进入医生复核</button>
        <p v-if="!reviewReady" class="small review-hint">请先逐项确认复核清单，再采纳 AI 草案。</p>
        <p class="small">采纳后仍需重新核对隐私、医学内容、患者授权和发布条件；不会自动发布或确认难度。</p>
      </div>
    </section>
    <div class="stage-pair">
    <fieldset :disabled="!editable || busy" class="stage">
      <legend>阶段 1 · 问诊记录（学生可见，可修改以去除身份信息）</legend>
      <p v-if="!editable" class="lock-note" role="note">当前案例不是草稿，问诊内容已锁定。只有草稿可以填写 AI 分诊摘要和脱敏问诊摘要；已发布内容如需修改，请基于当前案例新建草稿版本。</p>
      <div class="grid">
        <label>年龄 <input v-model.number="consult.age" type="number" min="0" max="150" /></label>
        <label>性别 <input v-model="consult.gender" maxlength="8" /></label>
        <label class="wide">过敏史 <input v-model="consult.allergyHistory" maxlength="200" /></label>
        <label v-for="f in CONSULT_FIELDS" :key="f.key" class="wide">{{ f.label }}
          <textarea v-model="consult[f.key]" rows="2" maxlength="2000" />
        </label>
        <label class="wide">AI 分诊摘要（仅供参考，不参与评分）
          <textarea v-model="consult.triageSummary" rows="2" maxlength="1200" placeholder="填写 AI 分诊建议、推荐科室和风险依据" />
        </label>
        <label class="wide">脱敏问诊摘要 <textarea v-model="consult.teachingSummary" rows="3" maxlength="4000" placeholder="填写已去除姓名、电话、账号和挂号号的教学化问诊摘要" /></label>
        <label class="wide">教师的初步判断（答案） <input v-model="consultKey.impression" maxlength="500" /></label>
        <label class="wide">说明（选填） <input v-model="consultKey.note" maxlength="500" /></label>
      </div>
      <div class="q-head">
        <strong>主动问诊问题（选填）</strong>
        <span class="small">有问题时，学生开始只看到年龄、性别、过敏史和主诉，逐个点问题才看到回答；现病史等全文在提交后显示。勾选「关键」的漏问会被指出。</span>
      </div>
      <table v-if="questions.length">
        <thead><tr><th scope="col">编号</th><th scope="col">分类</th><th scope="col">学生看到的问题</th><th scope="col">患者回答 / 查体结果</th><th scope="col">关键</th><th scope="col"><span class="sr-only">操作</span></th></tr></thead>
        <tbody>
          <tr v-for="(q, i) in questions" :key="i">
            <td><input v-model="q.id" maxlength="32" class="id" :aria-label="`第 ${i + 1} 个问题的编号`" /></td>
            <td>
              <select v-model="q.category" :aria-label="`第 ${i + 1} 个问题的分类`"><option value="问诊">问诊</option><option value="查体">查体</option></select>
            </td>
            <td><input v-model="q.prompt" maxlength="100" :aria-label="`第 ${i + 1} 个问题`" /></td>
            <td><textarea v-model="q.answer" rows="2" maxlength="1000" :aria-label="`第 ${i + 1} 个问题的回答`" /></td>
            <td><input v-model="keyIds" type="checkbox" :value="q.id" :aria-label="`第 ${i + 1} 个问题是关键问题`" /></td>
            <td><button type="button" @click="removeQuestion(i)">删除</button></td>
          </tr>
        </tbody>
      </table>
      <button v-if="editable" type="button" @click="addQuestion">添加问题</button>
      <button v-if="editable" type="button" @click="saveConsult">保存阶段 1</button>
    </fieldset>

    <fieldset :disabled="!editable || busy" class="stage orders">
      <legend class="sr-only">阶段 2 · 开单答案</legend>
      <div class="stage-title">
        <strong>阶段 2 · 开单答案</strong>
        <span class="small">实际开立的默认为必开，其余为不必要</span>
      </div>
      <div class="orders-scroll">
      <table>
        <thead><tr><th scope="col">项目</th><th scope="col">类别</th><th scope="col">判断</th><th scope="col">理由（选填）</th></tr></thead>
        <tbody>
          <tr v-for="item in orderItems" :key="item.code">
            <td>{{ nameOf(item.code) }}</td>
            <td class="small">{{ categoryOf(item.code) }}</td>
            <td>
              <select v-model="item.level" :aria-label="`${nameOf(item.code)} 的判断`">
                <option v-for="(label, level) in TRAINING_LEVEL_LABEL" :key="level" :value="level">{{ label }}</option>
              </select>
            </td>
            <td><input v-model="item.reason" maxlength="200" :aria-label="`${nameOf(item.code)} 的理由`" /></td>
          </tr>
        </tbody>
      </table>
      </div>
      <label class="wide">整体说明（选填） <input v-model="orderNote" maxlength="500" /></label>
      <button v-if="editable" type="button" :disabled="busy" @click="generateDraft">AI 填写</button>
      <button v-if="editable" type="button" @click="saveOrder">保存阶段 2</button>
    </fieldset>
    </div>

    <fieldset :disabled="!editable || busy" class="stage">
      <legend>阶段 3 · 检验指标答案（默认取报告标记）；检查所见答案在下方逐条设置</legend>
      <label>教师结果解读原答案
        <textarea v-model="resultSummary" rows="4" maxlength="3000" placeholder="结合检查结果给出结论、鉴别诊断和资料局限，学生提交后可见" />
      </label>
      <label>教师诊断依据与步骤
        <textarea v-model="resultRationale" rows="4" maxlength="3000" placeholder="按关键证据、结果解读、鉴别诊断、下一步说明可核查的判断依据" />
      </label>
      <p v-if="!labRows.length" class="small">教师开单中没有检验结果。</p>
      <table v-else>
        <thead><tr><th scope="col">项目</th><th scope="col">指标</th><th scope="col">结果</th><th scope="col">参考范围</th><th scope="col">应判为</th><th scope="col">说明</th></tr></thead>
        <tbody>
          <tr v-for="row in labRows" :key="row.index">
            <td class="small">{{ row.itemName }}</td><td>{{ row.name }}</td><td>{{ row.value }} {{ row.unit || '' }}</td><td class="small">{{ row.reference || '—' }}</td>
            <td>
              <select v-model="labKeyOf(row.index).expected" :aria-label="`${row.name} 应判为`">
                <option v-for="(label, flag) in TRAINING_LAB_FLAG_LABEL" :key="flag" :value="flag">{{ label }}</option>
              </select>
            </td>
            <td><input v-model="labKeyOf(row.index).note" maxlength="200" :aria-label="`${row.name} 的说明`" /></td>
          </tr>
        </tbody>
      </table>
      <button v-if="editable" type="button" :disabled="busy" @click="fillLabPanel">按病历生成检验指标</button>
      <button v-if="editable" type="button" @click="saveLabs">保存阶段 3 答案</button>
    </fieldset>

    <section class="privacy" aria-label="隐私核对">
      <p v-if="c.privacyHits?.length" class="hits" role="alert">以下内容可能含该患者的身份信息，请先修改：{{ c.privacyHits.join('、') }}</p>
      <p v-else class="small">自动扫描未发现该患者的姓名、电话、用户名或挂号号。扫描不能代替人工核对。</p>
      <p v-if="c.mediaReviewIssues?.length" class="hits media-review" role="alert">影像需要人工复核：{{ c.mediaReviewIssues.join('、') }}。确认图像中没有可识别文字后，再勾选下方隐私核对。</p>
      <div v-if="c.capturedVisit && c.sources.length" class="media-pages">
        <button v-for="(source, index) in c.sources" :key="source.ref" type="button" :disabled="busy" @click="previewSource(source.ref)">复核影像 {{ index + 1 }}（第 {{ source.page }} 页）</button>
        <figure v-if="mediaPreview"><img :src="mediaPreview.dataUrl" alt="教师正在复核的教学影像" /><figcaption>第 {{ mediaPreview.page }} / {{ mediaPreview.pageCount }} 页。请检查图像内姓名、号码和标注。</figcaption></figure>
      </div>
      <label class="confirm">
        <input type="checkbox" :checked="!!c.privacyConfirmedAt" :disabled="!editable || busy || !!c.privacyHits?.length" @change="confirmPrivacy(($event.target as HTMLInputElement).checked)" />
        我已核对全部学生可见内容和图像，不含可识别患者身份的信息
      </label>
      <label v-if="c.mediaReviewIssues?.length" class="confirm">
        <input type="checkbox" :checked="!!c.mediaReviewConfirmedAt" :disabled="!editable || busy || !!c.privacyHits?.length" @change="confirmMediaReview(($event.target as HTMLInputElement).checked)" />
        我已逐张核对影像，确认没有可识别患者文字
      </label>
      <p v-if="c.privacyConfirmedAt" class="small">已确认：{{ c.privacyConfirmedAt.replace('T', ' ').slice(0, 16) }}。之后任何修改都会清除确认。</p>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { applyTrainingAiDraft, fillTrainingLabPanel, generateTrainingAiDraft, updateTeacherCase, updateTeacherStage, updateTrainingMediaReview, previewTeacherTrainingSource } from '@/composables/useTraining'
import type { ExamPreview } from '@/types/examAi'
import { TRAINING_LAB_FLAG_LABEL, TRAINING_LEVEL_LABEL } from '@/types/training'
import type {
  ConsultContent, ConsultKey, ConsultQuestion, LabKey, OrderContent, OrderKey, OrderKeyItem, ResultContent, ResultKey, TrainingAiDraft, TrainingStageEdit, TrainingTeacherCase,
} from '@/types/training'

const props = defineProps<{ c: TrainingTeacherCase; busy: boolean; run: (task: () => Promise<void>) => Promise<unknown> }>()
const emit = defineEmits<{ saved: [next: TrainingTeacherCase] }>()

const CONSULT_FIELDS = [
  { key: 'chiefComplaint', label: '主诉' }, { key: 'presentIllness', label: '现病史' },
  { key: 'pastHistory', label: '既往史' }, { key: 'physicalExam', label: '体格检查' },
] as const

const editable = computed(() => props.c.status === 'DRAFT')
const caseText = reactive({ title: '', derivationNote: '' })
const mediaPreview = ref<ExamPreview | null>(null)
const stage = (no: number) => props.c.stages?.find(s => s.stageNo === no)
const stageStorageKey = `training-stage-draft:${props.c.id}`

const consult = reactive<ConsultContent>({ age: null, gender: null, allergyHistory: null, chiefComplaint: null, presentIllness: null, pastHistory: null, physicalExam: null })
const consultKey = reactive<ConsultKey>({ impression: null, note: null })
const questions = ref<ConsultQuestion[]>([])
const keyIds = ref<string[]>([])
const orderItems = ref<OrderKeyItem[]>([])
const orderNote = ref('')
const labKeys = ref<LabKey[]>([])
const resultSummary = ref(''), resultRationale = ref('')
const draft = ref<TrainingAiDraft | null>(null)
const reviewChecks = ref<boolean[]>([])
const reviewReady = computed(() => !!draft.value && draft.value.reviewChecklist.length > 0 && reviewChecks.value.length === draft.value.reviewChecklist.length && reviewChecks.value.every(Boolean))

type StoredStage = {
  caseText: { title: string; derivationNote: string }
  consult: ConsultContent
  consultKey: ConsultKey
  questions: ConsultQuestion[]
  keyIds: string[]
  orderItems: OrderKeyItem[]
  orderNote: string
  labKeys: LabKey[]
  resultSummary?: string
  resultRationale?: string
}
function readStoredStage(): StoredStage | null {
  try {
    const raw = sessionStorage.getItem(stageStorageKey)
    return raw ? JSON.parse(raw) as StoredStage : null
  } catch { return null }
}
function writeStoredStage() {
  const payload: StoredStage = {
    caseText: { ...caseText },
    consult: { ...consult },
    consultKey: { ...consultKey },
    questions: questions.value.map(q => ({ ...q })),
    keyIds: [...keyIds.value],
    orderItems: orderItems.value.map(item => ({ ...item })),
    orderNote: orderNote.value,
    labKeys: labKeys.value.map(item => ({ ...item })),
    resultSummary: resultSummary.value, resultRationale: resultRationale.value,
  }
  try { sessionStorage.setItem(stageStorageKey, JSON.stringify(payload)) } catch { /* private mode */ }
}
function clearStoredStage() {
  try { sessionStorage.removeItem(stageStorageKey) } catch { /* private mode */ }
}

const options = computed(() => (stage(2)?.content as OrderContent | undefined)?.options || [])
const nameOf = (code: string) => options.value.find(o => o.code === code)?.name || code
const categoryOf = (code: string) => {
  const o = options.value.find(x => x.code === code)
  return o ? `${o.kind === 'EXAM' ? '检查' : '检验'} · ${o.category || '其他'}` : ''
}
const labRows = computed(() => ((stage(3)?.content as ResultContent | undefined)?.labs || [])
  .flatMap(b => b.metrics.map(m => ({ ...m, itemName: b.itemName }))))

function labKeyOf(index: number) {
  let k = labKeys.value.find(x => x.index === index)
  if (!k) { k = { index, expected: 'NORMAL', note: null }; labKeys.value.push(k) }
  return k
}

let hydrating = false
function applyServer(c: TrainingTeacherCase) {
  Object.assign(caseText, { title: c.title, derivationNote: c.derivationNote || '' })
  Object.assign(consult, stage(1)?.content as ConsultContent)
  Object.assign(consultKey, { impression: null, note: null }, stage(1)?.key as ConsultKey)
  questions.value = ((stage(1)?.content as ConsultContent | undefined)?.questions || []).map(q => ({ ...q }))
  keyIds.value = [...((stage(1)?.key as ConsultKey | undefined)?.keyQuestions || [])]
  const ok = stage(2)?.key as OrderKey | undefined
  orderItems.value = (ok?.items || []).map(i => ({ ...i }))
  orderNote.value = ok?.note || ''
  labKeys.value = ((stage(3)?.key as ResultKey | undefined)?.labs || []).map(k => ({ ...k }))
  resultSummary.value = (stage(3)?.key as ResultKey | undefined)?.summary || ''
  resultRationale.value = (stage(3)?.key as ResultKey | undefined)?.rationale || ''
}
function applyStored(stored: StoredStage) {
  Object.assign(caseText, stored.caseText || {})
  Object.assign(consult, stored.consult || {})
  Object.assign(consultKey, stored.consultKey || {})
  questions.value = stored.questions || []
  keyIds.value = stored.keyIds || []
  orderItems.value = stored.orderItems || []
  orderNote.value = stored.orderNote || ''
  labKeys.value = stored.labKeys || []
  resultSummary.value = stored.resultSummary ?? resultSummary.value
  resultRationale.value = stored.resultRationale ?? resultRationale.value
}
// Keep unsaved stage edits in this tab. A hard refresh reloads the server copy, then puts the local draft back.
watch(() => props.c, c => {
  hydrating = true
  applyServer(c)
  const stored = readStoredStage()
  if (stored) applyStored(stored)
  hydrating = false
}, { immediate: true })
watch([caseText, consult, consultKey, questions, keyIds, orderItems, orderNote, labKeys, resultSummary, resultRationale], () => {
  if (!hydrating) writeStoredStage()
}, { deep: true })

function saveStage(no: number, edit: TrainingStageEdit) {
  return props.run(async () => {
    const next = await updateTeacherStage(props.c.id, no, edit)
    clearStoredStage()
    emit('saved', next)
  })
}
function saveCaseText() {
  return props.run(async () => {
    const next = await updateTeacherCase(props.c.id, { title: caseText.title.trim(), derivationNote: caseText.derivationNote.trim() })
    clearStoredStage()
    emit('saved', next)
  })
}
function previewSource(ref: string) {
  return props.run(async () => { mediaPreview.value = await previewTeacherTrainingSource(props.c.id, ref) })
}
function addQuestion() {
  let n = questions.value.length + 1
  while (questions.value.some(q => q.id === `q${n}`)) n++
  questions.value.push({ id: `q${n}`, category: '问诊', prompt: '', answer: '' })
}
function removeQuestion(i: number) {
  const [q] = questions.value.splice(i, 1)
  keyIds.value = keyIds.value.filter(id => id !== q.id)
}
function saveConsult() {
  const qs = questions.value.map(q => ({ ...q, id: q.id.trim(), prompt: q.prompt.trim(), answer: q.answer?.trim() || null }))
  const ids = new Set(qs.map(q => q.id))
  return saveStage(1, {
    content: { ...consult, questions: qs.length ? qs : null },
    key: { ...consultKey, keyQuestions: qs.length ? keyIds.value.filter(id => ids.has(id)) : null },
  })
}
function saveOrder() {
  return saveStage(2, { key: { items: orderItems.value.map(i => ({ ...i, reason: i.reason?.trim() || null })), note: orderNote.value.trim() || null } })
}
function saveLabs() {
  return saveStage(3, { key: { summary: resultSummary.value.trim() || null, rationale: resultRationale.value.trim() || null, labs: labRows.value.map(r => { const k = labKeyOf(r.index); return { ...k, note: k.note?.trim() || null } }) } })
}
function confirmPrivacy(checked: boolean) {
  return props.run(async () => { emit('saved', await updateTeacherCase(props.c.id, { privacyConfirmed: checked })) })
}
function confirmMediaReview(checked: boolean) {
  return props.run(async () => { emit('saved', await updateTrainingMediaReview(props.c.id, checked)) })
}
function fillFromDraft(next: TrainingAiDraft) {
  if (next.suggestedTitle && (!caseText.title.trim() || caseText.title === '教学病例草稿')) caseText.title = next.suggestedTitle
  consultKey.impression = next.impression
  consultKey.note = next.note
  questions.value = next.questions.map(q => ({ id: q.id, category: q.category, prompt: q.prompt, answer: q.answer, after: q.after }))
  keyIds.value = next.questions.filter(q => q.key).map(q => q.id)
  if (next.orders?.length) {
    const byCode = new Map(next.orders.map(item => [item.code, item]))
    orderItems.value = orderItems.value.map(item => {
      const hit = byCode.get(item.code)
      if (!hit || !['REQUIRED', 'OPTIONAL', 'UNNECESSARY'].includes(hit.level)) return item
      return { ...item, level: hit.level, reason: hit.reason || null }
    })
  }
  if (next.orderNote) orderNote.value = next.orderNote
  const indexes = new Set(labRows.value.map(row => row.index))
  for (const lab of next.labs || []) {
    if (!indexes.has(lab.index) || !['HIGH', 'LOW', 'NORMAL'].includes(lab.expected)) continue
    const key = labKeyOf(lab.index)
    key.expected = lab.expected
    if (lab.note) key.note = lab.note
  }
}
function fillLabPanel() {
  return props.run(async () => { emit('saved', await fillTrainingLabPanel(props.c.id)) })
}
function generateDraft() {
  return props.run(async () => {
    const next = await generateTrainingAiDraft(props.c.id)
    draft.value = next
    reviewChecks.value = next.reviewChecklist.map(() => false)
    fillFromDraft(next)
  })
}
function applyDraft() {
  if (!draft.value) return
  return props.run(async () => { emit('saved', await applyTrainingAiDraft(props.c.id, draft.value!)); draft.value = null; reviewChecks.value = [] })
}
</script>

<style scoped>
.staged-editor { display: flex; flex-direction: column; gap: 12px; margin: 10px 0; }
.media-pages { display:flex; flex-wrap:wrap; gap:8px; }
.media-pages figure { flex-basis:100%; margin:0; }
.media-pages img { display:block; max-width:100%; max-height:480px; object-fit:contain; }
.stage-pair { display: grid; grid-template-columns: minmax(0, 1.15fr) minmax(300px, 0.85fr); gap: 12px; align-items: start; }
.stage-pair .stage:not(.orders) { max-height: min(78vh, 860px); overflow: auto; }
.stage-title { display: flex; flex-direction: column; gap: 2px; }
.stage-title strong { font-size: 13px; color: var(--fg); }
.orders-scroll { max-height: min(62vh, 640px); overflow: auto; border: 1px solid var(--border); border-radius: var(--radius-sm); }
.orders thead th { position: sticky; top: 0; z-index: 1; background: var(--surface); box-shadow: inset 0 -1px 0 var(--border); }
.orders th:nth-child(1) { width: 28%; }
.orders th:nth-child(2) { width: 24%; }
.orders th:nth-child(3) { width: 18%; }
.orders table { min-width: 100%; }
@media (max-width: 980px) {
  .stage-pair { grid-template-columns: 1fr; }
  .stage-pair .stage { max-height: none; }
}
.stage { border: 1px solid var(--border); border-radius: var(--radius-sm); padding: 10px 12px; margin: 0; display: flex; flex-direction: column; gap: 8px; }
legend { font-size: 13px; font-weight: 600; padding: 0 4px; }
.grid { display: flex; flex-wrap: wrap; gap: 8px; }
.grid label { flex: 1 1 140px; }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
.wide { flex-basis: 100% !important; }
input, select, textarea { height: 32px; padding: 0 8px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 13px; background: var(--surface); color: var(--fg); }
textarea { height: auto; padding: 6px 8px; }
input[type=checkbox] { height: auto; }
input:focus-visible, select:focus-visible, textarea:focus-visible, button:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
button { align-self: flex-start; box-sizing: border-box; height: auto; min-height: 32px; max-width: 100%; padding: 6px 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; line-height: 1.35; white-space: normal; text-align: center; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 4px 6px; border-bottom: 1px solid var(--border); }
th { color: var(--muted); font-weight: 500; }
td input { width: 100%; }
.small { font-size: 12px; color: var(--muted); margin: 0; }
.lock-note { margin: 0; padding: 8px 10px; border-radius: var(--radius-sm); background: var(--warning-soft); color: var(--warning, #8a5a00); font-size: 13px; line-height: 1.5; }
.q-head { display: flex; flex-direction: column; gap: 2px; font-size: 13px; }
td input.id { width: 72px; }
td textarea { width: 100%; }
td input[type=checkbox] { width: auto; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
.privacy { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); display: flex; flex-direction: column; gap: 6px; }
.hits { margin: 0; color: var(--danger); font-size: 13px; }
.confirm { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); font-size: 14px; }
.ai-draft { border: 1px solid color-mix(in srgb, var(--accent) 45%, var(--border)); border-radius: var(--radius-sm); padding: 12px; background: color-mix(in srgb, var(--accent-soft) 55%, var(--surface)); display: flex; flex-direction: column; gap: 10px; }
.ai-head { display: flex; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; gap: 12px; }
.ai-head h4, .draft-columns h5 { margin: 0 0 4px; font-size: 14px; }
.consent-hint { margin: 0; font-size: 12px; color: var(--warning); }
.draft-body { display: flex; flex-direction: column; gap: 10px; }
.draft-summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
.draft-summary > div { display: flex; flex-direction: column; gap: 3px; padding: 8px; border-radius: var(--radius-sm); background: var(--surface); }
.draft-columns { display: grid; grid-template-columns: minmax(0, 1.4fr) minmax(220px, .8fr); gap: 14px; }
.draft-questions, .checklist { margin: 4px 0 0; padding-left: 20px; font-size: 13px; }
.draft-questions li { margin: 6px 0; }
.draft-questions li span { display: block; color: var(--muted); margin-top: 2px; }
.draft-questions em { display: inline-block; margin-top: 3px; color: var(--accent); font-style: normal; font-size: 11px; }
.checklist { display: flex; flex-direction: column; gap: 7px; margin-top: 4px; }
.checklist label { flex-direction: row; align-items: flex-start; color: var(--fg); }
.checklist input { flex: 0 0 auto; margin-top: 2px; }
.review-hint { color: var(--warning); }
@media (max-width: 720px) { .ai-head, .draft-columns { display: flex; flex-direction: column; } .draft-summary { grid-template-columns: 1fr; } }
</style>
