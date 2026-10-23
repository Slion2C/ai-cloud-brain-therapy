<template>
  <div class="lab-editor">
    <fieldset class="stage" :disabled="!editable || busy">
      <legend>检验报告（数值已冻结，只能改场景说明和答案）</legend>
      <p class="small">{{ content?.gender || '性别未注明' }}<template v-if="content?.age != null"> · {{ content.age }} 岁</template></p>
      <label>场景说明（学生可见，不要写诊断）
        <input v-model="context" maxlength="200" placeholder="如 入职体检" />
      </label>
      <table>
        <thead><tr><th scope="col">项目</th><th scope="col">指标</th><th scope="col">结果</th><th scope="col">参考范围</th><th scope="col">应判为</th><th scope="col">说明</th></tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="row.index">
            <td class="small">{{ row.itemName }}</td><td>{{ row.name }}</td><td>{{ row.value }} {{ row.unit || '' }}</td><td class="small">{{ row.reference || '—' }}</td>
            <td>
              <select v-model="keyOf(row.index).expected" :aria-label="`${row.name} 应判为`">
                <option v-for="(label, flag) in TRAINING_LAB_FLAG_LABEL" :key="flag" :value="flag">{{ label }}</option>
              </select>
            </td>
            <td><input v-model="keyOf(row.index).note" maxlength="200" :aria-label="`${row.name} 的说明`" /></td>
          </tr>
        </tbody>
      </table>
      <label>整体说明（提交后展示给学生，选填）
        <textarea v-model="note" rows="2" maxlength="500" />
      </label>
      <label>前次结果（JSON，选填；学生报告里多出一列对比）
        <textarea v-model="priorsText" rows="4" spellcheck="false" class="code" placeholder='[{"label":"去年体检","labs":[{"itemName":"血常规","metrics":[{"index":0,"name":"血红蛋白","value":"118","unit":"g/L","reference":"女 115-150"}]}]}]' />
      </label>
      <label>分步剧本（JSON，发布前必填；节点按顺序作答，选项的 reveal 指向 blocks 里的结果块）
        <textarea v-model="scriptText" rows="10" spellcheck="false" class="code" placeholder='{"kind":"MAIN","nodes":[{"id":"m1","type":"MARK","prompt":"先把关键异常勾出来。","targets":[2]}],"blocks":[]}' />
      </label>
      <p class="small">有剧本时学生按步作答，上面逐项「应判为」不参与计分。参考范围按星级隐藏：≤2★ 显示，3★ 标完异常后显示，≥4★ 提交后显示。</p>
      <p v-if="jsonError" class="hits" role="alert">{{ jsonError }}</p>
      <button v-if="editable" type="button" @click="save">保存场景和答案</button>
    </fieldset>

    <section class="privacy" aria-label="隐私核对">
      <p v-if="c.privacyHits?.length" class="hits" role="alert">以下内容可能含该患者的身份信息，请先修改：{{ c.privacyHits.join('、') }}</p>
      <p v-else class="small">自动扫描未发现该患者的姓名、电话、用户名或挂号号。扫描不能代替人工核对。</p>
      <label class="confirm">
        <input type="checkbox" :checked="!!c.privacyConfirmedAt" :disabled="!editable || busy || !!c.privacyHits?.length" @change="confirmPrivacy(($event.target as HTMLInputElement).checked)" />
        我已核对全部学生可见内容，不含可识别患者身份的信息
      </label>
      <p v-if="c.privacyConfirmedAt" class="small">已确认：{{ c.privacyConfirmedAt.replace('T', ' ').slice(0, 16) }}。之后任何修改都会清除确认。</p>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { updateTeacherCase, updateTeacherStage } from '@/composables/useTraining'
import { TRAINING_LAB_FLAG_LABEL } from '@/types/training'
import type { LabKey, LabScript, PriorLab, ReadingContent, ReadingKey, TrainingTeacherCase } from '@/types/training'

const props = defineProps<{ c: TrainingTeacherCase; busy: boolean; run: (task: () => Promise<void>) => Promise<unknown> }>()
const emit = defineEmits<{ saved: [next: TrainingTeacherCase] }>()

const editable = computed(() => props.c.status === 'DRAFT')
const stage = computed(() => props.c.stages?.find(s => s.stageNo === 1))
const content = computed(() => stage.value?.content as ReadingContent | undefined)
const rows = computed(() => (content.value?.labs || []).flatMap(b => b.metrics.map(m => ({ ...m, itemName: b.itemName }))))

const context = ref(''), note = ref(''), keys = ref<LabKey[]>([])
const priorsText = ref(''), scriptText = ref(''), jsonError = ref('')

function keyOf(index: number) {
  let k = keys.value.find(x => x.index === index)
  if (!k) { k = { index, expected: 'NORMAL', note: null }; keys.value.push(k) }
  return k
}

// Reload drafts whenever the server returns a new version of this case.
watch(() => props.c, () => {
  const key = stage.value?.key as ReadingKey | undefined
  context.value = content.value?.context || ''
  note.value = key?.note || ''
  keys.value = (key?.labs || []).map(k => ({ ...k }))
  priorsText.value = content.value?.priors?.length ? JSON.stringify(content.value.priors, null, 2) : ''
  scriptText.value = key?.script ? JSON.stringify(key.script, null, 2) : ''
  jsonError.value = ''
}, { immediate: true })

/** Only syntax is checked here; the server validates the structure and answers with the exact problem. */
function parse<T>(text: string, label: string): T | null {
  if (!text.trim()) return null
  try { return JSON.parse(text) as T } catch { throw new Error(`${label}不是有效的 JSON`) }
}

function save() {
  const labs = rows.value.map(r => { const k = keyOf(r.index); return { ...k, note: k.note?.trim() || null } })
  let priors: PriorLab[] | null, script: LabScript | null
  try {
    priors = parse<PriorLab[]>(priorsText.value, '前次结果'); script = parse<LabScript>(scriptText.value, '分步剧本')
    jsonError.value = ''
  } catch (e) { jsonError.value = (e as Error).message; return }
  return props.run(async () => {
    emit('saved', await updateTeacherStage(props.c.id, 1, { content: { context: context.value.trim() || null, priors },
      key: { labs, note: note.value.trim() || null, script } }))
  })
}
function confirmPrivacy(checked: boolean) {
  return props.run(async () => { emit('saved', await updateTeacherCase(props.c.id, { privacyConfirmed: checked })) })
}
</script>

<style scoped>
.lab-editor { display: flex; flex-direction: column; gap: 12px; margin: 10px 0; }
.stage { border: 1px solid var(--border); border-radius: var(--radius-sm); padding: 10px 12px; margin: 0; display: flex; flex-direction: column; gap: 8px; }
legend { font-size: 13px; font-weight: 600; padding: 0 4px; }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
input, select, textarea { height: 32px; padding: 0 8px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 13px; background: var(--surface); color: var(--fg); }
textarea { height: auto; padding: 6px 8px; }
input[type=checkbox] { height: auto; }
input:focus-visible, select:focus-visible, textarea:focus-visible, button:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
button { align-self: flex-start; height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 4px 6px; border-bottom: 1px solid var(--border); }
th { color: var(--muted); font-weight: 500; }
td input { width: 100%; }
.small { font-size: 12px; color: var(--muted); margin: 0; }
.privacy { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); display: flex; flex-direction: column; gap: 6px; }
.hits { margin: 0; color: var(--danger); font-size: 13px; }
.code { font-family: ui-monospace, Consolas, monospace; font-size: 12px; white-space: pre; }
.confirm { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); font-size: 14px; }
</style>
