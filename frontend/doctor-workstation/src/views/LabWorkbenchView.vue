<template>
  <div class="lab-page"><header class="lab-head"><div><small>LABORATORY WORKSPACE</small><h1>检验工作台</h1><p>开始检验、核对指标、审核报告，一处完成。</p></div><router-link to="/lab-patient-archive">患者检验档案 →</router-link></header>
    <form class="lab-tools" @submit.prevent="page=0;load()"><input v-model="keyword" placeholder="患者 / 项目 / 订单号" aria-label="搜索检验" /><button>查询</button><button type="button" @click="load">刷新</button></form>
    <div class="lab-tabs"><button v-for="(label,key) in labels" :key="key" :class="{active:status===key}" @click="status=key;page=0;load()">{{ label }} {{ counts[key]||0 }}</button></div>
    <p v-if="error" class="lab-error" role="alert">{{ error }}</p><p v-if="loading" role="status">正在加载检验订单…</p>
    <div class="lab-card lab-orders">
      <div class="lab-table-wrap lab-orders-table"><table class="lab-table"><thead><tr><th>患者</th><th>检验项目 / 标本</th><th>临床诊断</th><th>申请时间</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="o in orders" :key="o.orderId"><td>{{ o.patientName }}<small>{{ o.orderNo }}</small></td><td>{{ o.itemName }}<small>{{ o.sampleType||'未注明' }}</small></td><td>{{ o.clinicalDiagnosis||'—' }}</td><td>{{ date(o.createdAt) }}</td><td>{{ labels[o.status]||o.status }}</td><td><button v-if="o.status==='PENDING'" class="primary" @click="open(o.orderId)">选择设备并开始</button><button v-else @click="open(o.orderId)">{{ o.status==='COMPLETED'?'查看报告':'继续录入' }}</button></td></tr></tbody></table></div>
      <div class="lab-order-cards" aria-label="检验订单列表">
        <article v-for="o in orders" :key="`mobile-${o.orderId}`" class="lab-order-card">
          <header class="lab-order-card__head"><div><strong>{{ o.patientName || '未命名患者' }}</strong><small>{{ o.orderNo }}</small></div><span class="lab-order-status" :class="`is-${o.status.toLowerCase()}`">{{ labels[o.status]||o.status }}</span></header>
          <dl class="lab-order-card__details">
            <div><dt>检验项目</dt><dd>{{ o.itemName || '未注明' }}</dd></div>
            <div><dt>标本</dt><dd>{{ o.sampleType || '未注明' }}</dd></div>
            <div><dt>临床诊断</dt><dd>{{ o.clinicalDiagnosis || '—' }}</dd></div>
            <div><dt>申请时间</dt><dd>{{ date(o.createdAt) }}</dd></div>
          </dl>
          <footer><button v-if="o.status==='PENDING'" class="primary" @click="open(o.orderId)">选择设备并开始</button><button v-else @click="open(o.orderId)">{{ o.status==='COMPLETED'?'查看报告':'继续录入' }}</button></footer>
        </article>
      </div>
      <p v-if="!loading&&!orders.length" class="lab-empty">此范围内暂无检验订单</p>
    </div>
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
const status=ref(labels[String(route.query.status)]?String(route.query.status):'PENDING'),keyword=ref(''),page=ref(0),total=ref(0),orders=ref<LabDoctorOrderDetail[]>([]),counts=ref<Record<string,number>>({}),error=ref(''),loading=ref(false)
let serial=0
async function load(){const n=++serial;loading.value=true;error.value='';try{const r=await labApi.workbench(status.value,keyword.value,page.value);if(n!==serial)return;orders.value=r.orders.items;total.value=r.orders.total;counts.value=r.counts;void router.replace({path:'/lab-workbench',query:{status:status.value}})}catch(e){if(n===serial)error.value=(e as Error).message}finally{if(n===serial)loading.value=false}}
function open(id:number){void router.push(`/lab-orders/${id}/result`)}
onMounted(load);onBeforeUnmount(()=>serial++)
</script>

<style scoped>
.lab-order-cards { display: none; }

@media (max-width: 760px) {
  .lab-page { font-size: 13px; }
  .lab-page h1 { margin-top: 4px; }
  .lab-head { align-items: flex-start; gap: 8px; margin-bottom: 14px; }
  .lab-head > a { flex: 0 0 auto; padding-top: 4px; font-size: 12px; }
  .lab-tools { display: grid; grid-template-columns: minmax(0, 1fr) auto auto; gap: 7px; width: 100%; }
  .lab-tools input { width: 100%; min-width: 0; }
  .lab-tools button { padding-inline: 11px; white-space: nowrap; }
  .lab-tabs { flex-wrap: nowrap; overflow-x: auto; padding: 2px 2px 5px; margin: 11px -2px 12px; scrollbar-width: thin; }
  .lab-tabs button { flex: 0 0 auto; white-space: nowrap; padding: 8px 12px; }
  .lab-card.lab-orders { padding: 0; overflow: visible; }
  .lab-orders-table { display: none; }
  .lab-order-cards { display: grid; gap: 9px; padding: 9px; }
  .lab-order-card { padding: 12px; border: 1px solid var(--border, #dbe6df); border-radius: 10px; background: var(--surface, #fff); }
  .lab-order-card__head { display: flex; align-items: flex-start; justify-content: space-between; gap: 9px; }
  .lab-order-card__head strong, .lab-order-card__head small { display: block; }
  .lab-order-card__head strong { font-size: 14px; }
  .lab-order-card__head small { margin-top: 3px; color: var(--muted, #718579); font: 10px/1.3 var(--font-mono, monospace); overflow-wrap: anywhere; }
  .lab-order-status { flex: 0 0 auto; padding: 4px 7px; border-radius: 999px; font-size: 10px; line-height: 1; white-space: nowrap; }
  .lab-order-status.is-pending { background: var(--info-soft, #eaf4f7); color: var(--info, #3e8191); }
  .lab-order-status.is-processing { background: var(--warning-soft, #fff4e5); color: var(--warning, #9a681d); }
  .lab-order-status.is-completed { background: var(--success-soft, #e8f5ec); color: var(--success, #21764c); }
  .lab-order-card__details { display: grid; grid-template-columns: 1fr 1fr; gap: 9px 12px; margin: 12px 0; }
  .lab-order-card__details div { min-width: 0; }
  .lab-order-card__details dt { color: var(--muted, #718579); font-size: 10px; }
  .lab-order-card__details dd { margin-top: 2px; color: var(--fg, #203d31); font-size: 12px; line-height: 1.4; overflow-wrap: anywhere; }
  .lab-order-card footer { display: flex; justify-content: flex-end; padding-top: 9px; border-top: 1px solid var(--border, #dbe6df); }
  .lab-order-card footer button { min-height: 34px; }
  .lab-pagination { gap: 8px; margin: 13px 0 3px; }
  .lab-pagination span { font-size: 11px; white-space: nowrap; }
}

@media (max-width: 390px) {
  .lab-tools { grid-template-columns: 1fr 1fr; }
  .lab-tools input { grid-column: 1 / -1; }
  .lab-tools button { width: 100%; }
  .lab-order-card__details { grid-template-columns: 1fr; gap: 7px; }
}
</style>
