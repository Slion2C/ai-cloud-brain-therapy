<template>
  <section class="lab-import-panel" aria-label="结构化检验数据导入">
    <header class="lab-head"><h3>{{ readonly?'导入来源记录':'导入检验数据' }}</h3><button @click="emit('close')">收起</button></header>
    <template v-if="!readonly">
      <p class="lab-muted">使用标准模板导入已审核报告；支持 .xlsx / UTF-8 .csv，最大10MB、200项。尚未连接医院 LIS。</p>
      <div class="lab-tools"><button :disabled="busy" @click="download('xlsx')">下载 Excel 模板</button><button :disabled="busy" @click="download('csv')">下载 CSV 模板</button></div>
      <p class="lab-muted">模板关联信息：patientId = {{ patientId }}，orderNo = {{ orderNo }}，profile = {{ profile }}。每行填写同一份报告与标本信息，reviewStatus 必须为 REVIEWED。</p>
      <details><summary>填写说明</summary><p class="lab-muted">reportVersion 使用正整数；collectedAt、reviewedAt 使用北京时间 YYYY-MM-DD HH:mm:ss。reviewedAt、specimenId、sourceSystem、reportId 必填。采样时间未知留空；不填写虚构时间。timing 使用 UNKNOWN、FASTING、RANDOM、POSTPRANDIAL_2H 或 OGTT_0H/1H/2H。结果与单位保持原文，删除未检测的指标行，Excel 单元格按文本填写，不使用公式。</p></details>
      <label class="lab-import-file">选择导入文件<input type="file" accept=".xlsx,.csv" :disabled="busy||disabled" @change="preview"/></label>
    </template>
    <p v-if="busy" role="status"><span class="lab-spinner lab-spinner-sm"/> 正在处理导入数据…</p>
    <p v-if="error" class="lab-error" role="alert">{{ error }}</p><p v-if="message" class="lab-notice" role="status">{{ message }}</p>
    <div v-if="history.length" class="lab-tools"><select :value="batch?.id||''" aria-label="导入记录" @change="selectBatch(Number(($event.target as HTMLSelectElement).value))"><option value="" disabled>选择待处理或已导入记录</option><option v-for="b in history" :key="b.id" :value="b.id">#{{ b.id }} · {{ b.filename }} · {{ statusLabel(b.status) }}</option></select></div>
    <template v-if="batch">
      <h4>{{ batch.filename }} · {{ statusLabel(batch.status) }}</h4>
      <div class="lab-import-meta"><span>来源 {{ batch.parsed.metadata.sourceSystem||'未提供' }}</span><span>报告 {{ batch.parsed.metadata.reportId||'未提供' }} / v{{ batch.parsed.metadata.reportVersion }}</span><span>标本 {{ batch.parsed.metadata.specimenId||'未提供' }} · {{ batch.parsed.metadata.sampleType }}</span><span>采样 {{ date(batch.parsed.metadata.collectedAt) }}</span><span>审核 {{ batch.parsed.metadata.reviewStatus }} · {{ date(batch.parsed.metadata.reviewedAt) }}</span></div>
      <ul v-if="batch.parsed.issues.length" class="lab-import-issues"><li v-for="(issue,i) in batch.parsed.issues" :key="i" :class="{invalid:issue.severity==='ERROR'}">{{ issue.row?'第'+issue.row+'行 · ':'' }}{{ issue.field }}：{{ issue.message }}</li></ul>
      <div class="lab-table-wrap"><table class="lab-table"><thead><tr><th>原始指标</th><th>原始结果 / 单位</th><th>范围 / 标记</th><th>标准映射</th><th>校验提示</th></tr></thead><tbody><tr v-for="row in batch.parsed.rows" :key="row.row"><td>第 {{ row.row }} 行 · {{ row.values.name }}<small>{{ row.values.sourceCode }} · {{ row.values.valueType }}</small></td><td>{{ row.values.rawValue||'缺失' }}<small>{{ row.values.unit||'未提供单位' }}</small></td><td>{{ row.values.referenceText||'未提供' }}<small>{{ row.values.reportedFlag }}</small></td><td><select v-model="mappings[row.row]" :disabled="readonly||batch.status==='IMPORTED'||busy" :aria-label="`第${row.row}行标准映射`"><option value="__UNSET__" disabled>请选择映射</option><option value="">自定义，不参与趋势</option><option v-for="i in catalog.filter(i=>i.valueType===row.values.valueType)" :key="i.code" :value="i.code">{{ i.name }} · {{ i.code }}</option></select></td><td><p v-for="(issue,i) in row.issues" :key="i" :class="{invalid:issue.severity==='ERROR'}">{{ issue.message }}</p></td></tr></tbody></table></div>
      <template v-if="!readonly&&batch.status!=='IMPORTED'">
        <details v-if="existingMetrics.length"><summary>将替换当前 {{ existingMetrics.length }} 项指标，点击核对原值</summary><ul><li v-for="m in existingMetrics" :key="m.id">{{ m.name }}：{{ m.rawValue }} {{ m.unit }}</li></ul></details>
        <label v-if="existingMetrics.length" class="lab-check"><input v-model="replaceConfirmed" type="checkbox"/>已查看原指标，确认替换指标及采样信息，保留医生报告文字</label>
        <button class="primary" :disabled="busy||disabled||blocked||unmapped||!!existingMetrics.length&&!replaceConfirmed" @click="confirm">确认导入，进入指标核对</button>
        <p class="lab-muted">来源已审核不等于本次数据已确认；导入后需逐项核对，原 AI 草稿将失效。</p>
      </template>
      <details><summary>来源审计记录</summary><pre>{{ JSON.stringify(batch.audit,null,2) }}</pre></details>
    </template>
  </section>
</template>
<script setup lang="ts">
import {ref,computed,onMounted,watch} from 'vue'
import {labApi} from '@/api/lab'
import {date,type LabImport,type Indicator,type Metric,type ImportApplied} from '@/types/lab'
const props=defineProps<{orderId:number;patientId?:number;orderNo:string;profile:string;version:number;catalog:Indicator[];existingMetrics:Metric[];readonly?:boolean;disabled?:boolean;sourceId?:number;beforeImport:()=>Promise<number>}>()
const emit=defineEmits<{close:[];imported:[ImportApplied];settled:[]}>()
const batch=ref<LabImport>(),history=ref<LabImport[]>([]),mappings=ref<Record<number,string>>({}),replaceConfirmed=ref(false),busy=ref(false),error=ref(''),message=ref('')
const blocked=computed(()=>!!batch.value&&[...batch.value.parsed.issues,...batch.value.parsed.rows.flatMap(r=>r.issues)].some(i=>i.severity==='ERROR'))
const unmapped=computed(()=>!!batch.value&&batch.value.parsed.rows.some(r=>mappings.value[r.row]===undefined||mappings.value[r.row]==='__UNSET__'))
const statusLabel=(status:string)=>({PREVIEW:'待确认',INVALID:'校验不通过',IMPORTED:'已导入'}[status]||status)
async function action(fn:()=>Promise<void>){if(busy.value)return;busy.value=true;error.value='';message.value='';try{await fn()}catch(e){error.value=(e as Error).message}finally{busy.value=false}}
function setBatch(b:LabImport){batch.value=b;replaceConfirmed.value=false;mappings.value=Object.fromEntries(b.parsed.rows.map(r=>[r.row,r.suggestedCode&&props.catalog.some(i=>i.code===r.suggestedCode&&i.valueType===r.values.valueType)?r.suggestedCode:'__UNSET__']));if(b.status==='IMPORTED'){const audit=b.audit.find(x=>(x as {action?:string}).action==='IMPORT') as {mappings?:{row:number;code:string}[]}|undefined;for(const m of audit?.mappings||[])mappings.value[m.row]=m.code}}
async function refresh(){history.value=await labApi.imports(props.orderId)}
async function selectBatch(id:number){await action(async()=>setBatch(await labApi.importDetail(props.orderId,id)))}
async function download(format:'xlsx'|'csv'){await action(async()=>{const blob=await labApi.template(props.profile,format),url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=`lab-${props.profile}.${format}`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)})}
async function preview(event:Event){const input=event.target as HTMLInputElement,file=input.files?.[0];input.value='';if(!file)return;await action(async()=>{if(!/\.(xlsx|csv)$/i.test(file.name)||!file.size||file.size>10*1024*1024)throw new Error('请选择10MB以内的.xlsx或UTF-8 .csv文件');setBatch(await labApi.previewImport(props.orderId,file));await refresh()})}
async function confirm(){try{await action(async()=>{const version=await props.beforeImport();const result=await labApi.confirmImport(props.orderId,batch.value!.id,version,replaceConfirmed.value,batch.value!.parsed.rows.map(r=>({row:r.row,code:mappings.value[r.row]!})));emit('imported',result);setBatch(await labApi.importDetail(props.orderId,result.importId));await refresh();message.value=result.duplicate?'该版本已导入，未重复追加或覆盖当前草稿':'已导入，请返回指标表逐项核对'})}finally{emit('settled')}}
onMounted(()=>void action(async()=>{await refresh();if(props.sourceId)setBatch(await labApi.importDetail(props.orderId,props.sourceId));else if(history.value[0])setBatch(history.value[0])}))
watch(()=>props.sourceId,id=>{if(id)void selectBatch(id)})
</script>
<style scoped>
.lab-import-panel{border:1px solid var(--border);border-radius:8px;padding:14px;margin:12px 0;background:var(--bg)}.lab-head{margin-bottom:8px}.lab-head h3{margin:0}.lab-import-file{display:flex;flex-direction:column;gap:6px;margin:14px 0}.lab-import-file input{max-width:100%}.lab-import-meta{display:flex;gap:8px 16px;flex-wrap:wrap;color:var(--muted);font-size:12px}.lab-import-issues{max-height:180px;overflow:auto;padding-left:20px;font-size:12px}.invalid{color:var(--danger)}.lab-table{min-width:740px}.lab-table p{font-size:12px;margin:0}.lab-table-wrap{max-height:340px;margin:12px 0}.lab-check{margin:12px 0}pre{font-size:11px;max-height:220px;overflow:auto}.lab-tools select{max-width:100%}details{margin:10px 0}
</style>
