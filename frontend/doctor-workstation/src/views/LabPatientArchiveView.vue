<template>
  <div class="lab-page lab-archive-page">
    <header class="lab-head"><div><h1>患者检验档案</h1></div><router-link to="/lab-workbench">检验工作台</router-link></header>
    <p v-if="error" class="lab-error" role="alert">{{ error }}</p>
    <div class="lab-split">
      <aside class="lab-archive-patients"><h3>患者列表</h3>
        <form class="lab-tools" @submit.prevent="patientPage=0;loadPatients()"><input v-model="keyword" placeholder="姓名 / 手机号 / 患者ID" aria-label="搜索检验患者"/><button>查询</button></form>
        <p v-if="patientsLoading" role="status">正在查询患者…</p>
        <button v-for="p in patients" :key="p.id" class="lab-patient" :class="{active:patient?.id===p.id}" @click="select(p)"><strong>{{ p.name }}</strong><small>{{ p.gender }} · {{ p.age??'—' }}岁 · ID {{ p.id }}</small><small>{{ p.count }} 份检验报告</small></button>
        <p v-if="!patientsLoading&&!patients.length">暂无匹配患者</p>
        <div class="lab-pagination"><button :disabled="patientPage===0" aria-label="上一页患者" @click="patientPage--;loadPatients()">←</button><small>{{ patientPage+1 }}</small><button :disabled="(patientPage+1)*20>=patientTotal" aria-label="下一页患者" @click="patientPage++;loadPatients()">→</button></div>
      </aside>
      <section v-if="patient" class="lab-archive-content">
        <header class="lab-archive-summary"><h2>{{ patient.name }} <small>患者 ID {{ patient.id }}</small></h2><p>{{ patient.gender }} · {{ patient.age??'—' }}岁 · {{ patient.phone }} · {{ patient.count }}份报告</p></header>
        <div class="lab-tools"><select v-model="profile" aria-label="检验类型" @change="filtersChanged"><option value="">全部检验</option><option v-for="(name,value) in labProfiles" :key="value" :value="value">{{ name }}</option></select><select v-model.number="days" aria-label="档案时间范围" @change="filtersChanged"><option v-for="d in [30,90,180,365,0]" :key="d" :value="d">{{ d?`近${d}天`:'全部时间' }}</option></select><label><input v-model="relatedOnly" type="checkbox" @change="filtersChanged"/>有同项目记录</label></div>
        <section v-if="current" class="lab-archive-trend">
          <header class="lab-head"><h3>{{ current.itemName }} · 指标趋势</h3><span class="lab-chip">{{ modeLabel(current) }}</span></header>
          <label class="lab-tools">趋势指标<select v-model="code" aria-label="趋势指标" :disabled="catalogLoading" @change="loadTrend"><option value="">选择指标</option><option v-for="i in trendMetrics" :key="i.value" :value="i.value">{{ i.name }}</option></select></label>
          <p v-if="catalogLoading||trendLoading" role="status">正在加载趋势资料…</p>
          <p v-if="trendError" class="lab-error" role="alert">{{ trendError }} <button @click="loadTrend">重试趋势</button></p>
          <LabTrendChart v-if="code&&!trendLoading&&!trendError" :points="points" @open="open"/>
        </section>
        <p v-if="loading" role="status">正在加载检验档案…</p>
        <p v-else-if="!rows.length" class="lab-empty">此范围内暂无检验记录，可扩大时间范围。</p>
        <div class="lab-archive-timeline">
          <article v-for="r in rows" :key="r.resultId" class="lab-card lab-history" :class="{chosen:current?.resultId===r.resultId||previous?.resultId===r.resultId}">
            <header class="lab-head"><h3>{{ r.itemName }}</h3><span class="lab-chip">{{ modeLabel(r) }}</span></header>
            <small>{{ date(r.data?.sampling.collectedAt||r.recordDate) }} · {{ r.data?.sampling.collectedAt?'采样时间':'记录时间，采样待核对' }} · {{ r.orderNo }}</small>
            <p>{{ r.summary||'无摘要' }}</p><details><summary>最终报告</summary><pre>{{ r.interpretation }}</pre></details>
            <div class="lab-actions"><button v-if="r.orderId" @click="open(r.orderId)">报告 / 指标 / 附件</button><button :disabled="r.comparisonMode==='NONE'||current?.resultId===r.resultId" @click="previous=r">{{ previous?.resultId===r.resultId?'已选前次':'设为前次' }}</button><button :disabled="r.comparisonMode==='NONE'" @click="setCurrent(r)">{{ current?.resultId===r.resultId?'已选本次':'设为本次' }}</button></div>
          </article>
        </div>
        <div class="lab-pagination"><button :disabled="page===0||loading" @click="page--;loadRows()">上一页</button><small>{{ page+1 }} / {{ Math.max(1,Math.ceil(total/20)) }} · {{ total }} 份</small><button :disabled="(page+1)*20>=total||loading" @click="page++;loadRows()">下一页</button></div>
        <div class="lab-submit lab-archive-pair"><div><small>前次基线</small><strong>{{ previous?`${date(previous.data?.sampling.collectedAt)} · ${previous.itemName}`:'未选择' }}</strong></div><span>→</span><div><small>本次检验</small><strong>{{ current?`${date(current.data?.sampling.collectedAt)} · ${current.itemName}`:'未选择' }}</strong></div><button @click="clearPair">清空</button><button class="primary" :disabled="!valid" @click="compare">进入前后对比</button><small v-if="previous&&current&&!valid" class="lab-pair-reason">{{ pairReason }}</small></div>
      </section>
      <section v-else class="lab-empty">选择患者，查看原始检验报告与历史指标。</section>
    </div>
  </div>
</template>
<script setup lang="ts">
import {ref,computed,onMounted,onBeforeUnmount} from 'vue'
import {useRouter} from 'vue-router'
import {labApi} from '@/api/lab'
import type {LabPatient,ArchiveRow,Indicator,TrendPoint} from '@/types/lab'
import {labProfiles,date} from '@/types/lab'
import LabTrendChart from '@/components/lab/LabTrendChart.vue'
import '@/assets/styles/lab.css'
const router=useRouter(),keyword=ref(''),patients=ref<LabPatient[]>([]),patient=ref<LabPatient>(),patientPage=ref(0),patientTotal=ref(0),profile=ref(''),days=ref(90),relatedOnly=ref(false),page=ref(0),total=ref(0),rows=ref<ArchiveRow[]>([]),current=ref<ArchiveRow>(),previous=ref<ArchiveRow>(),catalog=ref<Indicator[]>([]),code=ref(''),points=ref<TrendPoint[]>([]),loading=ref(false),patientsLoading=ref(false),catalogLoading=ref(false),trendLoading=ref(false),error=ref(''),trendError=ref('')
let patientSerial=0,rowSerial=0,trendSerial=0,catalogSerial=0,relatedSerial=0
function modeLabel(r:ArchiveRow){return {STANDARD:'标准指标可比较',MANUAL:'人工指标可比较',NONE:'资料不足，暂不可比较'}[r.comparisonMode]}
const pairReason=computed(()=>{const a=previous.value,b=current.value;if(!a||!b)return '请选择前次和本次';if(!a.orderId||!b.orderId||a.comparisonMode==='NONE'||b.comparisonMode==='NONE')return '资料不足，暂不可比较';if(a.resultId===b.resultId)return '请选择两次不同检验';if(!a.itemId||a.itemId!==b.itemId)return '需选择同一检验项目';const x=a.data?.sampling.collectedAt,y=b.data?.sampling.collectedAt;if(!x||!y||x>=y)return '需核对采样时间及前后顺序';if(!a.data?.sampling.patientVerified||!b.data?.sampling.patientVerified)return '患者身份尚未核对';return ''})
const valid=computed(()=>!pairReason.value)
const trendMetrics=computed(()=>current.value?.comparisonMode==='STANDARD'?catalog.value.map(i=>({value:i.code,name:i.name})):[...new Map((current.value?.data?.metrics||[]).filter(m=>!m.code&&m.name.trim()).map(m=>[m.name.trim().toLowerCase(),{value:m.name.trim(),name:m.name.trim()}])).values()])
async function loadPatients(){const n=++patientSerial;patientsLoading.value=true;error.value='';try{const r=await labApi.patients(keyword.value,patientPage.value);if(n===patientSerial){patients.value=r.items;patientTotal.value=r.total}}catch(e){if(n===patientSerial)error.value=(e as Error).message}finally{if(n===patientSerial)patientsLoading.value=false}}
function resetTrend(){catalogSerial++;trendSerial++;catalog.value=[];code.value='';points.value=[];trendError.value='';trendLoading.value=false;catalogLoading.value=false}
function clearPair(){relatedSerial++;previous.value=undefined;current.value=undefined;resetTrend()}
function select(p:LabPatient){patient.value=p;page.value=0;rows.value=[];total.value=0;clearPair();void loadRows()}
function filtersChanged(){page.value=0;clearPair();rows.value=[];void loadRows()}
async function loadRows(){if(!patient.value)return;const n=++rowSerial;loading.value=true;error.value='';try{const r=await labApi.archive(patient.value.id,profile.value,days.value,relatedOnly.value,page.value);if(n!==rowSerial)return;rows.value=r.items;total.value=r.total;if(!current.value){const latest=r.items.find(x=>x.comparisonMode!=='NONE');if(latest)setCurrent(latest)}}catch(e){if(n===rowSerial)error.value=(e as Error).message}finally{if(n===rowSerial)loading.value=false}}
function setCurrent(r:ArchiveRow){current.value=r;if(previous.value?.resultId===r.resultId)previous.value=undefined;resetTrend();void loadCatalog();void loadRelated()}
async function loadRelated(){const n=++relatedSerial;if(!current.value?.orderId)return;try{const related=await labApi.related(current.value.orderId,days.value);if(n!==relatedSerial)return;if(previous.value?.itemId!==current.value.itemId)previous.value=undefined;if(!previous.value)previous.value=related.map(c=>c.exam).find(r=>r.comparisonMode!=='NONE'&&r.data?.sampling.collectedAt&&current.value?.data?.sampling.collectedAt&&r.data.sampling.collectedAt<current.value.data.sampling.collectedAt)}catch(e){if(n===relatedSerial)error.value=(e as Error).message}}
async function loadCatalog(){const n=++catalogSerial;const chosen=current.value;if(!chosen?.profile||chosen.comparisonMode!=='STANDARD'){if(trendMetrics.value[0]){code.value=trendMetrics.value[0].value;void loadTrend()}return}catalogLoading.value=true;try{const r=await labApi.catalog(chosen.profile);if(n!==catalogSerial)return;catalog.value=r;code.value=r[0]?.code||'';void loadTrend()}catch(e){if(n===catalogSerial)trendError.value=(e as Error).message}finally{if(n===catalogSerial)catalogLoading.value=false}}
async function loadTrend(){const n=++trendSerial;points.value=[];trendError.value='';const chosen=current.value;if(!patient.value||!chosen||!code.value)return;trendLoading.value=true;try{const r=chosen.comparisonMode==='STANDARD'?await labApi.trend(patient.value.id,chosen.profile,code.value,days.value):await labApi.manualTrend(patient.value.id,chosen.itemName,code.value,days.value);if(n===trendSerial)points.value=r}catch(e){if(n===trendSerial)trendError.value=(e as Error).message}finally{if(n===trendSerial)trendLoading.value=false}}
function open(id:number){void router.push(`/lab-orders/${id}/result`)}
function compare(){if(valid.value)void router.push({path:'/lab-comparison',query:{previous:previous.value!.orderId,current:current.value!.orderId}})}
onMounted(loadPatients);onBeforeUnmount(()=>{patientSerial++;rowSerial++;trendSerial++;catalogSerial++;relatedSerial++})
</script>
<style scoped>
.lab-archive-patients{border-right:1px solid var(--border,#dbe6df);padding-right:18px}.lab-archive-patients input{width:100%;min-width:0}.lab-archive-summary{border-bottom:1px solid var(--border,#dbe6df);padding:0 0 12px}.lab-archive-trend{margin:18px 0;border-bottom:1px solid var(--border,#dbe6df);padding-bottom:18px}.lab-archive-trend :deep(.lab-card){border:0;padding:0;border-radius:0}.lab-archive-timeline{border-left:1px solid #cbdcd3;padding-left:16px}.lab-history{border-radius:8px}.lab-history.chosen{border-color:#087b58}.lab-history .lab-head{margin-bottom:8px}.lab-history .lab-actions{margin-top:12px}.lab-archive-pair>div{flex:1;min-width:160px}.lab-archive-pair small,.lab-archive-pair strong{display:block;overflow-wrap:anywhere}.lab-pair-reason{width:100%}.lab-archive-content{min-width:0}@media(max-width:760px){.lab-archive-patients{border-right:0;border-bottom:1px solid var(--border,#dbe6df);padding:0 0 16px}.lab-archive-pair>span{display:none}.lab-archive-pair>div{min-width:100%}.lab-archive-timeline{padding-left:10px}}
</style>
