<template>
  <div class="lab-page lab-record-page">
    <nav class="lab-back-nav"><button class="btn btn-ghost btn-sm" @click="back"><svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16" aria-hidden="true"><path d="M12 4l-5 6 5 6"/></svg>返回检验工作台</button><span class="lab-page-kicker">检验结果录入</span></nav>
    <p v-if="error" class="lab-error" role="alert">{{ error }} <button @click="load">重新加载</button></p>
    <p v-if="loading" class="lab-loading" role="status"><span class="lab-spinner lab-spinner-sm"/>正在加载检验资料…</p>
    <div v-if="conflictingLocal" class="lab-notice lab-conflict" role="alert"><strong>发现未同步草稿</strong><span>服务器存在较新版本，选择保留哪份资料后再继续核对。</span><div><button @click="resolveConflict(true)">恢复本地未同步稿</button><button @click="resolveConflict(false)">使用服务器稿</button></div></div>
    <template v-if="detail&&data">
      <section class="section-card lab-order-card">
        <header class="lab-order-header">
          <div class="lab-order-identity"><span class="lab-order-badge">检验</span><div><div class="lab-order-eyebrow">{{ detail.order.patientName }} · {{ detail.order.departmentName||'科室未记录' }}</div><h1>{{ detail.order.itemName }}</h1><div class="lab-order-meta"><span class="lab-order-no">编号 {{ detail.order.orderNo }}</span><span>开单医生 {{ detail.order.applyDoctorName||'未记录' }}</span></div></div></div>
          <div class="lab-order-state"><span class="lab-order-status" :class="detail.order.status.toLowerCase()">{{ status }}</span><small>{{ readonly?'已归档，只读':'当前工作单' }}</small></div>
        </header>
        <div class="lab-order-details"><div class="lab-diagnosis"><span>临床诊断</span><p>{{ detail.order.clinicalDiagnosis||'未记录' }}</p></div><div><span>检验目的</span><p>{{ detail.order.purpose||'未记录' }}</p></div><div><span>标本类型</span><p>{{ detail.order.sampleType||'未注明' }}</p></div></div>
      </section>
      <LabDevicePanel v-if="detail.order.status==='PENDING'" :order-id="id" @started="load" />
      <template v-else>
        <nav class="lab-flow-stepper" aria-label="检验录入流程">
          <div class="lab-flow-step" :class="{'is-current':!samplingReady,'is-done':samplingReady}"><span>1</span><div><strong>采样核对</strong><small>{{ samplingReady?'标本已核对':'确认标本来源' }}</small></div></div>
          <div class="lab-flow-line"/>
          <div class="lab-flow-step" :class="{'is-current':samplingReady&&!metricsReady,'is-done':metricsReady}"><span>2</span><div><strong>录入指标</strong><small>{{ data.metrics.length }} 项{{ metricsReady?'已核对':'待核对' }}</small></div></div>
          <div class="lab-flow-line"/>
          <div class="lab-flow-step" :class="{'is-current':dataReady&&(!confirmed||dirty),'is-done':confirmed&&!dirty}" :aria-current="dataReady&&(!confirmed||dirty)?'step':undefined"><span>3</span><div><strong>数据确认</strong><small>{{ confirmed&&!dirty?'已确认':'待确认' }}</small></div></div>
          <div class="lab-flow-line"/>
          <div class="lab-flow-step" :class="{'is-current':confirmed&&!dirty&&!reportReady,'is-done':readonly||reportReady&&confirmed&&!dirty}"><span>4</span><div><strong>完成报告</strong><small>{{ readonly?'已归档':reportReady?'报告已填写':'医生终审' }}</small></div></div>
        </nav>
        <section v-if="related.length" class="lab-related-bar"><div><strong>历史检验</strong><span>可用于前后指标对比</span></div><select v-model.number="previousId" aria-label="历史检验基线"><option v-for="c in related" :key="c.exam.resultId" :value="c.exam.orderId" :disabled="!c.exam.structured">{{ date(c.exam.data?.sampling.collectedAt||c.exam.recordDate) }} · {{ c.exam.itemName }} {{ c.exam.structured?'':'（未结构化）' }}</option></select><button class="lab-link-button" :disabled="!previousId||!confirmed||dirty||acting" @click="openComparison">打开对比</button><router-link to="/lab-patient-archive">查看档案</router-link></section>
        <fieldset class="lab-record-layout" :disabled="importCommitting">
          <section class="section-card lab-data-panel" aria-label="检验指标与趋势工作区">
            <header class="lab-panel-header"><div><div class="lab-panel-kicker">步骤 1—3</div><h2>录入检验数据</h2><p>{{ readonly?'查看已归档数据':'先确认标本，再录入每项结果并完成核对' }}</p></div><span class="lab-panel-status" :class="{ready:confirmed&&!dirty}">{{ confirmed&&!dirty?'数据已确认':'需要核对' }}</span></header>
            <div class="lab-data-toolbar"><div class="lab-tabs lab-data-tabs"><button :class="{active:materialMode==='DATA'}" :data-count="data.metrics.length" @click="materialMode='DATA'">本次指标</button><button :class="{active:materialMode==='EXTERNAL'}" :data-count="detail.attachments.length||undefined" @click="materialMode='EXTERNAL'">外院报告</button></div><div class="lab-toolbar-actions"><button v-if="detail.profile" class="lab-secondary-button" :class="{active:showImport}" @click="showImport=!showImport">{{ readonly?'导入来源':'导入检验数据' }}</button><button v-if="!readonly" class="lab-secondary-button" :disabled="acting" @click="addManualMetric">＋ 添加指标</button></div></div>
            <p v-if="!detail.profile" class="lab-notice lab-profile-notice" role="status"><strong>尚未配置结构化检验类型</strong><span>标准指标、趋势和导入模板暂不可用。请直接在下方添加实际检验结果，未提供的项目不要补填“正常”。</span></p>
            <LabImportPanel v-if="showImport && detail.profile" :order-id="id" :patient-id="detail.order.patientId" :order-no="detail.order.orderNo" :profile="detail.profile" :version="version" :catalog="catalog" :existing-metrics="data.metrics" :readonly="readonly" :disabled="acting||saving||!!conflictingLocal" :source-id="importSourceId" :before-import="prepareImport" @close="showImport=false" @imported="onImported" @settled="importCommitting=false"/>
            <div v-show="materialMode==='DATA'" class="lab-structured-data">
              <details class="lab-sampling-details" open><summary><span class="lab-summary-title">采样与标本核对</span><span class="lab-summary-state">{{ data.sampling.collectedAt?date(data.sampling.collectedAt):'待补充采样时间' }}</span></summary><p class="lab-field-hint">这些信息用于判断结果是否可比，无法确认的项目可以留空。</p><div class="lab-fields"><label>真实采样时间<input v-model="data.sampling.collectedAt" type="datetime-local" :disabled="readonly"/></label><label>时间来源<input v-model="data.sampling.dateSource" :disabled="readonly" maxlength="200" placeholder="设备记录 / 报告采样时间"/></label><label>标本类型<input v-model="data.sampling.sampleType" :disabled="readonly" maxlength="200"/></label><label v-if="detail.profile==='GLUCOSE'">血糖采样条件<select v-model="data.sampling.timing" :disabled="readonly"><option value="UNKNOWN">未知</option><option value="FASTING">空腹</option><option value="RANDOM">随机</option><option value="POSTPRANDIAL_2H">餐后2小时</option><option value="OGTT_0H">OGTT 0小时</option><option value="OGTT_1H">OGTT 1小时</option><option value="OGTT_2H">OGTT 2小时</option></select></label><label>检测方法<input v-model="data.sampling.method" :disabled="readonly" maxlength="200" placeholder="未知留空，趋势比较受限"/></label></div><label class="lab-check"><input v-model="data.sampling.patientVerified" type="checkbox" :disabled="readonly"/>我已核对患者身份、项目及采样批次</label></details>
              <section class="lab-metrics-section"><header class="lab-section-heading"><div><h3>本次检验指标</h3><p>逐项填写原始结果、单位和参考范围，完成后勾选“已核对”。</p></div><strong>{{ data.metrics.length }} 项</strong></header><LabMetricsEditor :metrics="data.metrics" :catalog="catalog" :readonly="readonly" @source="locate"/></section>
              <details class="lab-verification-details"><summary>资料缺口 / 冲突处理 <span>选填</span></summary><p class="lab-field-hint">记录患者、项目、采样或来源冲突的核对结果；不要将报告日期当作采样日期。</p><textarea v-model="data.verificationNote" :disabled="readonly" maxlength="2000" rows="3" aria-label="资料核对说明" placeholder="例如：报告未提供采样时间，已向科室核实为……"/></details>
              <div v-if="!readonly" class="lab-confirm-bar"><div><strong>{{ confirmed&&!dirty?'本次数据已确认':'完成指标核对后确认' }}</strong><small>{{ saving?'正在保存…':dirty?'有未同步修改':`已保存 · ${data.metrics.length} 项指标` }}</small></div><button class="primary" :disabled="acting||saving" @click="confirmData">{{ confirmed&&!dirty?'数据已确认':'确认本次数据' }}</button></div>
              <details v-if="detail.profile" class="lab-trend-section"><summary>历史趋势 <span>近 90 天</span></summary><div class="lab-trend-inner"><label>选择标准指标<select v-model="trendCode" aria-label="趋势指标"><option value="">选择标准指标</option><option v-for="metric in data.metrics.filter(m=>m.code)" :key="metric.id" :value="metric.code">{{ metric.name }}</option></select></label><p v-if="trendLoading" role="status">正在查询历史趋势…</p><p v-if="trendError" class="lab-error">{{ trendError }}</p><LabTrendChart v-if="trendCode" :points="trendPoints" @open="openHistory"/><p v-else class="lab-muted">选择已映射指标查看历史；缺采样时间或条件不一致的记录不连接趋势。</p></div></details>
            </div>
            <section v-show="materialMode==='EXTERNAL'" class="lab-external-section" aria-label="外院报告资料工作区">
              <div class="lab-subsection-intro"><div><h3>外院报告</h3><p>{{ detail.profile?'上传纸质或电子报告，选取页面后识别指标，再回到本次指标逐项核对。':'上传外院资料仅用于留存核对；当前项目未配置结构化目录，请手工录入结果。' }}</p></div><span>{{ detail.attachments.length }} 个文件</span></div><LabReportUploader v-if="!readonly" :has-files="!!detail.attachments.length" :disabled="acting||analysisBusy" :uploading="uploading" @upload="upload" /><LabReportViewer v-if="detail.attachments.length" ref="viewer" :order-id="id" :attachments="detail.attachments" :selectable="!readonly&&!analysisBusy&&!!detail.profile" @select="addSelection"/><p v-else-if="readonly" class="lab-empty">本次未留存原始报告附件</p><div v-if="detail.attachments.length" class="lab-attachment-list" aria-label="已上传报告"><div v-for="a in detail.attachments" :key="a.id" class="lab-attachment-row"><button class="lab-file-link" :title="a.originalName" @click="locate(`${a.id}:1`)"><span class="lab-file-type">{{ a.mimeType==='application/pdf'?'PDF':'图片' }}</span><span>{{ a.originalName }}</span></button><button v-if="!readonly" class="lab-file-delete" :disabled="acting||analysisBusy" @click="deleteFile(a.id)">删除</button></div></div>
              <template v-if="!readonly&&detail.profile"><div class="lab-subsection-intro lab-analysis-intro"><div><h3>报告识别</h3><p>从预览中选择需要识别的页，识别结果会进入指标区供你确认。</p></div><span>已选 {{ selections.length }} / 24 页</span></div><div class="lab-selection-list"><div v-for="(s,i) in selections" :key="s.attachmentId+':'+s.pages[0]"><span>{{ attachmentName(s.attachmentId) }} · 第 {{ s.pages[0] }} 页</span><button :disabled="analysisBusy||acting" :aria-label="`移除识别页 ${i+1}`" @click="selections.splice(i,1)">×</button></div><p v-if="!selections.length" class="lab-muted">{{ detail.attachments.length?'在左侧预览中点击「加入识别范围」':'尚未上传报告，可先手工录入' }}</p></div><button class="lab-outline" :disabled="acting||!selections.length||analysisBusy" @click="generate('ANALYSIS')"><span v-if="analysisBusy" class="lab-spinner lab-spinner-sm"/>{{ analysisBusy?'正在识别报告…':'识别选中资料' }}</button><LabTaskPanel v-if="analysis" :task="analysis" :disabled="acting" @import="importAnalysis" @cancel="cancel(analysis!)"/></template>
              <p v-else-if="!readonly" class="lab-notice lab-profile-notice" role="status"><strong>报告识别暂不可用</strong><span>该项目暂无结构化检验类型，不会发起 AI 识别请求。</span></p>
            </section>
          </section>
          <section class="section-card lab-report-panel" aria-label="检验报告与 AI 工作区">
            <header class="lab-panel-header lab-report-header"><div><div class="lab-panel-kicker">步骤 4</div><h2>{{ readonly?'最终检验报告':'完成检验报告' }}</h2><p>{{ readonly?'已提交内容只读查看':'确认数据后，再填写医生摘要和解读' }}</p></div><span class="lab-panel-status" :class="{ready:confirmed&&!dirty&&data.summary.trim()&&data.interpretation.trim()}">{{ readonly?'已归档':confirmed&&!dirty?'可提交':'待完善' }}</span></header>
            <div class="lab-report-body">
              <details v-if="!readonly && detail.profile" class="lab-ai-drawer" :open="!!report || reportBusy"><summary><span><strong>AI 辅助解读</strong><small>{{ confirmed&&!dirty?'基于已确认指标生成':'需要先确认本次数据' }}</small></span><button type="button" class="lab-ai-action" :disabled="acting||!confirmed||dirty||reportBusy" @click.stop="generate('REPORT')"><span v-if="reportBusy" class="lab-spinner lab-spinner-sm"/>{{ reportBusy?'生成中…':report?'重新生成报告草稿':'生成 AI 报告草稿' }}</button></summary><div class="lab-ai-drawer-body"><p class="lab-field-hint">AI 仅提供草稿，必须由医生核对后采用。</p><LabTaskPanel v-if="report" :task="report" can-apply :disabled="acting||dirty||!confirmed" @confirm="confirmReport" @apply="applyReport" @edit="editReport" @cancel="cancel(report!)"/></div></details>
              <p v-if="!readonly && !detail.profile" class="lab-manual-only-note"><strong>当前项目暂无结构化目录</strong><span>请手工填写结果摘要和医生解读，保存后即可完成报告。</span></p>
              <section class="lab-doctor-report"><header class="lab-section-heading"><div><h3>医生报告</h3><p>以下两项为提交必填，内容由检验医生最终确认。</p></div><div class="lab-actions"><button v-if="adoptedReport&&!readonly" class="lab-link-button" @click="removeReport">撤销 AI 草稿</button><button v-if="adoptedComparison&&!readonly" class="lab-link-button" @click="removeComparison">撤销对比</button></div></header><p v-if="adoptedReport||adoptedComparison" class="lab-notice lab-adopted-notice">已采用 {{ adoptedReport?'AI 报告草稿':'' }} {{ adoptedComparison?'前后对比':'' }}，请逐字核对后提交。</p><label><span>结果摘要 <em>必填</em></span><textarea v-model="data.summary" :disabled="readonly" rows="6" maxlength="16000" aria-label="结果摘要" placeholder="请输入检验结果，或采用上方已核对的 AI 草稿…"/></label><label><span>医生解读 <em>必填</em></span><textarea v-model="data.interpretation" :disabled="readonly" rows="7" maxlength="16000" aria-label="医生解读" placeholder="输入对结果的判断、建议和需要关注的异常…"/></label><details v-if="readonly&&(detail.acceptedDraftId||detail.acceptedComparisonId)" class="lab-final-ai"><summary>查看最终采用的 AI 内容</summary><pre>{{ detail.result?.aiInterpretation }}</pre></details></section>
            </div>
            <footer v-if="!readonly" class="lab-record-footer"><div><strong>{{ submitTitle }}</strong><small>{{ submitHint }}</small></div><div class="lab-actions"><button :disabled="acting" @click="action(save)">保存草稿</button><button class="primary" :disabled="acting||!canSubmit" @click="complete">提交完成</button></div></footer>
          </section>
        </fieldset>
      </template>
    </template>
  </div>
</template>

<script setup lang="ts">
import {ref,computed,watch,onMounted,onBeforeUnmount,nextTick} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {getDoctorInfo,getDoctorToken} from '@/api/client'
import {labApi} from '@/api/lab'
import type {LabDetail,LabData,Indicator,Selection,LabTask,Analysis,Adopted,ArchiveRow,ImportApplied,TrendPoint} from '@/types/lab'
import {date,newMetric} from '@/types/lab'
import LabReportViewer from '@/components/lab/LabReportViewer.vue'
import LabReportUploader from '@/components/lab/LabReportUploader.vue'
import LabMetricsEditor from '@/components/lab/LabMetricsEditor.vue'
import LabTaskPanel from '@/components/lab/LabTaskPanel.vue'
import LabImportPanel from '@/components/lab/LabImportPanel.vue'
import LabTrendChart from '@/components/lab/LabTrendChart.vue'
import LabDevicePanel from '@/components/lab/LabDevicePanel.vue'
import '@/assets/styles/lab.css'
import '@/assets/styles/lab-record.css'
const route=useRoute(),router=useRouter(),id=Number(route.params.id),key=`lab-record-draft:${getDoctorInfo()?.id}:${id}`
const detail=ref<LabDetail>(),data=ref<LabData>(),catalog=ref<Indicator[]>([]),version=ref(0),confirmed=ref(false),dirty=ref(false),loading=ref(false),saving=ref(false),acting=ref(false),error=ref(''),selections=ref<Selection[]>([]),viewer=ref<InstanceType<typeof LabReportViewer>>()
const analysis=ref<LabTask>(),report=ref<LabTask>(),adoptedReport=ref<Adopted>(),adoptedComparison=ref<Adopted>(),beforeReport=ref<{summary:string;interpretation:string}>(),related=ref<{exam:ArchiveRow;reasons:string[]}[]>([]),previousId=ref<number>()
const conflictingLocal=ref<{data:LabData;adoptedReport?:Adopted;adoptedComparison?:Adopted;beforeReport?:{summary:string;interpretation:string}}>()
const uploading=ref(false),importCommitting=ref(false)
const materialMode=ref<'DATA'|'EXTERNAL'>('DATA'),showImport=ref(false),importSourceId=ref<number>(),trendCode=ref(''),trendPoints=ref<TrendPoint[]>([]),trendLoading=ref(false),trendError=ref('')
let trendSerial=0
watch(trendCode,async code=>{const n=++trendSerial;trendPoints.value=[];trendError.value='';if(!code||!detail.value?.order.patientId){trendLoading.value=false;return}trendLoading.value=true;try{const points=await labApi.trend(detail.value.order.patientId,detail.value.profile,code,90);if(n===trendSerial&&!disposed)trendPoints.value=points}catch(e){if(n===trendSerial)trendError.value=(e as Error).message}finally{if(n===trendSerial)trendLoading.value=false}})
function addManualMetric(){if(data.value&&data.value.metrics.length<200){materialMode.value='DATA';data.value.metrics.push(newMetric())}}
async function prepareImport(){importCommitting.value=true;try{await save();return version.value}catch(e){importCommitting.value=false;throw e}}
async function onImported(result:ImportApplied){
  if(result.duplicate)return
  hydrating=true;data.value=clone(result.workspace.data);version.value=result.workspace.version;confirmed.value=false;dirty.value=false;lastFacts=facts();hydrating=false;
  materialMode.value='DATA';adoptedReport.value=undefined;adoptedComparison.value=undefined;beforeReport.value=undefined;cache();
  await action(async()=>{const ts=await labApi.tasks(id);analysis.value=ts.find(t=>t.kind==='ANALYSIS');report.value=ts.find(t=>t.kind==='REPORT')})
}
async function openHistory(orderId:number){await action(async()=>{await save();cache();await router.push(`/lab-orders/${orderId}/result`)})}
function attachmentName(id:number){return detail.value?.attachments.find(a=>a.id===id)?.originalName||`附件 ${id}`}
const readonly=computed(()=>detail.value?.order.status==='COMPLETED'),status=computed(()=>({PENDING:'待检验',PROCESSING:'检验中',COMPLETED:'已完成'}[detail.value?.order.status||'']||'')),analysisBusy=computed(()=>!!analysis.value&&['PENDING','RUNNING'].includes(analysis.value.status)),reportBusy=computed(()=>!!report.value&&['PENDING','RUNNING'].includes(report.value.status))
const samplingReady=computed(()=>{const s=data.value?.sampling;return !!s&&!!s.patientVerified&&!!s.sampleType.trim()&&(!s.collectedAt||!!s.dateSource.trim())})
const metricsReady=computed(()=>{const current=data.value;if(!current)return false;if(!current.metrics.length)return !!current.summary.trim()&&!!current.interpretation.trim();return current.metrics.every(m=>!!m.name.trim()&&m.reviewed&&(!!m.rawValue.trim()||!!m.unreadableReason.trim()))})
const dataReady=computed(()=>samplingReady.value&&metricsReady.value)
const reportReady=computed(()=>!!data.value?.summary.trim()&&!!data.value?.interpretation.trim())
const canSubmit=computed(()=>confirmed.value&&!dirty.value&&reportReady.value)
const submitTitle=computed(()=>canSubmit.value?'可以提交报告':!confirmed.value||dirty.value?'请先确认指标数据':'请补全医生报告')
const submitHint=computed(()=>reportReady.value?'':'结果摘要和医生解读均为必填')
let hydrating=true,disposed=false,serial=0,lastFacts='',saveTimer:ReturnType<typeof setTimeout>|undefined,pollTimer:ReturnType<typeof setTimeout>|undefined,pendingSave:Promise<void>|undefined
const clone=<T,>(value:T):T=>JSON.parse(JSON.stringify(value))
function facts(){return JSON.stringify([data.value?.sampling,data.value?.metrics,data.value?.verificationNote])}
function cache(){if(hydrating||readonly.value||!data.value||conflictingLocal.value||disposed||!getDoctorToken())return;try{sessionStorage.setItem(key,JSON.stringify({version:version.value,data:data.value,adoptedReport:adoptedReport.value,adoptedComparison:adoptedComparison.value,beforeReport:beforeReport.value,dirty:dirty.value}))}catch{error.value='本地草稿保存失败，请及时保存到服务器'}}
function resolveConflict(local:boolean){const saved=conflictingLocal.value;conflictingLocal.value=undefined;if(local&&saved){data.value=clone(saved.data);adoptedReport.value=saved.adoptedReport;adoptedComparison.value=saved.adoptedComparison;beforeReport.value=saved.beforeReport;confirmed.value=false;dirty.value=true}else{adoptedReport.value=undefined;adoptedComparison.value=undefined;beforeReport.value=undefined}cache()}
watch(data,()=>{if(hydrating||readonly.value)return;dirty.value=true;if(lastFacts!==facts())confirmed.value=false;cache();clearTimeout(saveTimer);saveTimer=setTimeout(()=>void save().catch(e=>error.value=(e as Error).message),1400)},{deep:true,flush:'sync'})
async function save(){
  clearTimeout(saveTimer);if(conflictingLocal.value)throw new Error('请先选择本地或服务器草稿');if(pendingSave)await pendingSave;if(!dirty.value||!data.value||readonly.value||disposed)return
  pendingSave=(async()=>{saving.value=true;try{while(dirty.value&&!disposed){const snapshot=clone(data.value!),sent=JSON.stringify(snapshot);const w=await labApi.save(id,version.value,snapshot);version.value=w.version;dirty.value=JSON.stringify(data.value)!==sent;confirmed.value=!dirty.value&&w.confirmed;lastFacts=JSON.stringify([snapshot.sampling,snapshot.metrics,snapshot.verificationNote]);cache()}}finally{saving.value=false;pendingSave=undefined}})();await pendingSave
}
async function action(fn:()=>Promise<void>){if(acting.value)return;acting.value=true;error.value='';try{await fn()}catch(e){error.value=(e as Error).message}finally{acting.value=false}}
async function load(){const n=++serial;loading.value=true;error.value='';hydrating=true;try{
  const d=await labApi.detail(id);if(n!==serial||disposed)return;detail.value=d;data.value=clone(d.workspace.data);version.value=d.workspace.version;confirmed.value=d.workspace.confirmed;dirty.value=false
  if(d.result){data.value.summary=d.result.resultSummary||'';data.value.interpretation=d.result.doctorInterpretation||'';sessionStorage.removeItem(key)}
  else{const raw=sessionStorage.getItem(key);if(raw){const local=JSON.parse(raw);if(local.version===version.value){adoptedReport.value=local.adoptedReport;adoptedComparison.value=local.adoptedComparison;beforeReport.value=local.beforeReport;data.value=local.data;dirty.value=!!local.dirty;if(dirty.value)confirmed.value=false}else if(local.dirty){conflictingLocal.value=local;confirmed.value=false}}}
  lastFacts=JSON.stringify([d.workspace.data.sampling,d.workspace.data.metrics,d.workspace.data.verificationNote]);catalog.value=d.profile?await labApi.catalog(d.profile):[]
  const ts=await labApi.tasks(id);analysis.value=ts.find(t=>t.kind==='ANALYSIS');report.value=ts.find(t=>t.kind==='REPORT');related.value=await labApi.related(id);previousId.value=related.value.find(c=>c.exam.structured)?.exam.orderId||undefined
  const incoming=Number(route.query.comparisonTask);if(incoming&&!readonly.value&&!conflictingLocal.value){const t=await labApi.task(incoming);if(t.orderId!==id||!['APPLIED','CONFIRMED'].includes(t.status))throw new Error('对比结果过期或不属于本次检验');const applied=await labApi.apply(t.id,t.version);if(adoptedComparison.value?.taskId!==applied.taskId||adoptedComparison.value?.version!==applied.version){if(!removeComparison())throw new Error(error.value);data.value!.interpretation=[data.value!.interpretation,applied.text].filter(Boolean).join('\n\n');adoptedComparison.value=applied;dirty.value=true}await router.replace({path:route.path,query:{}})}
  poll()
}catch(e){error.value=(e as Error).message}finally{if(n===serial){hydrating=false;loading.value=false;cache()}}}
function poll(){clearTimeout(pollTimer);if(disposed||!(analysisBusy.value||reportBusy.value))return;pollTimer=setTimeout(async()=>{try{for(const target of [analysis,report])if(target.value&&['PENDING','RUNNING'].includes(target.value.status)){const r=await labApi.task(target.value.id);if(!disposed)target.value=r}poll()}catch(e){error.value=`状态查询失败，可刷新恢复：${(e as Error).message}`}},2000)}
async function confirmData(){await action(async()=>{await save();const w=await labApi.confirmData(id,version.value);version.value=w.version;confirmed.value=w.confirmed;cache()})}
function addSelection(s:Selection){if(analysisBusy.value)return;if(selections.value.length>=24){error.value='单次最多24张或页，请缩小范围';return}if(!selections.value.some(x=>x.attachmentId===s.attachmentId&&x.pages[0]===s.pages[0]))selections.value.push(s)}
async function generate(kind:string){await action(async()=>{if(!detail.value?.profile)throw new Error('此检验项目尚未配置结构化检验类型，仅支持手工录入');await save();const t=await labApi.startTask(id,{kind,version:version.value,...(kind==='ANALYSIS'?{selections:selections.value}:{})});if(kind==='ANALYSIS'){analysis.value=t;const updated=await labApi.detail(id);version.value=updated.workspace.version;confirmed.value=false;if(report.value)report.value=await labApi.task(report.value.id);cache()}else report.value=t;poll()})}
async function cancel(t:LabTask){await action(async()=>{const r=await labApi.cancelTask(t.id,t.version);if(r.kind==='ANALYSIS')analysis.value=r;else report.value=r})}
function importAnalysis(){if(!analysis.value?.result||!data.value)return;const a=analysis.value.result as Analysis;for(const m of a.metrics){if(!data.value.metrics.some(x=>x.id===m.id))data.value.metrics.push({...newMetric(),...m,reviewed:false})}if(a.warnings.length)error.value='请处理识别提示，并在核对说明中记录结果：'+a.warnings.join('；')}
async function confirmReport(){await action(async()=>{await save();report.value=await labApi.confirmTask(report.value!.id,report.value!.version)})}
async function applyReport(){await action(async()=>{await save();const applied=await labApi.apply(report.value!.id,report.value!.version);if(adoptedReport.value?.taskId===applied.taskId&&adoptedReport.value?.version===applied.version)return;if(!beforeReport.value)beforeReport.value={summary:data.value!.summary,interpretation:data.value!.interpretation.replace(adoptedComparison.value?.text||'\u0000','').trim()};data.value!.summary=applied.report!.summary;data.value!.interpretation=[applied.report!.interpretation,applied.report!.recommendations,applied.report!.limitations,adoptedComparison.value?.text].filter(Boolean).join('\n\n');adoptedReport.value=applied;report.value=await labApi.task(applied.taskId);await save();cache()})}
function removeReport(){if(beforeReport.value&&data.value){data.value.summary=beforeReport.value.summary;data.value.interpretation=[beforeReport.value.interpretation,adoptedComparison.value?.text].filter(Boolean).join('\n\n')}adoptedReport.value=undefined;beforeReport.value=undefined;cache()}
function removeComparison(){if(adoptedComparison.value&&data.value){if(!data.value.interpretation.includes(adoptedComparison.value.text)&&data.value.interpretation.trim()){error.value='对比段落已被编辑，请先从医生解读中删除该段（或清空解读）后再撤销，避免保留旧 AI 内容';return false}data.value.interpretation=data.value.interpretation.replace(adoptedComparison.value.text,'').trim();if(beforeReport.value)beforeReport.value.interpretation=beforeReport.value.interpretation.replace(adoptedComparison.value.text,'').trim()}adoptedComparison.value=undefined;cache();return true}
async function editReport(){await action(async()=>{report.value=await labApi.editTask(report.value!.id,report.value!.version);removeReport()})}
async function upload(files:File[]){await action(async()=>{
  if(!files.length)return
  for(const file of files){if(!['image/jpeg','image/png','image/webp','application/pdf'].includes(file.type))throw new Error(`不支持的报告类型：${file.name}`);if(file.size>50*1024*1024)throw new Error(`文件 ${file.name} 超过50MB`)}
  await save();uploading.value=true;let uploaded=0
  try{for(const file of files){const signed=await labApi.upload(id,file);const response=await fetch(signed.uploadUrl,{method:'PUT',body:file,headers:{'Content-Type':file.type}});if(!response.ok)throw new Error('报告文件上传失败，请重试');await labApi.confirmUpload(id,signed.attachmentId);uploaded++}}
  finally{uploading.value=false;if(uploaded){const updated=await labApi.detail(id);detail.value=updated;version.value=updated.workspace.version;confirmed.value=false;const tasks=await labApi.tasks(id);analysis.value=tasks.find(t=>t.kind==='ANALYSIS');report.value=tasks.find(t=>t.kind==='REPORT');cache()}}
})}
async function deleteFile(aid:number){await action(async()=>{await save();await labApi.deleteAttachment(id,aid);selections.value=selections.value.filter(s=>s.attachmentId!==aid);const d=await labApi.detail(id);detail.value=d;version.value=d.workspace.version;confirmed.value=false;cache()})}
async function locate(source:string){if(source.startsWith('lis:')){importSourceId.value=Number(source.split(':')[1]);showImport.value=true;return}materialMode.value='EXTERNAL';await nextTick();await viewer.value?.locate(source);document.querySelector('.lab-report-canvas')?.scrollIntoView({behavior:'smooth',block:'center'})}
async function openComparison(){await action(async()=>{await save();cache();await router.push({path:'/lab-comparison',query:{previous:previousId.value,current:id,from:'record'}})})}
async function complete(){await action(async()=>{await save();await labApi.complete(id,{version:version.value,acceptedDraftId:adoptedReport.value?.taskId,draftVersion:adoptedReport.value?.version,acceptedComparisonId:adoptedComparison.value?.taskId,comparisonVersion:adoptedComparison.value?.version});sessionStorage.removeItem(key);adoptedReport.value=undefined;adoptedComparison.value=undefined;await load()})}
async function back(){await action(async()=>{await save();await router.push('/lab-workbench')})}
onMounted(load);onBeforeUnmount(()=>{cache();disposed=true;serial++;clearTimeout(saveTimer);clearTimeout(pollTimer)})
</script>
