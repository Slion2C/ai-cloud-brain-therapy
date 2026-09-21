<template>
  <div class="record-page">
    <!-- 返回导航 -->
    <div class="back-nav">
      <button class="btn btn-ghost btn-sm" @click="goBack">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><path d="M12 4l-5 6 5 6"/></svg>
        返回列表
      </button>
    </div>

    <ArchiveComparisonEntry v-if="showAttachments" :order-id="Number(orderId)" @open="openComparison" />
    <div v-if="acceptedComparisonId" class="comparison-adoption" role="status">
      已应用前后对比摘要，提交时将再次校验资料版本。<button type="button" @click="removeComparison">撤销对比摘要采用</button>
    </div>
    <p v-if="comparisonError" class="comparison-error" role="alert">{{ comparisonError }}</p>
    <div class="record-layout" :class="{ 'has-attachments': showAttachments }">
    <!-- 订单信息卡片 -->
    <div class="section-card order-card">
      <div class="order-header">
        <div class="order-header-left">
          <div class="order-type-badge" :class="orderType === 'lab' ? 'type-lab' : 'type-exam'">
            {{ orderType === 'lab' ? '检验' : '影像' }}
          </div>
          <div>
            <h2 class="order-title">{{ detail?.itemName || '未知项目' }}</h2>
            <div class="order-meta">
              <span class="order-no-label">编号 {{ detail?.orderNo || '—' }}</span>
              <span class="sep">·</span>
              <span>{{ detail?.patientName || '未知患者' }}</span>
              <span class="sep">·</span>
              <span>{{ detail?.departmentName || '—' }}</span>
              <span class="sep">·</span>
              <span>开单医生 {{ detail?.applyDoctorName || '—' }}</span>
            </div>
          </div>
        </div>
        <div class="order-header-right">
          <span class="status-badge" :class="statusClass(detail?.status)">{{ statusLabel(detail?.status) }}</span>
        </div>
      </div>

      <div class="order-detail-grid">
        <div class="detail-item diagnosis-item">
          <span class="detail-label">临床诊断</span>
          <span class="detail-value">{{ detail?.clinicalDiagnosis || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">检查目的</span>
          <span class="detail-value">{{ detail?.purpose || '—' }}</span>
        </div>
        <div class="detail-item">
          <span class="detail-label">备注</span>
          <span class="detail-value">{{ detail?.remark || '—' }}</span>
        </div>
      </div>
    </div>

    <!-- 未开始：展示开始按钮 -->
    <div v-if="detail?.status === 'PENDING'" class="section-card pending-card">
      <div class="section-body" style="text-align:center;padding:40px 20px;">
        <svg viewBox="0 0 24 24" width="48" height="48" fill="none" stroke="var(--muted)" stroke-width="1.2" style="margin:0 auto 16px;">
          <circle cx="12" cy="12" r="9"/>
          <path d="M10 8l6 4-6 4V8z"/>
        </svg>
        <h3 style="font:600 16px/1.4 var(--font-display);margin-bottom:6px;">准备{{ isLabMode ? '检验' : '检查' }}</h3>
        <p style="font:400 13px/1.5 var(--font-body);color:var(--muted);margin-bottom:20px;">
          点击下方按钮开始{{ isLabMode ? '检验' : '检查' }}，然后录入结果
        </p>
        <button class="btn btn-primary btn-lg" :disabled="starting" @click="handleStart">
          <span v-if="starting" class="spinner spinner-sm" aria-hidden="true"></span>
          {{ starting ? '启动中…' : (isLabMode ? '开始检验' : '开始检查') }}
        </button>
      </div>
    </div>

    <!-- 附件上传（仅检查医生 · 进行中） -->
    <div v-if="showAttachments" class="section-card attachment-card">
      <div class="section-title">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14"/></svg>
        影像工作区
        <span class="section-caption">{{ attachments.length ? `已上传 ${attachments.length} 个附件` : '待上传影像' }}</span>
        <el-tag v-if="examType" size="small" type="info" effect="plain" class="type-tag">{{ examType }}</el-tag>
      </div>
      <div class="section-body">
        <ExamAttachmentUploader
          v-if="detail?.orderId"
          :order-id="detail.orderId"
          workspace
          @change="onAttachmentChange"
        />
      </div>
    </div>

    <!-- 进行中：结果录入表单 -->
    <div v-if="detail?.status === 'PROCESSING'" class="section-card processing-card">
      <div class="section-title">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><path d="M4 10h12M10 4v12"/></svg>
        {{ isLabMode ? '检验报告' : '检查报告' }}
        <span class="section-caption">{{ isLabMode ? '检验结果录入' : '检查结果录入' }}</span>
      </div>
      <div class="section-body">
        <ExamAiWorkspace v-if="orderType === 'exam' && detail" :order-id="detail.orderId"
          :profile="(detail as ExamDoctorOrderDetail).examProfileCode" :attachments="attachments"
          @adopted="onDraftAdopted" @invalidated="onDraftInvalidated" />
        <!-- 检查/检验结果 -->
        <div class="form-group summary-group">
          <label for="result-summary" class="required">{{ isLabMode ? '检验结果' : '检查结果' }}</label>
          <textarea
            id="result-summary"
            v-model="form.summary"
            rows="4"
            :placeholder="'请输入' + (isLabMode ? '检验结果' : '检查报告内容') + '…'"
            class="form-control"
          ></textarea>
        </div>

        <!-- 异常标记（与结果在同一视觉层级的独立字段） -->
        <div class="form-group">
          <label for="result-abnormal">异常标记</label>
          <div class="abnormal-input-row">
            <input
              id="result-abnormal"
              v-model="form.abnormalFlags"
              type="text"
              class="form-control"
              :placeholder="isLabMode ? '描述异常指标，如「白细胞偏高」' : '描述异常所见，无异常可留空'"
            />
            <span v-if="form.abnormalFlags" class="abnormal-badge" :class="abnormalRiskClass">
              {{ form.abnormalFlags ? '有异常' : '未见异常' }}
            </span>
          </div>
        </div>

        <!-- 医生解读 -->
        <div class="form-group interpretation-group">
          <label for="result-interpretation">医生解读</label>
          <textarea
            id="result-interpretation"
            v-model="form.doctorInterpretation"
            rows="3"
            placeholder="输入医生对结果的解读和建议…"
            class="form-control"
          ></textarea>
        </div>

        <!-- AI 辅助解读 -->
        <div v-if="orderType === 'lab'" class="form-group ai-block">
          <div class="ai-field-header">
            <label>
              <el-tag size="small" type="primary" effect="light" class="ai-tag">AI 辅助</el-tag>
              辅助解读
            </label>
            <button
              type="button"
              class="btn btn-sm btn-outline"
              :disabled="aiLoading || !form.summary.trim()"
              @click="requestAiInterpret"
            >
              <span v-if="aiLoading" class="spinner spinner-sm" aria-hidden="true"></span>
              <svg v-else viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><path d="M10 2l1.5 4.5L16 8l-4.5 1.5L10 14l-1.5-4.5L4 8l4.5-1.5L10 2z"/><path d="M4 16l3-1.5M16 16l-3-1.5"/></svg>
              {{ aiLoading ? '解读中…' : (form.aiInterpretation ? '重新解读' : 'AI 解读') }}
            </button>
          </div>

          <div v-if="form.aiInterpretation" class="ai-result-box" :class="{ 'confirmed': aiConfirmed }">
            <div class="ai-result-text">{{ form.aiInterpretation }}</div>
            <div class="ai-actions">
              <el-button
                size="small"
                type="primary"
                :disabled="aiConfirmed"
                @click="applyAiToDoctor"
              >
                {{ aiConfirmed ? '已应用到医生解读' : '应用到医生解读' }}
              </el-button>
              <el-button size="small" plain @click="discardAi">忽略</el-button>
              <el-tag
                v-if="!aiConfirmed"
                type="warning"
                size="small"
                effect="plain"
                class="unconfirmed-badge"
              >AI 建议未确认使用</el-tag>
            </div>
          </div>
          <div v-else class="ai-empty">
            <p>点击「AI 解读」由 AI 结合结果摘要与已上传影像生成候选解读，供医生审查后使用</p>
          </div>

          <p v-if="aiModelInfo" class="ai-model-hint">{{ aiModelInfo }}</p>
        </div>
      </div>

      <!-- 底部操作栏 -->
      <div class="form-footer">
        <span class="char-count">
          {{ form.summary.length }} 字
          <span v-if="!form.summary.trim()" class="hint-required">（必填）</span>
        </span>
        <div class="footer-actions">
          <button type="button" class="btn btn-secondary" @click="goBack">取消</button>
          <button
            type="button"
            class="btn btn-primary"
            :disabled="submitting || !form.summary.trim() || !form.doctorInterpretation.trim()"
            @click="submitResult"
          >
            <span v-if="submitting" class="spinner spinner-sm" aria-hidden="true"></span>
            {{ submitting ? '提交中…' : '提交完成' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 已完成：展示结果详情 -->
    <div v-if="detail?.status === 'COMPLETED'" class="section-card completed-card">
      <div class="section-title">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><circle cx="10" cy="10" r="7"/><path d="M7 10l2 2 4-4"/></svg>
        检查结果
      </div>
      <div class="section-body">
        <div class="result-field">
          <div class="result-field-label">{{ isLabMode ? '检验结果' : '检查结果' }}</div>
          <div class="result-field-value">{{ resultData?.summary || resultData?.resultSummary || '—' }}</div>
        </div>
        <div class="result-field" v-if="resultData?.abnormalFlags">
          <div class="result-field-label">异常标记</div>
          <div class="result-field-value">
            <span class="abnormal-badge" :class="resultData.abnormalFlags ? 'abnormal-yes' : 'abnormal-no'">
              {{ resultData.abnormalFlags }}
            </span>
          </div>
        </div>
        <div class="result-field" v-if="resultData?.doctorInterpretation">
          <div class="result-field-label">医生解读</div>
          <div class="result-field-value">{{ resultData.doctorInterpretation }}</div>
        </div>
        <div class="result-field" v-if="resultData?.aiInterpretation">
          <div class="result-field-label">AI 辅助解读</div>
          <div class="result-field-value ai-text">{{ resultData.aiInterpretation }}</div>
        </div>
      </div>
      <div class="result-completed-footer">
        <svg viewBox="0 0 20 20" fill="none" stroke="var(--success)" stroke-width="1.5" width="14" height="14"><circle cx="10" cy="10" r="7"/><path d="M7 10l2 2 4-4"/></svg>
        结果已于 {{ formatTime(resultData?.completedAt) }} 提交完成
      </div>
    </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { getDoctorInfo } from '@/api/client'
import ExamAttachmentUploader from '@/components/exam/ExamAttachmentUploader.vue'
import ExamAiWorkspace from '@/components/exam/ExamAiWorkspace.vue'
import ArchiveComparisonEntry from '@/components/exam/ArchiveComparisonEntry.vue'
import { archiveApi } from '@/api/examArchive'
import type { ReportData } from '@/types/examAi'
import { inferExamType } from '@/utils/examType'
import type {
  ExamDoctorOrderDetail, LabDoctorOrderDetail,
  ExamDoctorCompleteRequest, LabDoctorCompleteRequest,
  LabAiInterpretRequest,
  ExamAttachmentItem,
} from '@/types'

const route = useRoute()
const router = useRouter()
const {
  fetchExamDoctorOrderDetail, fetchLabDoctorOrderDetail,
  startExamOrder, startLabOrder,
  completeExamOrder, completeLabOrder,
  interpretLabResult,
} = useDoctorOrder()

// ── 角色判断 ──
const doctorInfo = getDoctorInfo()
const isLabMode = computed(() => doctorInfo?.roleId === 'lab')

const orderId = route.params.id as string
const detail = ref<ExamDoctorOrderDetail | LabDoctorOrderDetail | null>(null)
const orderType = ref<'exam' | 'lab'>('exam')
const resultData = ref<any>(null)

const starting = ref(false)
const submitting = ref(false)
const aiLoading = ref(false)
const aiModelInfo = ref('')
const aiConfirmed = ref(false)
const attachments = ref<ExamAttachmentItem[]>([])
const acceptedDraftId = ref<number>()
const acceptedComparisonId=ref<number>(),comparisonVersion=ref<number>(),comparisonText=ref(''),comparisonError=ref('')
const draftKey=`exam-record-draft:${doctorInfo?.id || doctorInfo?.username || 'current'}:${orderId}`
let restoring=true
function saveRecordDraft(){
  if(restoring||orderType.value!=='exam'||detail.value?.status!=='PROCESSING')return
  try{sessionStorage.setItem(draftKey,JSON.stringify({form:{...form},acceptedDraftId:acceptedDraftId.value,beforeAdoption,acceptedComparisonId:acceptedComparisonId.value,comparisonVersion:comparisonVersion.value,comparisonText:comparisonText.value}))}catch{comparisonError.value='浏览器无法保留草稿，请先复制手工报告再离开页面'}
}
function openComparison(previousId:number){saveRecordDraft();if(comparisonError.value)return;void router.push({path:'/exam-comparison',query:{previous:previousId,current:orderId,from:'record'}})}
function removeComparison(){
  if(comparisonText.value&&form.doctorInterpretation.includes(comparisonText.value))form.doctorInterpretation=form.doctorInterpretation.replace(comparisonText.value,'').trim()
  else if(comparisonText.value){comparisonError.value='对比段落已被编辑，请手工删除该段后再撤销采用';return}
  if(beforeAdoption&&comparisonText.value)beforeAdoption.doctorInterpretation=beforeAdoption.doctorInterpretation.replace(comparisonText.value,'').trim()
  acceptedComparisonId.value=undefined;comparisonVersion.value=undefined;comparisonText.value='';comparisonError.value='';saveRecordDraft()
}
async function restoreRecordDraft(){
  if(orderType.value!=='exam'||detail.value?.status!=='PROCESSING'){restoring=false;return}
  try{const raw=sessionStorage.getItem(draftKey);if(raw){const saved=JSON.parse(raw);Object.assign(form,saved.form);acceptedDraftId.value=saved.acceptedDraftId;beforeAdoption=saved.beforeAdoption;acceptedComparisonId.value=saved.acceptedComparisonId;comparisonVersion.value=saved.comparisonVersion;comparisonText.value=saved.comparisonText||''}
    const incoming=Number(route.query.comparisonTask)
    if(Number.isSafeInteger(incoming)&&incoming>0){const task=await archiveApi.task(incoming);if(task.currentOrderId!==Number(orderId)||!['CONFIRMED','APPLIED'].includes(task.status))throw new Error('对比结果已过期或不属于本次检查，请重新核对')
      const applied=await archiveApi.apply(task.id,task.version)
      if(acceptedComparisonId.value!==applied.taskId||comparisonVersion.value!==applied.version){
        if(comparisonText.value){if(!form.doctorInterpretation.includes(comparisonText.value))throw new Error('此前对比段落已被编辑，请先手工整理并撤销旧采用，再应用新结果');form.doctorInterpretation=form.doctorInterpretation.replace(comparisonText.value,'').trim()}
        form.doctorInterpretation=[form.doctorInterpretation,applied.text].filter(Boolean).join('\n\n');comparisonText.value=applied.text;acceptedComparisonId.value=applied.taskId;comparisonVersion.value=applied.version
      }
      await router.replace({path:route.path,query:{}})
    }
  }catch(e){comparisonError.value=(e as Error).message}finally{restoring=false;saveRecordDraft()}
}
let beforeAdoption: { summary: string; doctorInterpretation: string } | undefined
function onDraftAdopted(id: number, report: ReportData) {
  if (!beforeAdoption) beforeAdoption = { summary: form.summary, doctorInterpretation: comparisonText.value ? form.doctorInterpretation.replace(comparisonText.value,'').trim() : form.doctorInterpretation }
  acceptedDraftId.value = id
  form.summary = report.findings
  form.doctorInterpretation = [report.impression, report.recommendations, report.limitations].filter(Boolean).join('\n\n')
  if(acceptedComparisonId.value&&comparisonText.value)form.doctorInterpretation+='\n\n'+comparisonText.value
  form.aiInterpretation = [report.findings, report.impression, report.recommendations, report.limitations].filter(Boolean).join('\n\n')
  ElMessage.success('已采用草稿，请核对编辑后提交')
}
function onDraftInvalidated() {
  acceptedDraftId.value = undefined
  form.aiInterpretation = ''
  if (beforeAdoption) {
    form.summary = beforeAdoption.summary
    form.doctorInterpretation = beforeAdoption.doctorInterpretation
    if(acceptedComparisonId.value&&comparisonText.value&&!form.doctorInterpretation.includes(comparisonText.value))form.doctorInterpretation+='\n\n'+comparisonText.value
    beforeAdoption = undefined
    ElMessage.info('草稿已撤销，报告恢复到采用前内容，请重新核对')
  }
}

const form = reactive({
  summary: '',
  abnormalFlags: '',
  doctorInterpretation: '',
  aiInterpretation: '',
})
watch(form,saveRecordDraft,{deep:true,flush:'sync'})
onBeforeUnmount(saveRecordDraft)

// 检查进行中展示影像与报告双栏工作区。
const showAttachments = computed(() =>
  orderType.value === 'exam' && detail.value?.status === 'PROCESSING'
)

// ── 检查类型（用于 AI 请求与附件 tag）──
const examType = computed(() => {
  if (orderType.value !== 'exam' || !detail.value) return ''
  return inferExamType(
    (detail.value as ExamDoctorOrderDetail).itemName,
    (detail.value as ExamDoctorOrderDetail).departmentName,
  )
})

function onAttachmentChange(items: ExamAttachmentItem[]) {
  attachments.value = items
}

function applyAiToDoctor() {
  if (!form.aiInterpretation.trim()) return
  const existing = form.doctorInterpretation.trim()
  const separator = existing ? '\n\n' : ''
  form.doctorInterpretation = existing + separator + form.aiInterpretation.trim()
  aiConfirmed.value = true
  ElMessage.success('AI 建议已应用到医生解读')
}

function discardAi() {
  form.aiInterpretation = ''
  aiConfirmed.value = false
  aiModelInfo.value = ''
}

// ── 异常标记风险色 ──
const abnormalRiskClass = computed(() => {
  return form.abnormalFlags ? 'abnormal-yes' : 'abnormal-no'
})

// ── 状态辅助 ──
function statusClass(s?: string): string {
  const map: Record<string, string> = {
    PENDING: 'status-pending',
    PROCESSING: 'status-processing',
    COMPLETED: 'status-done',
  }
  return map[s || ''] || ''
}
function statusLabel(s?: string): string {
  const map: Record<string, string> = {
    PENDING: isLabMode.value ? '待检验' : '待检查',
    PROCESSING: isLabMode.value ? '检验中' : '检查中',
    COMPLETED: '已完成',
  }
  return map[s || ''] || s || '—'
}

function formatTime(t?: string): string {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

function goBack() {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.push('/exam-workbench')
  }
}

// ── 加载订单详情 ──
async function loadDetail() {
  try {
    const examDetail = await fetchExamDoctorOrderDetail(orderId)
    if (examDetail && (examDetail as any).orderId) {
      detail.value = examDetail as ExamDoctorOrderDetail
      orderType.value = 'exam'
      return
    }
  } catch { /* fall through */ }
  try {
    const labDetail = await fetchLabDoctorOrderDetail(orderId)
    if (labDetail && (labDetail as any).orderId) {
      detail.value = labDetail as LabDoctorOrderDetail
      orderType.value = 'lab'
    }
  } catch { /* ignore */ }
}

onMounted(async()=>{await loadDetail();await restoreRecordDraft()})

// ── 开始检查/检验 ──
async function handleStart() {
  if (!detail.value) return
  starting.value = true
  try {
    if (orderType.value === 'lab') {
      await startLabOrder(detail.value.orderId)
    } else {
      await startExamOrder(detail.value.orderId)
    }
    ElMessage.success(isLabMode.value ? '已开始检验，请录入结果' : '已开始检查，请录入结果')
    detail.value.status = 'PROCESSING'
  } catch (e: any) {
    ElMessage.error(e.message || '启动失败')
  } finally {
    starting.value = false
  }
}

// ── AI 解读 ──
async function requestAiInterpret() {
  if (!form.summary.trim() || !detail.value) return
  aiLoading.value = true
  aiModelInfo.value = ''
  aiConfirmed.value = false
  try {
    let res: any
    if (orderType.value === 'lab') {
      const payload: LabAiInterpretRequest = {
        orderId: detail.value.orderId,
        resultSummary: form.summary,
        abnormalFlags: form.abnormalFlags,
        doctorInterpretation: form.doctorInterpretation,
      }
      res = await interpretLabResult(payload)
    }
    if (res?.aiInterpretation) {
      form.aiInterpretation = res.aiInterpretation
      aiModelInfo.value = res.modelUsed ? 'AI 模型生成' : '规则匹配生成'
    } else {
      useLocalFallback()
    }
  } catch {
    useLocalFallback()
  } finally {
    aiLoading.value = false
  }
}

function useLocalFallback() {
  const s = form.summary.trim()
  if (/异常|偏高|偏低|升高|降低|阳性|阴影|斑片|结节|肿大/i.test(s)) {
    form.aiInterpretation = '根据提供的检查结果描述，存在异常指标，建议结合临床症状综合评估，必要时进一步检查明确诊断。'
  } else {
    form.aiInterpretation = '根据提供的检查结果描述，未见明显异常指标，建议定期随访观察。'
  }
  aiModelInfo.value = '本地模拟生成'
}

// ── 提交结果 ──
async function submitResult() {
  if (!form.summary.trim() || !detail.value) return
  submitting.value = true
  try {
    const oid = detail.value.orderId
    if (orderType.value === 'lab') {
      const payload: LabDoctorCompleteRequest = {
        orderId: oid,
        resultSummary: form.summary,
        abnormalFlags: form.abnormalFlags,
        doctorInterpretation: form.doctorInterpretation,
        aiInterpretation: form.aiInterpretation,
      }
      const res = await completeLabOrder(payload)
      resultData.value = { ...form, completedAt: new Date().toISOString(), resultSummary: form.summary }
      detail.value.status = 'COMPLETED'
      ElMessage.success('检验结果已提交完成')
    } else {
      const payload: ExamDoctorCompleteRequest = {
        orderId: oid,
        summary: form.summary,
        abnormalFlags: form.abnormalFlags,
        doctorInterpretation: form.doctorInterpretation,
        aiInterpretation: '',
        acceptedDraftId: acceptedDraftId.value,
        acceptedComparisonId: acceptedComparisonId.value,
        comparisonVersion: comparisonVersion.value,
      }
      const res = await completeExamOrder(payload)
      resultData.value = { ...form, completedAt: new Date().toISOString(), summary: form.summary }
      detail.value.status = 'COMPLETED'
      ElMessage.success('检查结果已提交完成')
      sessionStorage.removeItem(draftKey)
    }
  } catch (e: any) {
    ElMessage.error(e.message || '提交失败')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.comparison-adoption{padding:12px 16px;background:#eaf5ef;border:1px solid #c5e0ce;border-radius:8px;margin-bottom:12px;font-size:12px;display:flex;justify-content:space-between;gap:12px}.comparison-error{padding:12px 16px;color:#9c5e2b;background:#fff5e5;border-radius:8px;margin-bottom:12px;font-size:12px}
.record-page {
  min-height: calc(100dvh - 98px);
  display: flex;
  flex-direction: column;
}
.back-nav {
  margin-bottom: 12px;
}

/* ── 订单头 ── */
.order-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding: 18px 22px;
  gap: 12px;
  border-bottom: 1px solid var(--border);
}
.order-header-left {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  min-width: 0;
}
.order-type-badge {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  font: 700 14px/1 var(--font-display);
  color: #fff;
  flex-shrink: 0;
}
.order-type-badge.type-exam {
  background: var(--accent);
}
.order-type-badge.type-lab {
  background: var(--info);
}
.order-title {
  font: 600 18px/1.3 var(--font-display);
  margin: 0 0 4px;
}
.order-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font: 400 12px/1.3 var(--font-body);
  color: var(--muted);
}
.order-no-label {
  font-family: var(--font-mono);
  font-size: 11px;
  background: var(--fg-soft);
  padding: 2px 6px;
  border-radius: 4px;
}
.sep {
  color: var(--border);
}
.order-header-right {
  flex-shrink: 0;
}

/* ── 状态徽章 ── */
.status-badge {
  display: inline-block;
  font: 500 12px/1 var(--font-body);
  padding: 5px 14px;
  border-radius: 999px;
}
.status-badge.status-pending {
  background: var(--warning-soft);
  color: var(--warning);
}
.status-badge.status-processing {
  background: var(--info-soft);
  color: var(--info);
}
.status-badge.status-done {
  background: var(--success-soft);
  color: var(--success);
}

/* ── 订单详情网格 ── */
.order-detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 12px 24px;
  padding: 16px 22px;
}
.detail-item {
  display: grid;
  grid-template-columns: 70px minmax(0, 1fr);
  align-items: baseline;
  gap: 12px;
  min-width: 0;
}
.diagnosis-item {
  grid-column: 1 / -1;
  padding: 0 0 12px;
  border-bottom: 1px solid var(--border);
}
.detail-label {
  font: 500 12px/1.3 var(--font-body);
  color: var(--muted);
  flex-shrink: 0;
  width: 70px;
}
.detail-value {
  font: 400 14px/1.7 var(--font-body);
  color: var(--fg);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  max-width: 75em;
}

/* ── 异常标记行 ── */
.abnormal-input-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.abnormal-input-row .form-control {
  flex: 1;
}
.abnormal-badge {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: 999px;
  font: 500 11px/1 var(--font-body);
  white-space: nowrap;
}
.abnormal-badge.abnormal-yes {
  background: var(--warning-soft);
  color: var(--warning);
}
.abnormal-badge.abnormal-no {
  background: var(--success-soft);
  color: var(--success);
}

/* ── AI 区域 ── */
.ai-field-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.ai-field-header label {
  margin-bottom: 0;
}
.form-control.ai-populated {
  border-color: var(--accent);
  background: var(--accent-light);
}
.ai-model-hint {
  font: 400 11px/1 var(--font-body);
  color: var(--accent);
  margin-top: 4px;
}

/* ── 底部 ── */
.form-footer {
  padding: 14px 22px;
  border-top: 1px solid var(--border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.footer-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}
.char-count {
  font: 400 12px/1 var(--font-mono);
  color: var(--muted);
}
.hint-required {
  color: var(--danger);
}

/* ── 结果展示（已完成） ── */
.result-field {
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}
.result-field:last-of-type {
  border-bottom: none;
}
.result-field-label {
  font: 500 12px/1.3 var(--font-body);
  color: var(--muted);
  margin-bottom: 4px;
}
.result-field-value {
  font: 400 14px/1.6 var(--font-body);
  color: var(--fg);
  white-space: pre-wrap;
}
.result-field-value.ai-text {
  color: var(--accent);
  background: var(--accent-light);
  padding: 8px 12px;
  border-radius: 8px;
}
.result-completed-footer {
  padding: 12px 22px;
  border-top: 1px solid var(--border);
  display: flex;
  align-items: center;
  gap: 6px;
  font: 400 12px/1 var(--font-body);
  color: var(--success);
}

/* 摘要横跨页面，左右工作区各自确定高度，避免长报告拉伸影像。 */
.record-layout {
  display: grid;
  gap: 16px;
  grid-template-columns: minmax(0, 1fr);
  align-content: start;
}
.record-layout > .section-card {
  margin-bottom: 0;
  min-width: 0;
}
.attachment-card { align-self: start; }
.section-caption {
  color: var(--muted);
  font: 400 12px/1.4 var(--font-body);
}
.processing-card,
.attachment-card {
  display: flex;
  flex-direction: column;
}
.processing-card { overflow: visible; }
.processing-card > .section-body {
  flex: 1;
  display: flex;
  flex-direction: column;
}
.processing-card .summary-group,
.processing-card .interpretation-group {
  display: flex;
  flex-direction: column;
}
.processing-card .summary-group { flex: 1.4; }
.processing-card .interpretation-group { flex: 1; }
.summary-group textarea { min-height: 160px; flex: 1; }
.interpretation-group textarea { min-height: 104px; flex: 1; }
.processing-card textarea {
  font-size: 14px;
  line-height: 1.7;
  resize: vertical;
}
.processing-card .ai-block { margin-bottom: 0; }
.attachment-card > .section-body {
  flex: 1;
  display: flex;
  flex-direction: column;
}
.attachment-card :deep(.attachment-uploader) { flex: 1; }
.form-footer {
  position: sticky;
  bottom: -24px;
  background: var(--surface);
  z-index: 2;
  margin-top: auto;
  border-radius: 0 0 var(--radius-lg) var(--radius-lg);
}
@media (min-width: 1200px) {
  .record-layout.has-attachments {
    flex: 1;
    grid-template-columns: minmax(0, 1.1fr) minmax(380px, 0.9fr);
    grid-template-rows: auto auto;
    align-items: start;
    align-content: start;
  }
  .record-layout.has-attachments > .order-card { grid-column: 1 / -1; }
}
@media (max-width: 1199px) {
  .record-page { min-height: 0; }
}
@media (max-width: 640px) {
  .order-header { padding: 16px; flex-wrap: wrap; }
  .order-header-left > div:last-child { min-width: 0; }
  .order-meta { overflow-wrap: anywhere; }
  .order-detail-grid { grid-template-columns: minmax(0, 1fr); padding: 16px; }
  .detail-item { grid-template-columns: 1fr; gap: 4px; }
  .ai-field-header { gap: 8px; flex-wrap: wrap; }
  .form-footer { bottom: -20px; padding: 14px 16px; }
}

/* ── 附件卡内标签 ── */
.attachment-card .type-tag {
  margin-left: auto;
}
.attachment-card .section-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

/* ── AI 交互块 ── */
.ai-block .ai-tag {
  margin-right: 6px;
}
.ai-result-box {
  border: 1px solid var(--el-color-primary-light-5, oklch(80% 0.09 160));
  background: var(--el-color-primary-light-9, color-mix(in oklch, oklch(54% 0.12 160) 4%, transparent));
  border-radius: 10px;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.ai-result-box.confirmed {
  border-color: var(--success);
  background: var(--success-soft);
}
.ai-result-text {
  font: 400 13px/1.6 var(--font-body);
  color: var(--fg);
  white-space: pre-wrap;
}
.ai-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.unconfirmed-badge {
  margin-left: auto;
}
.ai-empty {
  padding: 12px 14px;
  border: 1px dashed var(--el-border-color);
  border-radius: 10px;
  background: var(--el-fill-color-lighter);
}
.ai-empty p {
  font: 400 12px/1.6 var(--font-body);
  color: var(--el-text-color-secondary);
  margin: 0;
}
</style>
