<template>
  <section class="lab-card lab-ai"><header class="lab-head"><h3>{{ task.kind==='ANALYSIS'?'报告识别':task.kind==='REPORT'?'AI 报告草稿':'AI 前后对比' }}</h3><span class="lab-chip">{{ task.phase }}</span></header>
    <div v-if="busy" class="lab-progress" role="status"><span class="lab-spinner"/><div><strong>正在处理，请稍候…</strong><p>{{ task.phase }} · 已等待 {{ elapsed }} 秒</p><small>可继续查阅资料，刷新后可恢复任务。</small></div></div>
    <p v-else-if="['FAILED','STALE','CANCELLED'].includes(task.status)" class="lab-error" role="alert">{{ task.error|| (task.status==='STALE'?'资料已变更，请重新生成':task.status==='CANCELLED'?'任务已取消，手工资料保留':'处理失败，未生成模拟结果') }}</p>
    <template v-else-if="task.result">
      <div v-if="task.kind==='ANALYSIS'" class="lab-ai-body"><p>提取到 {{ analysis.metrics.length }} 项候选指标，需导入指标表逐项核对。</p><p>报告患者：{{ analysis.patientLabel||'未读取' }}　采样文字：{{ analysis.sampleTimeText||'未读取' }}</p><p v-for="(w,i) in analysis.warnings" :key="i">· {{ w }}</p></div>
      <template v-else-if="task.kind==='REPORT'"><EvidenceGateBadge :summary="report.evidenceSummary" :claims="report.claims" :model-used="true" /><div class="lab-tabs"><button v-for="(label,i) in ['结果摘要','异常解读','建议与局限','引用依据']" :key="label" :class="{active:tab===i}" @click="tab=i">{{ label }}</button></div><div class="lab-ai-body"><p v-if="tab===0">{{ report.summary }}</p><p v-if="tab===1">{{ report.interpretation }}</p><template v-if="tab===2"><p>{{ report.recommendations||'无额外建议' }}</p><p>{{ report.limitations }}</p></template><div v-if="tab===3" class="lab-citations"><p>检索状态：{{ report.retrievalStatus }}{{ report.retrievalStatus==='NO_MATCH'?' · 无匹配知识依据':'' }}</p><div v-for="c in report.citations" :key="c.chunkId ?? c.evidenceId ?? c.title"><strong>{{ c.title }} · {{ c.version }}</strong><p>{{ c.source }}</p><p>{{ c.excerpt }}</p></div></div></div><div class="lab-pagination"><button :disabled="tab===0" @click="tab--">←</button><small>{{ tab+1 }} / 4</small><button :disabled="tab===3" @click="tab++">→</button></div></template>
      <div v-else class="lab-ai-body"><slot /></div>
    </template>
    <footer><small>仅供医生核对，不自动写入最终报告</small><div class="lab-actions"><button v-if="busy" :disabled="disabled" @click="emit('cancel')">取消任务</button><button v-if="task.kind==='ANALYSIS'&&task.status==='SUCCEEDED'" :disabled="disabled" @click="emit('import')">导入候选指标供核对</button><button v-if="task.kind!=='ANALYSIS'&&task.status==='SUCCEEDED'" :disabled="disabled" @click="emit('confirm')">确认保留内容</button><button v-if="['CONFIRMED','APPLIED'].includes(task.status)" :disabled="disabled" @click="emit('edit')">撤销确认</button><button v-if="['CONFIRMED','APPLIED'].includes(task.status)&&canApply" class="primary" :disabled="disabled" @click="emit('apply')">采用到本次报告</button></div></footer>
  </section>
</template>
<script setup lang="ts">
import {computed,ref,watch,onMounted,onBeforeUnmount} from 'vue'
import type {LabTask,Analysis,LabReport} from '@/types/lab'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'
const props=defineProps<{task:LabTask;disabled?:boolean;canApply?:boolean}>(),emit=defineEmits<{cancel:[];import:[];confirm:[];edit:[];apply:[]}>()
const tab=ref(0),now=ref(Date.now()),received=ref(Date.now()),busy=computed(()=>['PENDING','RUNNING'].includes(props.task.status)),elapsed=computed(()=>Math.max(0,Math.floor(props.task.elapsedSeconds===undefined?(now.value-new Date(props.task.createdAt).getTime())/1000:props.task.elapsedSeconds+(now.value-received.value)/1000))),analysis=computed(()=>props.task.result as Analysis),report=computed(()=>props.task.result as LabReport)
watch(()=>props.task,()=>{received.value=Date.now();now.value=Date.now()})
let timer:ReturnType<typeof setInterval>;onMounted(()=>{timer=setInterval(()=>now.value=Date.now(),1000)});onBeforeUnmount(()=>clearInterval(timer))
</script>
