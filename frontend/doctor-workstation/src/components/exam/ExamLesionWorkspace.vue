<template>
  <section class="lesion-workspace" aria-label="胸部CT肺结节工作区">
    <div v-if="error" class="lesion-notice error" role="alert">{{ error }}</div>
    <div v-if="!state.enabled" class="lesion-notice">肺结节服务尚未启用。完成本地 DICOM 网关及 GPU 配置后可使用；当前可继续普通影像流程和手工报告。</div>
    <div v-else-if="runtimeMetadataPresent" class="runtime-banner" :class="{demo: state.demoOnly, offline: state.runtimeAvailable===false}" role="status">
      <strong>检测：{{ runtimeLabel }}</strong>
      <span>检索：{{ retrievalLabel }}</span>
      <span v-if="state.demoOnly">仅用于流程演示，结果不可作为临床结论。</span>
      <span v-if="state.modelRevision">模型 {{ state.modelRevision }}</span>
      <span v-if="state.indexRevision">索引 {{ state.indexRevision }}</span>
      <span v-if="state.executionMode==='REMOTE_GPU_UNAVAILABLE'">研究 GPU 主机不可用，未回退到演示模型，也未生成模拟结果。</span>
      <span v-else-if="state.runtimeAvailable===false">网关状态待恢复，提交任务前请检查连接。</span>
    </div>
    <div class="lesion-grid">
      <section class="section-card viewer-card">
        <div class="section-title">CT 序列与病灶定位 <span class="section-caption">仅肺结节辅助分析</span></div>
        <div class="lesion-body">
          <details :open="!state.seriesId || !state.pixelsReviewed" class="source-settings">
            <summary>资料与序列设置{{ state.seriesId ? ' · 已选择序列' : '' }}</summary>
          <label v-if="!readonly" class="dicom-drop" @dragover.prevent @drop.prevent="dropFiles">
            <input type="file" multiple accept=".dcm,.dicom,.zip,application/dicom" :disabled="busy || !state.enabled" @change="chooseFiles" />
            <strong>选择或拖入 DICOM 文件／ZIP</strong><span>单批 2GB · 最多 2000 个实例 · 常规单帧 CT</span>
          </label>
          <template v-if="state.import">
            <div class="lesion-notice">DICOM 患者标识：{{ state.import.patientIdentifier }}。请与本订单患者 <strong>{{ patientName }}</strong> 核对；不按姓名自动合并。</div>
            <label>选择序列
              <select v-model="selectedSeries" :disabled="busy || readonly" @change="changePreview">
                <option v-for="(s,i) in state.import.series" :key="s.id" :value="s.id">序列 {{ i+1 }} · {{ s.shape[2] }} 层 · {{ s.spacing[2].toFixed(2) }}mm 层间距</option>
              </select>
            </label>
            <div v-if="!readonly" class="check-list">
              <label><input type="checkbox" v-model="patientChecked" :disabled="busy" /> 已核对患者与当前订单对应</label>
              <label><input type="checkbox" v-model="pixelsChecked" :disabled="busy" /> 已检查全部切片，无烧录姓名、编号等身份信息，可发送去标识化像素</label>
              <span v-if="series?.burnedInFlag" class="warning">存在烧录身份信息风险或标记未知，需逐片检查；发现身份信息时请重新脱敏导出。</span>
              <button class="btn btn-secondary" :disabled="busy || !patientChecked" @click="selectSeries">保存序列与核对状态</button>
            </div>
          </template>
          </details>
          <template v-if="state.import">
            <div class="viewer-controls">
              <label>窗宽 <input type="number" v-model.number="width" min="1" max="10000" @change="preview" /></label>
              <label>窗位 <input type="number" v-model.number="center" @change="preview" /></label>
              <label>缩放 <input type="range" v-model.number="zoom" min="1" max="3" step="0.1" /></label>
            </div>
            <div class="ct-viewport">
              <svg v-if="frame && series" ref="canvas" :viewBox="`0 0 ${series.shape[0]} ${series.shape[1]}`" :style="{width:`${zoom*100}%`,height:`${zoom*100}%`}" @pointerdown="drawStart" @pointerup="drawEnd">
                <image :href="frame" :width="series.shape[0]" :height="series.shape[1]" />
                <g v-for="l in visibleLesions" :key="l.lesionId" @click.stop="focusLesion(l)">
                  <rect :x="l.box[0]" :y="l.box[1]" :width="l.box[3]-l.box[0]" :height="l.box[4]-l.box[1]" fill="transparent" :stroke="selectedLesion===l.lesionId?'#ffda6b':'#66e2bc'" stroke-width="2" />
                  <text :x="l.box[0]" :y="Math.max(12,l.box[1]-4)" fill="#ffda6b" font-size="12">{{ l.lesionId }}</text>
                </g>
              </svg>
              <div v-else class="viewer-empty">{{ loadingFrame?'正在读取切片…':'选择序列后查看影像' }}</div>
            </div>
            <div class="slice-control" v-if="series">
              <button class="btn btn-secondary" :disabled="slice===0" @click="slice--;preview()">上一层</button>
              <input aria-label="CT切片" type="range" v-model.number="slice" :max="series.shape[2]-1" min="0" @input="preview" />
              <span>{{ slice+1 }} / {{ series.shape[2] }}</span>
              <button class="btn btn-secondary" :disabled="slice>=series.shape[2]-1" @click="slice++;preview()">下一层</button>
            </div>
            <p class="muted">原始方向：{{ series?.orientation.join(', ') }}。ROI 坐标对应原始体数据 XYZ；可拖动画框，并在右侧调整跨层范围。</p>
          </template>
        </div>
      </section>
      <section class="section-card review-card">
        <div class="section-title">病灶核对与 AI 报告</div>
        <div class="lesion-body">
          <EvidenceGateBadge v-if="retrievalStatus || cases.length" :summary="lesionEvidenceSummary" :model-used="true" />
          <div v-if="running || busy || reportRunning" class="lesion-notice progress" role="status" aria-live="polite"><span class="spinner spinner-sm"></span>{{ busyLabel || (reportRunning?'正在生成引用报告':state.phase) }} · 已等待 {{ elapsed }} 秒</div>
          <div v-else-if="state.phase" class="lesion-notice">{{ state.phase }}</div>
          <div v-if="state.error" class="lesion-notice error">{{ state.error }}</div>
          <div class="lesion-actions" v-if="!readonly">
            <button class="btn btn-primary" :disabled="blocked || !state.pixelsReviewed" @click="action('detect')">检测肺结节</button>
            <button class="btn btn-secondary" :disabled="blocked || !series || !state.seriesId" @click="addLesion">手工添加 ROI</button>
            <button class="btn btn-secondary" :disabled="busy || !state.import" @click="action('cancel')">取消／撤销确认</button>
          </div>
          <div class="tab-bar"><button v-for="(t,i) in tabs" :key="t" :class="{active:tab===i}" @click="tab=i">{{ t }}</button></div>
          <div class="review-scroll" v-if="tab===0">
            <p class="muted">候选框尺寸不是临床长径；检测分数不是患癌概率。未保留候选不表示胸部 CT 正常。</p>
            <div v-if="!lesions.length" class="empty">暂无保留的肺结节候选，可检测或手工添加。</div>
            <article v-for="(l,i) in lesions" :key="l.lesionId" class="lesion-row" :class="{selected:selectedLesion===l.lesionId}">
              <header><button @click="focusLesion(l)">{{ l.lesionId }} · 定位第 {{ Math.floor((l.box[2]+l.box[5])/2)+1 }} 层</button><span>{{ l.origin==='DOCTOR'?'医生标注':`检测分数 ${l.confidence.toFixed(3)}` }}</span><button v-if="!readonly" :disabled="blocked" @click="removeLesion(i)">删除</button></header>
              <span v-if="l.lowConfidence" class="warning">低置信度候选，请重点核对</span>
              <label>部位 <input v-model="l.anatomy" :disabled="readonly || blocked" @input="edited" /></label>
              <label>确认所见 <textarea v-model="l.description" :disabled="readonly || blocked" @input="edited" rows="2" /></label>
              <label>医生核对的测量值 <input v-model="l.measurement" :disabled="readonly || blocked" placeholder="无可靠测量依据时留空" @input="edited" /></label>
              <label>确认长径 (mm) <input v-model.number="l.sizeMm" type="number" min="0.1" max="500" step="0.1" :disabled="readonly || blocked" placeholder="未测量时留空" @input="edited" /></label>
              <details><summary>调整三维框坐标／查看候选框尺寸</summary><div class="box-inputs"><label v-for="(name,j) in ['X起','Y起','Z起','X止','Y止','Z止']" :key="name">{{ name }}<input type="number" step="0.1" v-model.number="l.box[j]" :disabled="readonly || blocked" @input="edited" /></label></div><p>候选框尺寸：{{ boxSize(l) }} mm（非临床长径）</p></details>
              <button class="btn btn-secondary" :disabled="dirty || !state.analysisTaskId" @click="showCases(l)">查看相似病例</button>
            </article>
          </div>
          <div class="review-scroll" v-if="tab===1">
            <p class="muted">{{ selectedLesion || '请先选择病灶' }} · 相似病例仅提供参考，不构成当前患者诊断。</p>
            <p v-if="positionPrior?.locations.length" class="muted">历史病例位置：{{ positionPrior.locations.map(l=>`${l.anatomy} ${l.count}/${positionPrior!.caseCount}`).join('；') }}。仅供 ROI 对比。</p>
            <p v-if="retrievalStatus==='LOW_CONFIDENCE_FINDING'" class="warning">该病灶小于 2mm 且检测置信度低，已单列供人工复核。</p>
            <p v-if="retrievalStatus==='REVIEW_REQUIRED'" class="warning">检索证据不足以支持可靠重排，需要医生复核；相似病例不会作为确定性诊断结论。{{ abstainReason ? `原因：${abstainReason}` : '' }}</p>
            <p v-if="retrievalStatus==='MATCHED' && retrievalConfidence !== undefined" class="muted">检索置信度 {{ retrievalConfidence.toFixed(3) }} · 仅表示本次候选排序信号，不代表患病概率。</p>
            <p v-if="!cases.length">无匹配病例依据，仍可基于确认所见与可用指南整理报告。</p>
            <article v-for="c in cases" :key="c.evidenceId" class="lesion-row"><strong>{{ c.caseId }} · {{ evidenceLabel(c.evidenceType) }}</strong><img v-if="c.roiImage" class="case-roi" :src="c.roiImage" alt="历史病例ROI" /><div v-else class="case-roi-empty" role="status">当前演示索引未提供可展示的 ROI 图像，仅显示结构化检索证据。</div><p>{{ c.excerpt }}</p><p class="muted">来源：{{ c.source }} · 版本：{{ c.version }} · 证据：{{ c.evidenceId }}</p><p v-if="c.channelContributions" class="muted">排序贡献：{{ Object.entries(c.channelContributions).map(([name,v])=>`${name} 第${v.rank ?? '未入榜'}位`).join('；') }}</p></article>
          </div>
          <div class="review-scroll" v-if="tab===2">
            <template v-if="report"><div class="draft-nav"><button @click="draftPage=(draftPage+3)%4">←</button><strong>{{ draftTitles[draftPage] }}</strong><button @click="draftPage=(draftPage+1)%4">→</button></div><p class="draft-text">{{ draftText }}</p><button v-if="!readonly" class="btn btn-primary" :disabled="blocked || dirty" @click="adopt">采用草稿至医生报告</button></template>
            <p v-else>{{ reportTask?.error || '完成病灶核对和病例检索后生成草稿。' }}</p>
          </div>
          <div class="review-scroll" v-if="tab===3"><article v-for="(c,i) in report?.citations || []" :key="i" class="lesion-row"><strong>{{ c.title }}</strong><p>{{ c.excerpt }}</p><p>{{ c.source }} · {{ c.version }}</p></article><p v-if="!report?.citations.length">尚无实际采用的引用。</p></div>
          <div v-if="!readonly" class="lesion-actions bottom-actions">
            <button class="btn btn-secondary" :disabled="blocked || !state.seriesId" @click="confirm">确认本次病灶</button>
            <button v-if="state.retrievalEnabled===false || state.retrievalExecutionLocation==='REMOTE_RETRIEVAL_DISABLED'" class="btn btn-secondary" :disabled="blocked || dirty || state.status!=='CONFIRMED'" @click="action('retrieve')">整理不含相似病例的草稿</button>
            <button v-else class="btn btn-secondary" :disabled="blocked || dirty || state.status!=='CONFIRMED' || state.retrievalExecutionLocation==='REMOTE_GPU_UNAVAILABLE'" @click="action('retrieve')">检索相似病例</button>
            <button class="btn btn-primary" :disabled="blocked || dirty || !state.analysisTaskId" @click="generate">生成报告草稿</button>
          </div>
        </div>
      </section>
    </div>
  </section>
</template>

<script setup lang="ts">
import {ref,computed,onMounted,onBeforeUnmount,watch} from 'vue'
import {examAiRequest,getDoctorInfo} from '@/api/client'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'
import type {AiEvidenceSummary} from '@/types'
import type {LesionSession,Lesion,LesionCase,LesionMatch,PositionPrior,ReportData,ExamAiTask} from '@/types/examLesion'
const props=defineProps<{orderId:number;patientName:string;readonly?:boolean}>()
const draftKey=`exam-lesion-draft:${getDoctorInfo()?.id || getDoctorInfo()?.username || 'current'}:${props.orderId}`
const emit=defineEmits<{adopted:[id:number,report:ReportData];invalidated:[]}>()
const state=ref<LesionSession>({enabled:false,status:'EMPTY',version:0,pixelsReviewed:false,patientConfirmed:false,lesions:[]})
const lesions=ref<Lesion[]>([]),cases=ref<LesionCase[]>([]),selectedSeries=ref(''),selectedLesion=ref(''),frame=ref(''),slice=ref(0),width=ref(1500),center=ref(-600),zoom=ref(1)
const positionPrior=ref<PositionPrior>(),retrievalStatus=ref(''),retrievalConfidence=ref<number>(),abstainReason=ref<string|null>(),rankingMethod=ref('')
const patientChecked=ref(false),pixelsChecked=ref(false),busy=ref(false),busyLabel=ref(''),error=ref(''),dirty=ref(false),loadingFrame=ref(false),tab=ref(0),draftPage=ref(0),elapsed=ref(0)
const canvas=ref<SVGSVGElement>(),reportTask=ref<ExamAiTask>(),tabs=['病灶核对','相似病例','报告草稿','实际引用'],draftTitles=['确认所见','主要提示','有依据的建议','局限性']
const series=computed(()=>state.value.import?.series.find(s=>s.id===selectedSeries.value))
const running=computed(()=>['QUEUED','RUNNING'].includes(state.value.status)),reportRunning=computed(()=>['PENDING','RUNNING'].includes(reportTask.value?.status||''))
const blocked=computed(()=>busy.value||running.value||reportRunning.value||!state.value.enabled)
const report=computed(()=>['SUCCEEDED','ADOPTED'].includes(reportTask.value?.status||'')?reportTask.value?.result as ReportData:undefined)
const interfaceLabel=(value?:string)=>({local:'本地 CPU 演示',LOCAL_CPU_DEMO:'本地 CPU 演示',remote:'远程研究模型',REMOTE_GPU:'远程研究模型',REMOTE_GPU_UNAVAILABLE:'研究 GPU 主机不可用',REMOTE_RETRIEVAL_DISABLED:'未开启，不会回退到演示索引',LOCAL:'本地检索',UNKNOWN:'未知',DISABLED:'未启用',LEGACY:'兼容执行模式'} as Record<string,string>)[value||'UNKNOWN']||value||'未知'
const runtimeLabel=computed(()=>interfaceLabel(state.value.detectionExecutionLocation||state.value.executionMode))
const retrievalLabel=computed(()=>state.value.retrievalEnabled===false && state.value.retrievalExecutionLocation!=='REMOTE_GPU_UNAVAILABLE' ? interfaceLabel('REMOTE_RETRIEVAL_DISABLED') : interfaceLabel(state.value.retrievalExecutionLocation||state.value.executionMode))
const runtimeMetadataPresent=computed(()=>Boolean(state.value.executionMode || state.value.modelRevision || state.value.indexRevision || state.value.retrievalExecutionLocation || state.value.demoOnly !== undefined || state.value.runtimeAvailable !== undefined))
const draftText=computed(()=>report.value?[report.value.findings,report.value.impression,report.value.recommendations||'无适用建议',report.value.limitations][draftPage.value]:'')
const lesionEvidenceSummary=computed<AiEvidenceSummary>(() => ({
  gate: retrievalStatus.value === 'REVIEW_REQUIRED' ? 'REVIEW_REQUIRED' : 'READY_FOR_REVIEW',
  evidenceMode: 'VISION',
  claimCount: cases.value.length ? 1 : 0,
  supportedClaimCount: cases.value.length ? 1 : 0,
  validSourceCount: cases.value.length,
  conflict: retrievalStatus.value === 'REVIEW_REQUIRED',
  reasonCodes: retrievalStatus.value === 'REVIEW_REQUIRED' ? ['SOURCE_CONFLICT'] : [],
  traceId: `lesion-retrieval-${props.orderId}`,
}))
const visibleLesions=computed(()=>selectedSeries.value===state.value.seriesId?lesions.value.filter(l=>slice.value>=l.box[2]&&slice.value<l.box[5]):[])
let timer:ReturnType<typeof setInterval>,polling=false,previewSerial=0,disposed=false
const request=<T,>(path='',body?:unknown)=>examAiRequest<T>(props.orderId,`lesions${path?'/'+path:''}`,body)
function apply(s:LesionSession){state.value=s;lesions.value=JSON.parse(JSON.stringify(s.lesions||[]));patientChecked.value=s.patientConfirmed;pixelsChecked.value=s.pixelsReviewed;if(!selectedSeries.value)selectedSeries.value=s.seriesId||s.import?.series[0]?.id||''}
async function protect(label:string,fn:()=>Promise<void>){busy.value=true;busyLabel.value=label;elapsed.value=0;error.value='';try{await fn()}catch(e){error.value=e instanceof Error?e.message:'操作失败'}finally{busy.value=false;busyLabel.value=''}}
async function load(){const s=await request<LesionSession>();if(!dirty.value)apply(s);else state.value=s;if(s.analysisTaskId){const tasks=await examAiRequest<ExamAiTask[]>(props.orderId,'tasks');reportTask.value=tasks.find(t=>t.kind==='REPORT'&&t.parentId===s.analysisTaskId&&t.status!=='STALE')}}
async function files(items:File[]){if(props.readonly||busy.value||!state.value.enabled)return;await protect('上传并解析 DICOM',async()=>{if(items.length>2000||items.reduce((a,b)=>a+b.size,0)>2*1024**3)throw Error('单批最多2GB、2000个文件');const data=new FormData();items.forEach(f=>data.append('files',f));apply(await request<LesionSession>('import',data));dirty.value=false;reportTask.value=undefined;emit('invalidated');selectedSeries.value=state.value.import?.series[0]?.id||'';await changePreview()})}
function chooseFiles(e:Event){void files(Array.from((e.target as HTMLInputElement).files||[]));(e.target as HTMLInputElement).value=''}
function dropFiles(e:DragEvent){void files(Array.from(e.dataTransfer?.files||[]))}
async function changePreview(){slice.value=0;await preview()}
async function preview(){if(!selectedSeries.value)return;const serial=++previewSerial;loadingFrame.value=true;try{const r=await request<{dataUrl:string}>(`series/${selectedSeries.value}/slices/${slice.value}?width=${width.value}&center=${center.value}`);if(serial===previewSerial&&!disposed)frame.value=r.dataUrl}catch(e){if(serial===previewSerial)error.value=String(e)}finally{if(serial===previewSerial)loadingFrame.value=false}}
async function selectSeries(){await protect('保存核对状态',async()=>{apply(await request<LesionSession>('select',{version:state.value.version,seriesId:selectedSeries.value,patientConfirmed:patientChecked.value,pixelsReviewed:pixelsChecked.value}));dirty.value=false;reportTask.value=undefined;emit('invalidated')})}
async function action(name:string){await protect('提交任务',async()=>{apply(await request<LesionSession>(name,{version:state.value.version}));dirty.value=false;reportTask.value=undefined;emit('invalidated')})}
async function edited(){emit('invalidated');reportTask.value=undefined;cases.value=[];if(dirty.value)return;dirty.value=true;if(['CONFIRMED','RETRIEVED'].includes(state.value.status))await protect('使旧草稿失效',async()=>{state.value=await request<LesionSession>('cancel',{version:state.value.version})})}
function addLesion(){if(!series.value)return;void edited();const [x,y,z]=series.value.shape;const l:Lesion={lesionId:`M${Date.now()}`,box:[x/2-10,y/2-10,slice.value,x/2+10,y/2+10,Math.min(z,slice.value+1)],origin:'DOCTOR',confidence:1,mask:null,anatomy:'肺',description:'',measurement:'',lowConfidence:false};lesions.value.push(l);selectedLesion.value=l.lesionId;tab.value=0}
function removeLesion(i:number){void edited();lesions.value.splice(i,1)}
function focusLesion(l:Lesion){selectedLesion.value=l.lesionId;selectedSeries.value=state.value.seriesId||selectedSeries.value;slice.value=Math.floor((l.box[2]+l.box[5]-1)/2);void preview()}
function boxSize(l:Lesion){return series.value?[0,1,2].map(i=>((l.box[i+3]-l.box[i])*series.value!.spacing[i]).toFixed(2)).join(' × '):'—'}
let start:number[]|undefined
function point(e:PointerEvent){if(!canvas.value)return;const p=canvas.value.createSVGPoint();p.x=e.clientX;p.y=e.clientY;const m=canvas.value.getScreenCTM();if(!m)return;const v=p.matrixTransform(m.inverse());return [v.x,v.y]}
function drawStart(e:PointerEvent){if(props.readonly||blocked.value||!state.value.seriesId||selectedSeries.value!==state.value.seriesId)return;start=point(e);canvas.value?.setPointerCapture(e.pointerId)}
function drawEnd(e:PointerEvent){const end=point(e);if(!start||!end||!series.value)return;const a=start;start=undefined;if(Math.abs(end[0]-a[0])<3||Math.abs(end[1]-a[1])<3)return;addLesion();lesions.value[lesions.value.length-1].box=[Math.max(0,Math.min(a[0],end[0])),Math.max(0,Math.min(a[1],end[1])),slice.value,Math.min(series.value.shape[0],Math.max(a[0],end[0])),Math.min(series.value.shape[1],Math.max(a[1],end[1])),slice.value+1]}
async function confirm(){await protect('确认病灶数据',async()=>{apply(await request<LesionSession>('confirm',{version:state.value.version,lesions:lesions.value}));dirty.value=false;emit('invalidated')})}
async function showCases(l:Lesion){selectedLesion.value=l.lesionId;tab.value=1;await protect('读取相似病例',async()=>{const match=await request<LesionMatch>(`cases/${l.lesionId}`);cases.value=match.cases||[];positionPrior.value=match.positionPrior;retrievalStatus.value=match.retrievalStatus||'';retrievalConfidence.value=match.retrievalConfidence;abstainReason.value=match.abstainReason||null;rankingMethod.value=match.rankingMethod||''})}
function evidenceLabel(type:string){return ({RADIOLOGIST_RATING:'放射科医师评分（非病理）',REPORT_DIAGNOSIS:'历史报告诊断',FOLLOW_UP:'随访结论',PATHOLOGY:'病理结果'} as Record<string,string>)[type]||type}
async function generate(){await protect('提交报告生成任务',async()=>{const parent=await examAiRequest<ExamAiTask>(props.orderId,`tasks/${state.value.analysisTaskId}`);reportTask.value=await examAiRequest<ExamAiTask>(props.orderId,`tasks/${parent.id}/report`,{version:parent.confirmedVersion});tab.value=2;emit('invalidated')})}
async function adopt(){if(!reportTask.value||!report.value)return;await protect('采用报告草稿',async()=>{const t=await examAiRequest<ExamAiTask>(props.orderId,`tasks/${reportTask.value!.id}/adopt`,{});reportTask.value=t;emit('adopted',t.id,t.result as ReportData)})}
function saveLocal(){try{if(dirty.value&&!props.readonly)sessionStorage.setItem(draftKey,JSON.stringify({version:state.value.version,seriesId:state.value.seriesId,lesions:lesions.value}));else sessionStorage.removeItem(draftKey)}catch{error.value='浏览器未能保留ROI修改，请先确认保存后离开'}}
function restoreLocal(){try{const raw=sessionStorage.getItem(draftKey);if(!raw||props.readonly)return;const saved=JSON.parse(raw);if(saved.version===state.value.version&&saved.seriesId===state.value.seriesId){lesions.value=saved.lesions;dirty.value=true;emit('invalidated')}else{sessionStorage.removeItem(draftKey);error.value='本地ROI草稿对应旧资料版本，已恢复服务器最新数据'}}catch{error.value='本地ROI草稿无法读取'}}
watch([lesions,dirty,()=>state.value.version],saveLocal,{deep:true})
onMounted(async()=>{await protect('恢复工作区',async()=>{await load();restoreLocal();if(selectedSeries.value)await preview()});timer=setInterval(async()=>{if(busy.value||running.value||reportRunning.value)elapsed.value+=2;if(polling||busy.value||dirty.value||(!running.value&&!reportRunning.value))return;polling=true;try{await load()}catch(e){error.value=String(e)}finally{polling=false}},2000)})
onBeforeUnmount(()=>{saveLocal();disposed=true;clearInterval(timer)})
</script>

<style scoped>
.source-settings{border:1px solid var(--border);padding:10px;border-radius:8px}.source-settings summary{cursor:pointer;font-size:13px;color:var(--accent)}.source-settings[open]>*:not(summary){margin-top:12px}
.runtime-banner{display:flex;align-items:center;gap:8px;flex-wrap:wrap;padding:10px 12px;border:1px solid color-mix(in srgb,var(--accent) 35%,var(--border));border-radius:8px;background:var(--accent-light,#eef7f4);font-size:12px;line-height:1.5}.runtime-banner.demo{border-color:#d59b32;background:#fff8e8}.runtime-banner.offline{border-color:#c77b7b;background:#fff0ee}.runtime-banner span{color:var(--muted)}
.lesion-workspace{grid-column:1/-1;min-width:0}.lesion-grid{display:grid;grid-template-columns:minmax(0,1.1fr) minmax(360px,.9fr);gap:16px;align-items:start}.section-card{min-width:0;margin:0}.lesion-body{padding:16px;display:flex;flex-direction:column;gap:12px}.lesion-notice{padding:12px;border-radius:8px;background:var(--accent-light,#eef7f4);font-size:13px;line-height:1.6;overflow-wrap:anywhere}.error{background:#fff0ee;color:#a03535}.warning{color:#9b6717;font-size:12px}.muted,.section-caption{color:var(--muted);font-size:12px;line-height:1.6}.dicom-drop{border:1px dashed var(--accent);border-radius:10px;padding:18px;text-align:center;display:flex;flex-direction:column;gap:8px;cursor:pointer}.dicom-drop input{max-width:100%}.dicom-drop span{font-size:12px;color:var(--muted)}label{display:flex;gap:8px;align-items:center;font-size:13px;flex-wrap:wrap}input:not([type=checkbox]):not([type=range]):not([type=file]),select,textarea{border:1px solid var(--border);border-radius:6px;padding:7px;min-width:0;background:var(--surface);color:var(--fg)}select,textarea{width:100%}.check-list{display:grid;gap:8px}.viewer-controls{display:flex;gap:10px;flex-wrap:wrap}.viewer-controls input[type=number]{width:75px}.viewer-controls input[type=range]{width:85px}.ct-viewport{height:440px;background:#070c10;overflow:auto;position:relative;border-radius:8px}.ct-viewport svg{display:block;touch-action:none}.viewer-empty{display:grid;place-items:center;height:100%;color:#a5b1bd}.slice-control{display:flex;align-items:center;gap:8px;font-size:12px}.slice-control input{flex:1;min-width:30px}.lesion-actions{display:flex;gap:8px;flex-wrap:wrap}.tab-bar{display:flex;border-bottom:1px solid var(--border)}.tab-bar button{flex:1;padding:10px 3px;border:0;background:transparent;color:var(--muted);cursor:pointer}.tab-bar button.active{color:var(--accent);border-bottom:2px solid var(--accent)}.review-scroll{height:500px;overflow:auto;overscroll-behavior:contain;padding-right:4px}.lesion-row{padding:12px;border:1px solid var(--border);border-radius:8px;display:grid;gap:10px;margin-bottom:12px;overflow-wrap:anywhere}.lesion-row.selected{border-color:var(--accent)}.lesion-row header{display:flex;justify-content:space-between;gap:8px;font-size:12px;align-items:center}.lesion-row header button{background:none;border:0;color:var(--accent);cursor:pointer}.lesion-row label input,.lesion-row label textarea{flex:1}.box-inputs{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px;margin-top:8px}.box-inputs input{width:100%}.case-roi{width:100%;height:220px;object-fit:contain;background:#070c10}.case-roi-empty{min-height:110px;display:grid;place-items:center;padding:18px;text-align:center;background:#f5f8f6;color:var(--muted);font-size:12px}.draft-text{white-space:pre-wrap;line-height:1.8}.draft-nav{display:flex;justify-content:space-between;align-items:center;position:sticky;top:0;background:var(--surface);padding:10px}.bottom-actions{padding-top:12px;border-top:1px solid var(--border)}.progress{display:flex;align-items:center;gap:8px}.empty{padding:25px;color:var(--muted)}@media(max-width:1100px){.lesion-grid{grid-template-columns:minmax(0,1fr)}.ct-viewport{height:360px}.review-scroll{height:420px}}@media(max-width:600px){.lesion-body{padding:12px}.box-inputs{grid-template-columns:repeat(2,minmax(0,1fr))}.ct-viewport{height:300px}.slice-control .btn{padding:5px}.lesion-row header{flex-wrap:wrap}}
</style>
