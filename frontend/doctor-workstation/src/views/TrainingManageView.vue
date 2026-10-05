<template>
  <section class="manage">
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <section class="panel" aria-labelledby="inv-title">
      <header class="panel-head">
        <h3 id="inv-title">场次邀请码</h3>
        <button type="button" :disabled="busy" @click="exportCsv">导出作答 CSV</button>
      </header>
      <form class="inline" @submit.prevent="addInvite">
        <label>场次名称 <input v-model="inviteForm.label" maxlength="64" placeholder="如 9月30日第1场" /></label>
        <label>人数上限 <input v-model.number="inviteForm.maxUses" type="number" min="1" max="500" /></label>
        <label>有效期至 <input v-model="inviteForm.expiresAt" type="datetime-local" /></label>
        <button type="submit" class="primary" :disabled="busy">生成邀请码</button>
      </form>
      <div v-if="newCode" class="code-once" role="status">
        <p>新邀请码：<strong>{{ newCode }}</strong></p>
        <p class="share-note">邀请码只显示这一次。把下面的注册链接发给本场学生，打开后邀请码会自动填入。</p>
        <div class="share-link-row">
          <input :value="inviteLink" readonly aria-label="学生注册链接" />
          <button type="button" @click="copyInviteLink">{{ copyLinkLabel }}</button>
        </div>
        <small>学生仍需自行设置匿名登录账号和密码；注册链接不会自动登录或发布案例。</small>
      </div>
      <table v-if="invites.length">
        <thead><tr><th>场次</th><th>已用 / 上限</th><th>有效期至</th><th>状态</th><th></th></tr></thead>
        <tbody>
          <tr v-for="inv in invites" :key="inv.id">
            <td>{{ inv.label }}</td><td>{{ inv.usedCount }} / {{ inv.maxUses }}</td><td>{{ fmt(inv.expiresAt) }}</td>
            <td>{{ inv.enabled ? '可用' : '已停用' }}</td>
            <td><button type="button" :disabled="busy" @click="toggleInvite(inv.id, !inv.enabled)">{{ inv.enabled ? '停用' : '启用' }}</button></td>
          </tr>
        </tbody>
      </table>
    </section>

    <section class="panel" aria-labelledby="new-title">
      <h3 id="new-title">从已确认的检查任务发布案例</h3>
      <p class="small">先在检查工作台完成 AI 识别并确认所见，再填写该检查单号与识别任务号。系统会复制当前确认版作为快照，之后改动原订单不影响案例。</p>
      <form class="grid" @submit.prevent="addCase">
        <label>检查单号 <input v-model.number="caseForm.orderId" type="number" min="1" required /></label>
        <label>识别任务号 <input v-model.number="caseForm.taskId" type="number" min="1" required /></label>
        <label>案例编号 <input v-model="caseForm.caseCode" maxlength="32" placeholder="如 US-ABN-01" required /></label>
        <label>标题 <input v-model="caseForm.title" maxlength="128" required /></label>
        <label>分类
          <select v-model="caseForm.category">
            <option v-for="(label, code) in TRAINING_CATEGORY_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>专题
          <select v-model="caseForm.topic">
            <option value="">稍后选择</option>
            <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
          </select>
        </label>
        <label>数据来源类型
          <select v-model="caseForm.provenanceType" required>
            <option value="" disabled>请选择</option>
            <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>来源与授权 <input v-model="caseForm.provenance" maxlength="255" placeholder="如 公开教学图像 / 已脱敏院内病例" required /></label>
        <label class="wide">派生说明（选填） <input v-model="caseForm.derivationNote" maxlength="255" placeholder="如 对原图做了裁剪或模糊" /></label>
        <button type="submit" class="primary" :disabled="busy">创建草稿</button>
      </form>
    </section>

    <section class="panel" aria-labelledby="staged-title">
      <h3 id="staged-title">从一次挂号创建分阶段病例</h3>
      <p class="small">填写挂号记录编号。系统读取该次就诊的问诊记录、开立的检查检验、已确认的检查 AI 所见和已完成的检验结果，复制为快照，不保留患者、挂号和单号。只能使用虚构患者、公开数据或已授权脱敏的病例。</p>
      <form class="grid" @submit.prevent="addStaged">
        <label>挂号记录编号 <input v-model.number="stagedForm.registrationId" type="number" min="1" required /></label>
        <label>案例编号 <input v-model="stagedForm.caseCode" maxlength="32" placeholder="如 SC-PNEU-01" required /></label>
        <label>标题 <input v-model="stagedForm.title" maxlength="128" placeholder="不要写患者姓名" required /></label>
        <label>分类
          <select v-model="stagedForm.category">
            <option v-for="(label, code) in TRAINING_CATEGORY_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>专题
          <select v-model="stagedForm.topic">
            <option value="">稍后选择</option>
            <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
          </select>
        </label>
        <label>数据来源类型
          <select v-model="stagedForm.provenanceType" required>
            <option value="" disabled>请选择</option>
            <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>来源与授权说明 <input v-model="stagedForm.provenance" maxlength="255" placeholder="如 虚构患者，教学演示" required /></label>
        <label class="wide">派生说明（选填） <input v-model="stagedForm.derivationNote" maxlength="255" /></label>
        <button type="submit" class="primary" :disabled="busy">创建草稿</button>
      </form>
    </section>

    <section class="panel" aria-labelledby="lab-title">
      <h3 id="lab-title">从一次挂号创建检验判读题</h3>
      <p class="small">系统读取该次就诊已完成的检验结果，只保留年龄、性别、主诉和检验数值，答案默认按报告标记和参考范围计算。学生只看报告，逐项判断偏高、偏低或正常。</p>
      <form class="grid" @submit.prevent="addLab">
        <label>挂号记录编号 <input v-model.number="labForm.registrationId" type="number" min="1" required /></label>
        <label>案例编号 <input v-model="labForm.caseCode" maxlength="32" placeholder="如 LAB-CBC-01" required /></label>
        <label>标题 <input v-model="labForm.title" maxlength="128" placeholder="不要写诊断" required /></label>
        <label>分组
          <select v-model="labForm.group">
            <option value="">稍后选择</option>
            <option v-for="[code, label] in TRAINING_GROUPS.LAB" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>专题
          <select v-model="labForm.topic">
            <option value="">稍后选择</option>
            <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
          </select>
        </label>
        <label>数据来源类型
          <select v-model="labForm.provenanceType" required>
            <option value="" disabled>请选择</option>
            <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
          </select>
        </label>
        <label>来源与授权说明 <input v-model="labForm.provenance" maxlength="255" placeholder="如 虚构数值，教学演示" required /></label>
        <button type="submit" class="primary" :disabled="busy">创建草稿</button>
      </form>
    </section>

    <MedicalReviewPanel />

    <section class="panel" aria-labelledby="cases-title">
      <h3 id="cases-title">案例与答案键</h3>
      <p v-if="!cases.length" class="small">还没有案例。</p>
      <article v-for="c in cases" :key="c.id" class="case">
        <header class="panel-head">
          <div><span class="code">{{ c.caseCode }}</span> <strong>{{ c.title }}</strong>
            <span class="small"> · {{ TYPE_LABEL[c.caseType] }} · {{ TRAINING_ORIGIN_LABEL[c.origin] }} · {{ TRAINING_TRACK_LABEL[c.track] }} / {{ c.group ? groupLabel(c.track, c.group) : '未选分组' }}
              · {{ TRAINING_CATEGORY_LABEL[c.category] }} · {{ c.topic ? TRAINING_TOPIC_LABEL[c.topic] : '未选专题' }} · {{ STATUS_LABEL[c.status] }} · 已提交 {{ c.submittedCount }} 人</span></div>
          <div class="row">
            <button v-if="c.status === 'DRAFT' && consentRequired(c)"
              type="button" :disabled="busy || !!c.consentStatus && ['PENDING', 'CONSENTED'].includes(c.consentStatus)"
              @click="requestConsent(c)">
              {{ c.consentStatus === 'PENDING' ? '等待患者确认' : c.consentStatus === 'CONSENTED' ? '已获患者授权' : '申请患者授权' }}
            </button>
            <button v-if="c.status === 'DRAFT' && c.caseType !== 'LAB_READING'" type="button" :disabled="busy" @click="saveKey(c.id)">保存答案键</button>
            <button v-if="c.status === 'DRAFT'" type="button" class="primary" :disabled="busy || !!publishBlock(c)"
              :title="publishBlock(c)" @click="setStatus(c.id, 'PUBLISHED')">发布</button>
            <button v-if="c.status === 'PUBLISHED'" type="button" :disabled="busy" @click="setStatus(c.id, 'RETIRED')">下线</button>
          </div>
        </header>
        <section v-if="c.origin === 'TEACHER'" class="assignment-box" aria-label="场次可见范围">
          <div class="assignment-head">
            <div><strong>可见场次</strong><span class="small">只有已分配场次的学生能看到并作答</span></div>
            <button type="button" :disabled="busy || !invites.length" @click="saveAssignments(c)">保存场次分配</button>
          </div>
          <p v-if="!invites.length" class="small">还没有可用场次，请先创建邀请码。</p>
          <div v-else class="assignment-options">
            <label v-for="invite in invites" :key="invite.id" class="assignment-option">
              <input type="checkbox" :checked="assignmentDraft(c).includes(invite.id)" :disabled="busy"
                @change="toggleAssignment(c, invite.id, ($event.target as HTMLInputElement).checked)" />
              <span>{{ invite.label }}</span><small>{{ invite.usedCount }} / {{ invite.maxUses }} 人</small>
            </label>
          </div>
          <p v-if="c.status === 'DRAFT' && c.assignedInviteIds && !c.assignedInviteIds.length" class="small assignment-warning">发布前至少选择一个场次。</p>
        </section>
        <ChallengeSettings :c="c" :busy="busy" :run="run" @saved="replaceCase" />
        <p v-if="c.status === 'DRAFT' && publishBlock(c)" class="small">发布前：{{ publishBlock(c) }}</p>
        <section v-if="consentRequired(c)" class="consent-box" aria-label="患者授权状态">
          <strong>患者授权</strong>
          <span>内容版本 {{ c.contentRevision || 1 }}</span>
          <span v-if="c.consentStatus === 'PENDING'" class="consent-pending">等待患者确认</span>
          <span v-else-if="c.consentStatus === 'CONSENTED'" class="consent-ok">已授权{{ c.consentExpiresAt ? `，有效至 ${fmt(c.consentExpiresAt)}` : '' }}</span>
          <span v-else-if="c.consentStatus === 'DECLINED'" class="consent-block">患者已拒绝，请修改内容后重新申请</span>
          <span v-else-if="c.consentStatus === 'EXPIRED'" class="consent-block">授权已过期，请重新申请</span>
          <span v-else-if="c.consentStatus === 'WITHDRAWN'" class="consent-block">授权已撤回，案例不能发布</span>
          <span v-else-if="c.consentStatus === 'SUPERSEDED'" class="consent-block">版本已变化，需要重新授权</span>
          <span v-else class="small">尚未申请</span>
        </section>
        <template v-if="c.caseType === 'LAB_READING'">
          <p class="small">来源：{{ c.provenanceType ? TRAINING_PROVENANCE_LABEL[c.provenanceType] : '未选择类型' }} · {{ c.provenance }}<template v-if="c.derivationNote">；{{ c.derivationNote }}</template></p>
          <LabReadingEditor :c="c" :busy="busy" :run="run" @saved="replaceCase" />
        </template>
        <template v-else-if="c.caseType === 'STAGED'">
          <p class="small">来源：{{ c.provenanceType ? TRAINING_PROVENANCE_LABEL[c.provenanceType] : '未选择类型' }} · {{ c.provenance }}<template v-if="c.derivationNote">；{{ c.derivationNote }}</template></p>
          <StagedCaseEditor :c="c" :busy="busy" :run="run" @saved="replaceCase" />
          <h4 class="sub">阶段 3 · 检查所见答案键</h4>
          <p v-if="!c.aiFindings.length" class="small">没有检查所见。</p>
        </template>
        <template v-else>
          <p class="small">来源类型：{{ c.provenanceType ? TRAINING_PROVENANCE_LABEL[c.provenanceType] : '未选择类型' }} · 检查单 {{ c.sourceOrderId }} / 任务 {{ c.sourceTaskId }} 第 {{ c.sourceVersion }} 版</p>
          <section class="privacy" aria-label="隐私核对">
            <label v-if="c.status === 'DRAFT'" class="inline-select">数据来源类型
              <select :value="c.provenanceType ?? ''" :disabled="busy" @change="setProvenance(c.id, ($event.target as HTMLSelectElement).value as TrainingProvenanceType)">
                <option value="" disabled>请选择</option>
                <option v-for="(label, code) in TRAINING_PROVENANCE_LABEL" :key="code" :value="code">{{ label }}</option>
              </select>
            </label>
            <p v-if="c.privacyHits?.length" class="hits" role="alert">以下内容可能含该患者的身份信息，请先修改：{{ c.privacyHits.join('、') }}</p>
            <p v-else class="small">自动扫描未发现该患者的姓名、电话、用户名或挂号号。扫描不能代替人工核对。</p>
            <label class="confirm">
              <input type="checkbox" :checked="!!c.privacyConfirmedAt" :disabled="c.status !== 'DRAFT' || busy || !!c.privacyHits?.length"
                @change="confirmPrivacy(c.id, ($event.target as HTMLInputElement).checked)" />
              我已核对全部学生可见内容和图像，不含可识别患者身份的信息
            </label>
            <p v-if="c.privacyConfirmedAt" class="small">已确认：{{ c.privacyConfirmedAt.replace('T', ' ').slice(0, 16) }}。之后任何修改都会清除确认。</p>
          </section>
        </template>
        <div v-for="(f, i) in c.aiFindings" :key="i" class="key-row">
          <p><strong>第 {{ i + 1 }} 条</strong> {{ f.structure }}：{{ f.description }} <span class="small">来源 {{ f.sourceRefs?.join('、') || '未标注' }}</span></p>
          <fieldset :disabled="c.status !== 'DRAFT' || busy">
            <legend class="sr-only">第 {{ i + 1 }} 条答案键</legend>
            <label><input v-model="keyDraft(c)[i].expected" type="radio" :name="`k${c.id}-${i}`" value="ACCEPT" /> 应采纳</label>
            <label><input v-model="keyDraft(c)[i].expected" type="radio" :name="`k${c.id}-${i}`" value="REJECT" /> 应拒绝</label>
            <span class="reasons">
              <label v-for="(label, code) in TRAINING_REASON_LABEL" :key="code"><input v-model="keyDraft(c)[i].keyReasons" type="checkbox" :value="code" /> {{ label }}</label>
            </span>
            <input v-model="keyDraft(c)[i].note" class="key-note" maxlength="200" placeholder="一句说明，提交后展示给学生" />
          </fieldset>
        </div>
        <label v-if="c.caseType !== 'LAB_READING'" class="wide small">AI 与教师版的差异说明
          <textarea v-model="noteDraft[c.id]" rows="2" maxlength="500" :disabled="c.status !== 'DRAFT' || busy" />
        </label>
      </article>
    </section>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import StagedCaseEditor from '@/components/training/StagedCaseEditor.vue'
import LabReadingEditor from '@/components/training/LabReadingEditor.vue'
import ChallengeSettings from '@/components/training/ChallengeSettings.vue'
import MedicalReviewPanel from '@/components/training/MedicalReviewPanel.vue'
import { createInvite, createLabReadingCase, createStagedCase, createTeacherCase, downloadTrainingCsv, listInvites, listTeacherCases, requestTrainingConsent, updateCaseAssignments, updateInvite, updateTeacherCase } from '@/composables/useTraining'
import {
  TRAINING_CATEGORY_LABEL, TRAINING_GROUPS, TRAINING_ORIGIN_LABEL, TRAINING_PROVENANCE_LABEL, TRAINING_REASON_LABEL, TRAINING_TOPICS, TRAINING_TOPIC_LABEL,
  TRAINING_TRACK_LABEL, groupLabel,
} from '@/types/training'
import type { TrainingAnswerKey, TrainingCaseStatus, TrainingCaseType, TrainingCategory, TrainingInvite, TrainingProvenanceType, TrainingTeacherCase, TrainingTopic } from '@/types/training'

const STATUS_LABEL: Record<TrainingCaseStatus, string> = { DRAFT: '草稿', PUBLISHED: '已发布', RETIRED: '已下线' }
const TYPE_LABEL: Record<TrainingCaseType, string> = { STAGED: '分阶段病例', EXAM_FINDINGS: '单次检查', LAB_READING: '检验判读' }

const invites = ref<TrainingInvite[]>([]), cases = ref<TrainingTeacherCase[]>([])
const busy = ref(false), error = ref(''), newCode = ref(''), inviteLink = ref(''), copyLinkLabel = ref('复制注册链接')
const inviteForm = reactive({ label: '', maxUses: 40, expiresAt: defaultExpiry() })
const caseForm = reactive({ orderId: undefined as number | undefined, taskId: undefined as number | undefined, caseCode: '', title: '', category: 'ABNORMAL' as TrainingCategory, topic: '' as TrainingTopic | '', provenanceType: '' as TrainingProvenanceType | '', provenance: '', derivationNote: '' })
const stagedForm = reactive({ registrationId: undefined as number | undefined, caseCode: '', title: '', category: 'ABNORMAL' as TrainingCategory, topic: '' as TrainingTopic | '', provenanceType: '' as TrainingProvenanceType | '', provenance: '', derivationNote: '' })
const labForm = reactive({ registrationId: undefined as number | undefined, caseCode: '', title: '', group: '', topic: '' as TrainingTopic | '', provenanceType: '' as TrainingProvenanceType | '', provenance: '' })
const keyDrafts = reactive<Record<number, TrainingAnswerKey[]>>({})
const assignmentDrafts = reactive<Record<number, number[]>>({})
const noteDraft = reactive<Record<number, string>>({})

function defaultExpiry() {
  const d = new Date(Date.now() + 8 * 3600_000)
  return new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)
}
/** Tooltip and hint for a disabled publish button; undefined when the case can be published. */
function publishBlock(c: TrainingTeacherCase): string | undefined {
  if (!c.topic || !c.difficulty) return '请先选择专题和难度星级并保存挑战设置'
  // Single-exam cases fall back to their profile group on the server.
  if (!c.group && c.caseType !== 'EXAM_FINDINGS') return '请先选择分组并保存挑战设置'
  if (c.origin === 'TEACHER' && Array.isArray(c.assignedInviteIds) && !c.assignedInviteIds.length) return '请先分配至少一个实训场次'
  if (c.caseType === 'EXAM_FINDINGS' && keyUnsaved(c)) return '答案键有未保存的修改，请先保存答案键'
  if (!c.provenanceType) return '请先选择数据来源类型'
  if (c.privacyHits?.length) return '请先清除隐私扫描命中项'
  if (!c.privacyConfirmedAt) return '请先完成隐私核对'
  if (consentRequired(c) && c.consentStatus !== 'CONSENTED') {
    if (c.consentStatus === 'PENDING') return '请等待患者确认授权'
    if (c.consentStatus === 'SUPERSEDED') return '版本已变化，需要重新授权'
    if (c.consentStatus === 'DECLINED') return '患者已拒绝当前版本授权，请修改内容后重新申请'
    if (c.consentStatus === 'EXPIRED') return '患者授权已过期，请重新申请'
    if (c.consentStatus === 'WITHDRAWN') return '患者已撤回授权，不能发布'
    return '请先申请患者授权'
  }
  return undefined
}
function consentRequired(c: TrainingTeacherCase) {
  // New API responses always include the nullable consentStatus field. Keep old local fixtures readable;
  // the server remains the final publication gate for legacy responses without this metadata.
  return c.provenanceType === 'AUTHORIZED_DEIDENTIFIED' && Object.prototype.hasOwnProperty.call(c, 'consentStatus')
}
/** The single-exam key is edited here; a draft that differs from what is saved has to be saved (and re-confirmed) first. */
function keyUnsaved(c: TrainingTeacherCase) {
  if (!keyDrafts[c.id]) return false
  const saved = (c.answerKey || []).map(k => ({ findingIndex: k.findingIndex, expected: k.expected, keyReasons: [...(k.keyReasons || [])].sort(), note: (k.note || '').trim() }))
  const draft = keyPayload(c).map(k => ({ ...k, keyReasons: [...k.keyReasons].sort() }))
  const norm = (ks: typeof draft) => JSON.stringify([...ks].sort((a, b) => a.findingIndex - b.findingIndex))
  return norm(draft) !== norm(saved) || (noteDraft[c.id]?.trim() || '') !== (c.disagreementNote || '')
}
function fmt(v: string) { return v ? v.replace('T', ' ').slice(0, 16) : '—' }

function keyDraft(c: TrainingTeacherCase): TrainingAnswerKey[] {
  if (!keyDrafts[c.id]) {
    keyDrafts[c.id] = c.aiFindings.map((_, i) => {
      const k = c.answerKey?.find(x => x.findingIndex === i)
      return { findingIndex: i, expected: k?.expected as TrainingAnswerKey['expected'], keyReasons: [...(k?.keyReasons || [])], note: k?.note || '' }
    })
    noteDraft[c.id] = c.disagreementNote || ''
  }
  return keyDrafts[c.id]
}

async function run(task: () => Promise<void>) {
  busy.value = true; error.value = ''
  try { await task() } catch (e) { error.value = (e as Error).message } finally { busy.value = false }
}

function replaceCase(next: TrainingTeacherCase) {
  cases.value = cases.value.some(c => c.id === next.id) ? cases.value.map(c => c.id === next.id ? next : c) : [...cases.value, next]
  delete keyDrafts[next.id]
  if (next.assignedInviteIds) assignmentDrafts[next.id] = [...next.assignedInviteIds]
}

async function load() {
  await run(async () => {
    const [inv, cs] = await Promise.all([listInvites(), listTeacherCases()])
    invites.value = inv || []; cases.value = cs || []
    Object.keys(assignmentDrafts).forEach(id => delete assignmentDrafts[Number(id)])
    cases.value.forEach(c => { if (c.assignedInviteIds) assignmentDrafts[c.id] = [...c.assignedInviteIds] })
  })
}

function addInvite() {
  return run(async () => {
    if (!inviteForm.label.trim()) throw new Error('请填写场次名称')
    const created = await createInvite({ label: inviteForm.label.trim(), maxUses: inviteForm.maxUses, expiresAt: inviteForm.expiresAt })
    newCode.value = created.code || ''
    inviteLink.value = created.code ? buildStudentRegisterLink(created.code) : ''
    copyLinkLabel.value = '复制注册链接'
    invites.value = [{ ...created, code: null }, ...invites.value]
    inviteForm.label = ''
  })
}

function buildStudentRegisterLink(code: string) {
  const base = import.meta.env.BASE_URL.replace(/\/$/, '')
  return `${window.location.origin}${base}/student-register?invite=${encodeURIComponent(code)}`
}

async function copyInviteLink() {
  if (!inviteLink.value) return
  try {
    await navigator.clipboard.writeText(inviteLink.value)
    copyLinkLabel.value = '已复制'
    window.setTimeout(() => { copyLinkLabel.value = '复制注册链接' }, 1800)
  } catch {
    copyLinkLabel.value = '请手动复制'
  }
}

function toggleInvite(id: number, enabled: boolean) {
  return run(async () => {
    const next = await updateInvite(id, { enabled })
    invites.value = invites.value.map(i => i.id === id ? next : i)
  })
}

function addCase() {
  return run(async () => {
    if (!caseForm.orderId || !caseForm.taskId) throw new Error('请填写检查单号和识别任务号')
    if (!caseForm.provenanceType) throw new Error('请选择数据来源类型')
    replaceCase(await createTeacherCase({ ...caseForm, orderId: caseForm.orderId, taskId: caseForm.taskId, provenanceType: caseForm.provenanceType as TrainingProvenanceType,
      topic: caseForm.topic || undefined, derivationNote: caseForm.derivationNote || undefined }))
    Object.assign(caseForm, { orderId: undefined, taskId: undefined, caseCode: '', title: '', topic: '', provenanceType: '', provenance: '', derivationNote: '' })
  })
}

function addStaged() {
  return run(async () => {
    if (!stagedForm.registrationId) throw new Error('请填写挂号记录编号')
    if (!stagedForm.provenanceType) throw new Error('请选择数据来源类型')
    replaceCase(await createStagedCase({ ...stagedForm, registrationId: stagedForm.registrationId, provenanceType: stagedForm.provenanceType,
      caseCode: stagedForm.caseCode.trim().toUpperCase(), topic: stagedForm.topic || undefined, derivationNote: stagedForm.derivationNote || undefined }))
    Object.assign(stagedForm, { registrationId: undefined, caseCode: '', title: '', topic: '', provenanceType: '', provenance: '', derivationNote: '' })
  })
}

function addLab() {
  return run(async () => {
    if (!labForm.registrationId) throw new Error('请填写挂号记录编号')
    if (!labForm.provenanceType) throw new Error('请选择数据来源类型')
    replaceCase(await createLabReadingCase({ registrationId: labForm.registrationId, caseCode: labForm.caseCode.trim().toUpperCase(), title: labForm.title,
      provenanceType: labForm.provenanceType, provenance: labForm.provenance, topic: labForm.topic || undefined, group: labForm.group || undefined }))
    Object.assign(labForm, { registrationId: undefined, caseCode: '', title: '', group: '', topic: '', provenanceType: '', provenance: '' })
  })
}

function keyPayload(c: TrainingTeacherCase) {
  return keyDraft(c).filter(k => k.expected).map(k => ({ ...k, note: k.note.trim() }))
}

function saveKey(id: number) {
  const c = cases.value.find(x => x.id === id)!
  return run(async () => { replaceCase(await updateTeacherCase(id, { answerKey: keyPayload(c), disagreementNote: noteDraft[id]?.trim() || '' })) })
}

function setStatus(id: number, status: TrainingCaseStatus) {
  const c = cases.value.find(x => x.id === id)!
  // Only the status: keys are saved beforehand (publishBlock checks it), and re-sending content would clear the privacy confirmation.
  if (status === 'PUBLISHED' && publishBlock(c)) return
  return run(async () => { replaceCase(await updateTeacherCase(id, { status })) })
}

/** Single-exam drafts created before the field existed get their data source type here. */
function setProvenance(id: number, provenanceType: TrainingProvenanceType) {
  return run(async () => { replaceCase(await updateTeacherCase(id, { provenanceType })) })
}

function confirmPrivacy(id: number, checked: boolean) {
  return run(async () => { replaceCase(await updateTeacherCase(id, { privacyConfirmed: checked })) })
}

function assignmentDraft(c: TrainingTeacherCase) {
  return assignmentDrafts[c.id] ?? (assignmentDrafts[c.id] = [...(c.assignedInviteIds || [])])
}
function toggleAssignment(c: TrainingTeacherCase, inviteId: number, checked: boolean) {
  const next = assignmentDraft(c).filter(id => id !== inviteId)
  if (checked) next.push(inviteId)
  assignmentDrafts[c.id] = next
}
function saveAssignments(c: TrainingTeacherCase) {
  return run(async () => { replaceCase(await updateCaseAssignments(c.id, assignmentDraft(c))) })
}

function requestConsent(c: TrainingTeacherCase) {
  return run(async () => {
    const next = await requestTrainingConsent(c.id, ['TEXT', 'MEDIA', 'AI_PROCESSING'])
    replaceCase({ ...c, consentStatus: next.status, consentExpiresAt: next.expiresAt, consentDecidedAt: next.decidedAt })
  })
}

function exportCsv() { return run(downloadTrainingCsv) }

onMounted(load)
</script>

<style scoped>
.manage { max-width: 1120px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
.assignment-box { padding: 12px 14px; border: 1px solid var(--border); border-radius: 8px; background: var(--surface-muted, #f7faf8); }
.assignment-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.assignment-head strong { display: block; }
.assignment-head .small { display: block; margin-top: 3px; }
.assignment-options { display: flex; flex-wrap: wrap; gap: 8px 16px; margin-top: 10px; }
.assignment-option { display: inline-flex; align-items: center; gap: 6px; color: var(--fg); }
.assignment-option small { color: var(--muted); }
.assignment-warning { margin: 8px 0 0; color: var(--warning, #a16207); }
.panel { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; }
.panel h3 { margin: 0 0 10px; font-size: 16px; }
.panel-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.inline, .grid { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; margin-bottom: 10px; }
.grid label { flex: 1 1 200px; }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
.wide { flex-basis: 100%; }
input, select, textarea { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 14px; background: var(--surface); color: var(--fg); }
textarea { height: auto; padding: 6px 10px; }
input[type=radio], input[type=checkbox] { height: auto; }
button { height: 34px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--border); }
.code-once { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); font-size: 14px; }
.code-once strong { font-family: var(--font-mono); font-size: 18px; letter-spacing: 1px; }
.code-once p { margin: 0 0 7px; }
.code-once .share-note { font-size: 12px; color: var(--muted); }
.code-once small { display: block; color: var(--muted); font-size: 11px; line-height: 1.5; }
.share-link-row { display: flex; gap: 8px; margin: 8px 0 5px; }
.share-link-row input { flex: 1; min-width: 0; font: 12px var(--font-mono); }
.case { border-top: 1px solid var(--border); padding-top: 12px; margin-top: 12px; }
.code { font-family: var(--font-mono); font-size: 12px; color: var(--muted); }
.small { font-size: 12px; color: var(--muted); margin: 4px 0; }
.row { display: flex; gap: 8px; }
.consent-box { display: flex; align-items: center; flex-wrap: wrap; gap: 8px 14px; margin: 10px 0; padding: 9px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); font-size: 13px; }
.consent-pending { color: var(--muted); }
.consent-ok { color: var(--success, #21663c); }
.consent-block { color: var(--danger); }
.key-row { padding: 8px 0; border-bottom: 1px dashed var(--border); }
.key-row p { margin: 0 0 6px; font-size: 14px; }
fieldset { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }
fieldset label { flex-direction: row; align-items: center; gap: 4px; }
.reasons { display: flex; flex-wrap: wrap; gap: 8px; }
.key-note { flex: 1 1 260px; }
.sub { margin: 12px 0 4px; font-size: 14px; }
.privacy { margin: 10px 0; padding: 10px 12px; border-radius: var(--radius-sm); background: var(--warning-soft); display: flex; flex-direction: column; gap: 6px; }
.hits { margin: 0; color: var(--danger); font-size: 13px; }
.inline-select { flex-direction: row; align-items: center; gap: 8px; font-size: 13px; }
.confirm { flex-direction: row; align-items: center; gap: 6px; color: var(--fg); font-size: 14px; }
.error { color: var(--danger); margin: 0; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
