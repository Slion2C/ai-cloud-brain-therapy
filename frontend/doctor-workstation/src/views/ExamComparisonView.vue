<template>
  <div class="archive-page">
    <button @click="back">← 返回{{ fromRecord?'检查录入':'患者档案' }}（保留手工内容）</button>
    <p v-if="loading" role="status">正在加载前后检查资料…</p>
    <div v-if="error" class="archive-alert" role="alert">{{ error }} <button @click="load">刷新资料</button></div>
    <template v-if="previous&&current">
      <header class="archive-heading"><div><small>LONGITUDINAL COMPARISON</small><h1>{{ current.exam.itemName }} · 前后影像对比</h1><p>{{ current.exam.patientName }} · 患者 ID {{ current.exam.patientId }}　/　{{ fromRecord?'可应用至本次录入':'历史报告只读' }}</p></div><span class="archive-badge">{{ compatibilityNames[conditions?.status||'NEEDS_REVIEW'] }}</span></header>
      <div class="archive-notice"><strong>{{ conditions?.reasons.join('；') }}</strong><p v-if="conditions?.missing.length">待补信息：{{ conditions.missing.join('、') }}</p><small>左右图未自动配准，相同页码不代表相同切面。请核对实际采集时间，不以报告完成时间代替。</small></div>
      <div class="comparison-tabs"><button :class="{active:tab==='image'}" @click="tab='image'">影像对比</button><button :class="{active:tab==='report'}" @click="tab='report'">报告对比</button></div>
      <div v-show="tab==='image'" class="comparison-grid"><ArchiveImageViewer ref="previousViewer" :detail="previous" label="PREVIOUS / 前次基线" @selection="previousSelection=$event" /><ArchiveImageViewer ref="currentViewer" :detail="current" label="CURRENT / 本次检查" @selection="currentSelection=$event" /></div>
      <div v-if="tab==='report'" class="comparison-grid"><div v-for="(d,i) in [previous,current]" :key="d.exam.id" class="comparison-report"><small>{{ i?'本次':'前次基线' }} · {{ d.exam.orderNo }}</small><h3>{{ d.exam.status==='COMPLETED'?'最终报告 · 只读':'当前确认所见 · 未提交' }}</h3><p>{{ d.exam.status==='COMPLETED'?d.exam.summary:d.exam.metadata.confirmedFindings }}</p><p>{{ d.exam.report||'尚无最终报告' }}</p><small>既有报告文字不是独立影像识别证据。</small></div></div>
      <div class="comparison-grid comparison-conditions"><ArchiveMetadataEditor :order-id="previousId" :profile="previous.exam.profile" :value="previous.exam.metadata" label="前次" @dirty="previousDirty=$event" @saved="savedMetadata('previous',$event)" /><ArchiveMetadataEditor :order-id="currentId" :profile="current.exam.profile" :value="current.exam.metadata" label="本次" @dirty="currentDirty=$event" @saved="savedMetadata('current',$event)" /></div>
      <section class="archive-card comparison-scope"><div class="archive-row"><h3>选择对应影像 · {{ pairs.length*2 }} / 24 张或页</h3><button :disabled="!previousSelection||!currentSelection||busy||acting" @click="addPair">＋ 将当前两侧页加入对比</button></div><p class="archive-muted">每组由医生明确配对，最多12组。预览翻页不改变分析范围；可为同一目标选择多组对应切片。</p>
        <div class="comparison-pairs"><div v-for="(pair,i) in pairs" :key="i"><button @click="locatePair(pair)">第{{ i+1 }}组 · {{ sourceLabel(previous,pair.previous) }} ↔ {{ sourceLabel(current,pair.current) }}</button><button :disabled="busy||acting" aria-label="移除此配对" @click="removePair(i)">×</button></div></div>
        <label>实际共同可比范围<textarea v-model="scope" maxlength="2000" rows="2" :disabled="busy" placeholder="如选定脑窗的左侧基底节区域，其他层面未提供" @input="rangeChanged()" /></label><label><input v-model="correspondence" type="checkbox" :disabled="busy" @change="rangeChanged(false)" />已核对前后对应部位、实际先后顺序及资料局限</label>
      </section>
      <section class="archive-card comparison-ai"><header><h3>✧ AI 变化摘要 · 逐条核对</h3><span class="archive-badge">{{ task?.phase||'待启动' }}{{ rangeDirty?' · 范围已修改':'' }}</span></header>
        <div class="comparison-ai-body">
          <div v-if="busy" class="comparison-idle" role="status" aria-live="polite"><span class="archive-spinner"/><div><h3>正在生成前后对比，请稍候…</h3><p>{{ task?.phase }}。可继续查阅影像，返回后可恢复任务。</p></div></div>
          <template v-else-if="activeChange&&resultVisible"><div class="comparison-result-head"><span class="archive-badge">{{ changeNames[activeChange.category] }}</span><strong>{{ activeChange.structure }}</strong><small>{{ originNames[activeChange.origin] }}</small><button :disabled="lockedResult||acting" @click="removeChange">删除此项</button></div><div class="fields"><div><small>前次所见</small><p>{{ activeChange.previousFinding }}</p></div><div><small>本次所见</small><p>{{ activeChange.currentFinding }}</p></div></div><button @click="evidence(activeChange)">↗ 查看双侧证据</button><label>对比摘要<textarea v-model="activeChange.summary" maxlength="2000" :disabled="lockedResult||acting" rows="2" /></label><p class="archive-muted">局限：{{ activeChange.limitation }}</p><button v-if="lockedResult&&task?.status!=='FINALIZED'" :disabled="acting" @click="editResult">修改保留项（撤销确认）</button></template>
          <div v-else class="comparison-idle"><div><h3>{{ task?.status==='FAILED'?'生成失败，未返回模拟结果':task?.status==='STALE'||rangeDirty?'资料已变更，请重新生成':'每一条变化都应有双侧证据' }}</h3><p>{{ task?.error||'先保存两次检查的核对资料，选择对应图像并明确共同范围，再手动生成对比。缺失资料不等于病灶消失。' }}</p><p v-if="task?.status==='CANCELLED'">本次任务已取消，所选资料与手工内容保留。</p></div></div>
        </div>
        <footer><div class="comparison-actions"><button :disabled="index===0||!resultVisible" @click="index--">←</button><small>{{ changes.length?index+1:0 }} / {{ changes.length }} 条</small><button :disabled="index>=changes.length-1||!resultVisible" @click="index++">→</button></div><div class="comparison-actions"><button v-if="busy" :disabled="acting" @click="cancel">取消任务</button><template v-else><button v-if="task?.status==='SUCCEEDED'&&!rangeDirty" :disabled="acting||!changes.length||dirtyMetadata" @click="confirm">确认全部保留项</button><button v-if="task?.status==='CONFIRMED'||task?.status==='APPLIED'" class="primary" :disabled="acting||!fromRecord||!task.editableCurrent||rangeDirty||dirtyMetadata" @click="apply">应用摘要到本次报告</button><button :disabled="!canGenerate||acting" :class="{primary:!resultVisible}" @click="generate">{{ task?'重新生成对比':'生成 AI 对比' }}</button></template></div></footer>
      </section><p class="archive-muted">{{ fromRecord?'应用只追加经确认的对比摘要，医生继续编辑并终审。':'归档检查只读；从正在录入的检查发起才能应用摘要。' }} 数值变化需要可靠的同目标、同方法、同单位测量依据。本版不生成治疗或随访建议。</p>
    </template>
  </div>
</template>
<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRoute,useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { archiveApi } from '@/api/examArchive'
import type { ArchiveDetail, Compatibility, ComparisonPair, ComparisonTask, ComparisonChange, ExamMetadata } from '@/types/examArchive'
import type { Selection } from '@/types/examAi'
import { compatibilityNames, changeNames, originNames } from '@/types/examArchive'
import ArchiveImageViewer from '@/components/exam/ArchiveImageViewer.vue'
import ArchiveMetadataEditor from '@/components/exam/ArchiveMetadataEditor.vue'
import '@/assets/styles/exam-archive.css'
const route=useRoute(),router=useRouter(),previousId=Number(route.query.previous),currentId=Number(route.query.current),fromRecord=route.query.from==='record'
const previous=ref<ArchiveDetail>(),current=ref<ArchiveDetail>(),conditions=ref<Compatibility>(),loading=ref(false),acting=ref(false),error=ref(''),tab=ref('image')
const previousSelection=ref<Selection|null>(null),currentSelection=ref<Selection|null>(null),previousViewer=ref<InstanceType<typeof ArchiveImageViewer>>(),currentViewer=ref<InstanceType<typeof ArchiveImageViewer>>()
const previousDirty=ref(false),currentDirty=ref(false),dirtyMetadata=computed(()=>previousDirty.value||currentDirty.value),pairs=ref<ComparisonPair[]>([]),scope=ref(''),correspondence=ref(false),rangeDirty=ref(false)
const task=ref<ComparisonTask>(),changes=ref<ComparisonChange[]>([]),index=ref(0),activeChange=computed(()=>changes.value[index.value])
const busy=computed(()=>!!task.value&&['PENDING','RUNNING'].includes(task.value.status)),lockedResult=computed(()=>!!task.value&&['CONFIRMED','APPLIED','FINALIZED'].includes(task.value.status))
const resultVisible=computed(()=>!rangeDirty.value&&!!task.value&&['SUCCEEDED','CONFIRMED','APPLIED','FINALIZED'].includes(task.value.status))
const canGenerate=computed(()=>!busy.value&&!dirtyMetadata.value&&pairs.value.length>0&&pairs.value.length<=12&&correspondence.value&&scope.value.trim()&&conditions.value&&['PARTIAL','COMPARABLE'].includes(conditions.value.status))
let pollTimer:ReturnType<typeof setTimeout>|undefined,disposed=false,loadSerial=0,invalidation=Promise.resolve()
function setTask(t:ComparisonTask){task.value=t;changes.value=structuredClone(t.changes);index.value=Math.min(index.value,Math.max(0,changes.value.length-1))}
async function load(){const serial=++loadSerial;loading.value=true;error.value='';try{
  if(!Number.isSafeInteger(previousId)||!Number.isSafeInteger(currentId)||previousId===currentId)throw new Error('请从患者档案选择两次检查')
  const [a,b,c]=await Promise.all([archiveApi.detail(previousId),archiveApi.detail(currentId),archiveApi.compatibility(previousId,currentId)]);if(disposed||serial!==loadSerial)return
  previous.value=a;current.value=b;conditions.value=c
  const saved=(await archiveApi.tasks(currentId)).find(t=>t.previousOrderId===previousId)
  if(task.value){setTask(await archiveApi.task(task.value.id));if(busy.value)poll()}
  else if(saved){const live=await archiveApi.task(saved.id);setTask(live);pairs.value=live.input.pairs;scope.value=live.input.commonScope;correspondence.value=live.input.correspondenceConfirmed;rangeDirty.value=false;if(busy.value)poll()}
  invalidation=Promise.resolve()
}catch(e){error.value=(e as Error).message}finally{if(serial===loadSerial)loading.value=false}}
async function savedMetadata(side:'previous'|'current',value:ExamMetadata){const target=side==='previous'?previous:current;if(target.value)target.value.exam.metadata=value;try{conditions.value=await archiveApi.compatibility(previousId,currentId);if(task.value)setTask(await archiveApi.task(task.value.id))}catch(e){error.value=(e as Error).message}}
function sourceLabel(detail:ArchiveDetail,s:Selection){return `${detail.attachments.find(a=>a.id===s.attachmentId)?.originalName||s.attachmentId} 第${s.pages[0]}页`}
function rangeChanged(reset=true){if(reset)correspondence.value=false;rangeDirty.value=true;if(task.value&&!['STALE','FAILED','CANCELLED','FINALIZED'].includes(task.value.status)){const id=task.value.id,version=task.value.version;task.value={...task.value,status:'STALE',phase:'分析范围已修改'};invalidation=invalidation.then(async()=>{await archiveApi.cancel(id,version)}).catch(e=>{error.value=(e as Error).message;throw e});void invalidation.catch(()=>{})}}
function addPair(){if(!previousSelection.value||!currentSelection.value)return;if(pairs.value.length>=12){ElMessage.warning('最多12组、24张或页，请移除不需要的配对');return}
  const pair={previous:{...previousSelection.value,pages:[...previousSelection.value.pages]},current:{...currentSelection.value,pages:[...currentSelection.value.pages]}}
  if(pairs.value.some(p=>p.previous.attachmentId===pair.previous.attachmentId&&p.previous.pages[0]===pair.previous.pages[0]&&p.current.attachmentId===pair.current.attachmentId&&p.current.pages[0]===pair.current.pages[0])){ElMessage.info('这组图片已经加入');return}pairs.value.push(pair);rangeChanged()
}
function removePair(i:number){pairs.value.splice(i,1);rangeChanged()}
async function locatePair(pair:ComparisonPair){tab.value='image';await nextTick();await Promise.all([previousViewer.value?.locate(`${pair.previous.attachmentId}:${pair.previous.pages[0]}`),currentViewer.value?.locate(`${pair.current.attachmentId}:${pair.current.pages[0]}`)])}
async function evidence(c:ComparisonChange){tab.value='image';await nextTick();await Promise.all([previousViewer.value?.locate(c.previousRefs[0]||''),currentViewer.value?.locate(c.currentRefs[0]||'')]);document.querySelector('.comparison-grid')?.scrollIntoView({behavior:'smooth',block:'center'})}
function removeChange(){changes.value.splice(index.value,1);index.value=Math.max(0,Math.min(index.value,changes.value.length-1))}
async function action(fn:()=>Promise<void>){acting.value=true;error.value='';try{await fn()}catch(e){error.value=(e as Error).message}finally{acting.value=false}}
async function generate(){if(!canGenerate.value||!previous.value||!current.value)return;await action(async()=>{await invalidation;const before=previous.value!.exam.metadata,after=current.value!.exam.metadata;setTask(await archiveApi.start({previousOrderId:previousId,currentOrderId:currentId,pairs:pairs.value.map(p=>({previous:{...p.previous,view:before.view,organ:before.region},current:{...p.current,view:after.view,organ:after.region}})),correspondenceConfirmed:correspondence.value,commonScope:scope.value,previousRevision:before.revision,currentRevision:after.revision}));rangeDirty.value=false;poll()})}
function poll(){clearTimeout(pollTimer);pollTimer=setTimeout(async()=>{if(disposed||!task.value)return;try{const value=await archiveApi.task(task.value.id);if(disposed)return;setTask(value);if(busy.value)poll()}catch(e){if(!disposed)error.value=`任务状态查询失败：${(e as Error).message}。刷新资料可恢复任务。`}},2000)}
async function confirm(){if(!task.value)return;await action(async()=>{setTask(await archiveApi.confirm(task.value!.id,task.value!.version,changes.value));ElMessage.success('保留项已确认，尚未写入报告')})}
async function editResult(){if(!task.value)return;await action(async()=>setTask(await archiveApi.edit(task.value!.id,task.value!.version)))}
async function cancel(){if(!task.value)return;await action(async()=>{setTask(await archiveApi.cancel(task.value!.id,task.value!.version));clearTimeout(pollTimer)})}
async function apply(){if(!task.value||!fromRecord)return;await action(async()=>{const applied=await archiveApi.apply(task.value!.id,task.value!.version);await router.push({path:`/orders/${currentId}/result`,query:{comparisonTask:applied.taskId}})})}
function back(){void router.push(fromRecord?`/orders/${currentId}/result`:'/patient-archive')}
onMounted(load);onBeforeUnmount(()=>{disposed=true;loadSerial++;clearTimeout(pollTimer)})
</script>
