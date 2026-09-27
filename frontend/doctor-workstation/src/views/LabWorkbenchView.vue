<template>
  <div class="lab-page"><header class="lab-head"><div><small>LABORATORY WORKSPACE</small><h1>检验工作台</h1><p>开始检验、核对指标、审核报告，一处完成。</p></div><router-link to="/lab-patient-archive">患者检验档案 →</router-link></header>
    <form class="lab-tools" @submit.prevent="page=0;load()"><input v-model="keyword" placeholder="患者 / 项目 / 订单号" aria-label="搜索检验" /><button>查询</button><button type="button" @click="load">刷新</button></form>
    <div class="lab-tabs"><button v-for="(label,key) in labels" :key="key" :class="{active:status===key}" @click="status=key;page=0;load()">{{ label }} {{ counts[key]||0 }}</button></div>
    <p v-if="error" class="lab-error" role="alert">{{ error }}</p><p v-if="loading" role="status">正在加载检验订单…</p>
    <div class="lab-card lab-table-wrap"><table class="lab-table"><thead><tr><th>患者</th><th>检验项目 / 标本</th><th>临床诊断</th><th>申请时间</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="o in orders" :key="o.orderId"><td>{{ o.patientName }}<small>{{ o.orderNo }}</small></td><td>{{ o.itemName }}<small>{{ o.sampleType||'未注明' }}</small></td><td>{{ o.clinicalDiagnosis||'—' }}</td><td>{{ date(o.createdAt) }}</td><td>{{ labels[o.status]||o.status }}</td><td><button v-if="o.status==='PENDING'" class="primary" :disabled="starting===o.orderId" @click="start(o.orderId)">{{ starting===o.orderId?'启动中…':'开始检验' }}</button><button v-else @click="open(o.orderId)">{{ o.status==='COMPLETED'?'查看报告':'继续录入' }}</button></td></tr></tbody></table><p v-if="!loading&&!orders.length" class="lab-empty">此范围内暂无检验订单</p></div>
    <div class="lab-pagination"><button :disabled="page===0" @click="page--;load()">上一页</button><span>{{ page+1 }} / {{ Math.max(1,Math.ceil(total/20)) }} · {{ total }} 项</span><button :disabled="(page+1)*20>=total" @click="page++;load()">下一页</button></div>
  </div>
</template>
<script setup lang="ts">
import {ref,onMounted,onBeforeUnmount} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {labApi} from '@/api/lab'
import type {LabDoctorOrderDetail} from '@/types'
import {date} from '@/types/lab'
import '@/assets/styles/lab.css'
const router=useRouter(),route=useRoute(),labels:Record<string,string>={PENDING:'待检验',PROCESSING:'检验中',COMPLETED:'已完成',ALL:'全部'}
const status=ref(labels[String(route.query.status)]?String(route.query.status):'PENDING'),keyword=ref(''),page=ref(0),total=ref(0),orders=ref<LabDoctorOrderDetail[]>([]),counts=ref<Record<string,number>>({}),error=ref(''),loading=ref(false),starting=ref<number>()
let serial=0
async function load(){const n=++serial;loading.value=true;error.value='';try{const r=await labApi.workbench(status.value,keyword.value,page.value);if(n!==serial)return;orders.value=r.orders.items;total.value=r.orders.total;counts.value=r.counts;void router.replace({path:'/lab-workbench',query:{status:status.value}})}catch(e){if(n===serial)error.value=(e as Error).message}finally{if(n===serial)loading.value=false}}
function open(id:number){void router.push(`/lab-orders/${id}/result`)}
async function start(id:number){starting.value=id;try{await labApi.startOrder(id);open(id)}catch(e){error.value=(e as Error).message}finally{starting.value=undefined}}
onMounted(load);onBeforeUnmount(()=>serial++)
</script>
