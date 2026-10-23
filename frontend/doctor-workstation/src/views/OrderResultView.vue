<template>
  <div class="record-page">
    <!-- 返回导航 -->
    <div class="back-nav">
      <button class="btn btn-ghost btn-sm" @click="goBack">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><path d="M12 4l-5 6 5 6"/></svg>
        返回列表
      </button>
    </div>

    <ArchiveComparisonEntry v-if="showComparison" :order-id="Number(orderId)" @open="openComparison" />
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
            {{ orderType === 'lab' ? '检验' : examKindLabel(detail) }}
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

    <ExamDevicePanel v-if="detail" :order-id="detail.orderId" :status="detail.status" @started="loadDetail" />

    <div v-if="detail?.examProfileCode==='CHEST_CT' && ['PROCESSING','COMPLETED'].includes(detail.status)" class="ct-mode-tabs">
      <button class="btn" :class="dicomMode?'btn-secondary':'btn-primary'" @click="dicomMode=false">普通图片／PDF</button>
      <button class="btn" :class="dicomMode?'btn-primary':'btn-secondary'" @click="dicomMode=true">DICOM 肺结节工作区</button>
    </div>
    <ExamLesionWorkspace v-if="dicomMode && detail?.examProfileCode==='CHEST_CT'" :order-id="detail.orderId" :patient-name="detail.patientName" :readonly="detail.status==='COMPLETED'" @adopted="onDraftAdopted" @invalidated="onDraftInvalidated" />
    <!-- 附件上传（仅检查医生 · 进行中） -->
    <div v-if="showAttachments && !dicomMode" class="section-card attachment-card">
      <div class="section-title">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14"/></svg>
        {{ examKindLabel(detail) }}工作区
        <span class="section-caption">{{ attachments.length ? `已上传 ${attachments.length} 个附件` : `待上传${examKindLabel(detail)}资料` }}</span>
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
        <ExamAiWorkspace v-if="orderType === 'exam' && detail && !dicomMode" :order-id="detail.orderId"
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
        <div class="result-field" v-if="resultData?.sources?.length">
          <div class="result-field-label">参考资料</div>
          <div class="result-field-value source-list">
            <span v-for="source in resultData.sources" :key="`${source.title}-${source.version}`" class="source-item">
              {{ source.title }}<small>{{ source.source }} · {{ source.version }} · {{ source.reviewStatus === 'REVIEWED' ? '已经医学审核' : source.reviewStatus === 'EXPIRED' ? '待复审' : '未经医学审核' }}</small>
            </span>
          </div>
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
import ExamDevicePanel from '@/components/exam/ExamDevicePanel.vue'
import { ref, reactive, computed, onMounted, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { getDoctorInfo } from '@/api/client'
import ExamAttachmentUploader from '@/components/exam/ExamAttachmentUploader.vue'
import ExamAiWorkspace from '@/components/exam/ExamAiWorkspace.vue'
import ExamLesionWorkspace from '@/components/exam/ExamLesionWorkspace.vue'
import ArchiveComparisonEntry from '@/components/exam/ArchiveComparisonEntry.vue'
import { archiveApi } from '@/api/examArchive'
import type { ReportData } from '@/types/examAi'
import { inferExamType, examTypeLabel } from '@/utils/examType'
import type {
  ExamDoctorOrderDetail,
  ExamDoctorCompleteRequest,
  ExamAttachmentItem,
} from '@/types'

const route = useRoute()
const router = useRouter()
const {
  fetchExamDoctorOrderDetail,
  completeExamOrder,
} = useDoctorOrder()

// ── 角色判断 ──
const doctorInfo = getDoctorInfo()
const isLabMode = computed(() => false)

const orderId = route.params.id as string
const detail = ref<ExamDoctorOrderDetail | null>(null)
const orderType = ref<'exam' | 'lab'>('exam')
const resultData = ref<any>(null)
function examKindLabel(value: ExamDoctorOrderDetail | null): string {
  if (!value) return '检查'
  return examTypeLabel(inferExamType(value.itemName, value.departmentName)).split(' / ')[0] || '检查'
}

const submitting = ref(false)
const dicomMode = ref(false)
const attachments = ref<ExamAttachmentItem[]>([])
const acceptedDraftId = ref<number>()
const acceptedComparisonId=ref<number>(),comparisonVersion=ref<number>(),comparisonText=ref(''),comparisonError=ref('')
const draftKey=`exam-record-draft:${doctorInfo?.id || doctorInfo?.username || 'current'}:${orderId}`
let restoring=true
function saveRecordDraft(){
  if(restoring||orderType.value!=='exam'||detail.value?.status!=='PROCESSING')return
  try{sessionStorage.setItem(draftKey,JSON.stringify({dicomMode:dicomMode.value,form:{...form},acceptedDraftId:acceptedDraftId.value,beforeAdoption,acceptedComparisonId:acceptedComparisonId.value,comparisonVersion:comparisonVersion.value,comparisonText:comparisonText.value}))}catch{comparisonError.value='浏览器无法保留草稿，请先复制手工报告再离开页面'}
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
  try{const raw=sessionStorage.getItem(draftKey);if(raw){const saved=JSON.parse(raw);dicomMode.value=!!saved.dicomMode;Object.assign(form,saved.form);acceptedDraftId.value=saved.acceptedDraftId;beforeAdoption=saved.beforeAdoption;acceptedComparisonId.value=saved.acceptedComparisonId;comparisonVersion.value=saved.comparisonVersion;comparisonText.value=saved.comparisonText||''}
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
watch(dicomMode,saveRecordDraft)
onBeforeUnmount(saveRecordDraft)

// 检查进行中展示影像与报告双栏工作区。
const showAttachments = computed(() =>
  orderType.value === 'exam' && detail.value?.status === 'PROCESSING'
)

// 历史影像对比依赖已定义的四类检查元数据。未映射的项目（例如 MRI）
// 仍可正常上传资料和手工录入报告，但不应调用关联查询接口。
const showComparison = computed(() =>
  showAttachments.value && ['HEAD_CT', 'CHEST_CT', 'ECG_12LEAD', 'ABDOMINAL_US'].includes(detail.value?.examProfileCode || '')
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
    if (examDetail?.orderId) { detail.value = examDetail; orderType.value = 'exam' }
  } catch (e: any) {
    // 无权限或申请单不存在时提示，避免 mounted 钩子抛出未处理异常
    ElMessage.error(e?.message || '加载检查申请失败')
  }
}

onMounted(async()=>{await loadDetail();await restoreRecordDraft()})

// ── AI 解读 ──
async function submitResult() {
  if (!form.summary.trim() || !detail.value) return
  submitting.value = true
  try {
    const oid = detail.value.orderId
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
  } catch (e: any) {
    ElMessage.error(e.message || '提交失败')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.ct-mode-tabs{grid-column:1/-1;display:flex;gap:10px;flex-wrap:wrap}.record-layout:has(.lesion-workspace)>.processing-card{grid-column:1/-1}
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

/*
 * 检查结果工作台：订单上下文横跨顶部，左侧承载证据资料，右侧承载报告编辑。
 * 报告区不再跟随影像卡片落到下一行，医生可以在同一视口内对照资料完成录入。
 */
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
.source-list { display: flex; flex-direction: column; gap: 6px; }
.source-item { display: flex; flex-direction: column; gap: 2px; color: var(--fg); }
.source-item small { color: var(--muted); font-size: 11px; }
.record-layout > :deep(.device-panel) {
  margin: 0;
  min-width: 0;
}
.attachment-card,
.processing-card,
.completed-card {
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
    grid-template-columns: minmax(360px, .88fr) minmax(520px, 1.12fr);
    grid-template-areas:
      "order order"
      "device report"
      "attachment report";
    grid-template-rows: auto minmax(0, auto) minmax(360px, 1fr);
    align-items: start;
    align-content: start;
  }
  .record-layout.has-attachments > .order-card { grid-area: order; }
  .record-layout.has-attachments > :deep(.device-panel) { grid-area: device; }
  .record-layout.has-attachments > .attachment-card { grid-area: attachment; }
  .record-layout.has-attachments > .processing-card,
  .record-layout.has-attachments > .completed-card {
    grid-area: report;
    position: sticky;
    top: 16px;
    max-height: calc(100dvh - 150px);
    overflow: auto;
    scrollbar-gutter: stable;
  }
  .record-layout.has-attachments > .processing-card > .form-footer {
    position: sticky;
    bottom: -1px;
  }
  .record-layout:has(.ct-mode-tabs).has-attachments {
    grid-template-areas:
      "order order"
      "tabs tabs"
      "device report"
      "attachment report";
    grid-template-rows: auto auto minmax(0, auto) minmax(360px, 1fr);
  }
  .record-layout.has-attachments > .ct-mode-tabs { grid-area: tabs; }

  /* DICOM 模式需要更宽的阅片画布，报告区恢复全宽，避免被双栏压缩。 */
  .record-layout:has(.lesion-workspace).has-attachments {
    grid-template-columns: minmax(0, 1fr);
    grid-template-areas:
      "order"
      "tabs"
      "device"
      "lesion"
      "report";
    grid-template-rows: auto auto auto auto auto;
  }
  .record-layout:has(.lesion-workspace).has-attachments > .ct-mode-tabs { grid-area: tabs; }
  .record-layout:has(.lesion-workspace).has-attachments > :deep(.device-panel) { grid-area: device; }
  .record-layout:has(.lesion-workspace).has-attachments > :deep(.lesion-workspace) {
    grid-area: lesion;
    min-width: 0;
  }
  .record-layout:has(.lesion-workspace).has-attachments > .processing-card,
  .record-layout:has(.lesion-workspace).has-attachments > .completed-card {
    grid-area: report;
    position: static;
    max-height: none;
    overflow: visible;
  }
}
@media (max-width: 1199px) {
  .record-page { min-height: 0; }
  .record-layout.has-attachments {
    grid-template-columns: minmax(0, 1fr);
  }
  .record-layout.has-attachments > .processing-card,
  .record-layout.has-attachments > .completed-card {
    position: static;
    max-height: none;
    overflow: visible;
  }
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
