<template><div class="ai-page"><div class="ai-page-header"><div><span class="ai-eyebrow">AI · 管理成效</span><h2>AI 成效看板</h2><p>以可追踪的建议采纳和任务完成情况衡量管理闭环。</p></div><el-button :loading="loading" @click="load">刷新</el-button></div><el-alert v-if="error" :title="error" type="error" :closable="false"/><div class="ai-metrics"><div v-for="m in metrics" :key="m.label" class="ai-metric"><span>{{ m.label }}</span><strong>{{ formatMetric(data?.[m.key],m.suffix) }}</strong></div></div><section class="card"><h3>建议到完成</h3><div class="ai-flow"><div v-for="m in flow" :key="m.key"><strong>{{ formatMetric(data?.[m.key]) }}</strong><span>{{ m.label }}</span></div></div><p class="ai-muted">{{ data?.note }}</p><router-link class="btn btn-outline" to="/ai/tasks">查看任务处理证据 →</router-link></section><section class="card"><h3>尚未度量的成效</h3><p class="ai-muted">节省工时、成本变化、临床风险下降需要独立的基线和结果数据，目前未采集。以上建议包括业务规则发现，不能直接归因于模型效果。</p></section></div></template>
<script setup lang="ts">
import { ref,onMounted } from 'vue'
import { intelligence,formatMetric } from '@/api/intelligence'
const data=ref<Record<string,number|string|null>>(),loading=ref(false),error=ref('')
const metrics=[{label:'建议总数',key:'suggestions',suffix:''},{label:'建议采纳率',key:'adoptionRate',suffix:'%'},{label:'管理任务',key:'tasks',suffix:''},{label:'任务完成率',key:'completionRate',suffix:'%'}]
const flow=[{key:'suggestions',label:'发现建议'},{key:'accepted',label:'采纳转任务'},{key:'completed',label:'验收完成'}]
async function load(){loading.value=true;error.value='';data.value=undefined;try{data.value=await intelligence('/outcomes')}catch(e){error.value=(e as Error).message}finally{loading.value=false}}
onMounted(load)
</script>
