<template><div v-if="chart?.labels.length" ref="host" class="ai-chart" role="img" :aria-label="label"/><div v-else class="ai-empty">所选范围暂无可展示数据</div></template>
<script setup lang="ts">
import { ref, watch, nextTick, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import type { Chart } from '@/api/intelligence'
const props=defineProps<{chart?: Chart; label: string; forecast?: {date: string; value: number}[]; bar?: boolean}>()
const host=ref<HTMLElement>(); let instance: echarts.ECharts | undefined; let observer: ResizeObserver | undefined; let disposed=false
async function render() { await nextTick(); if(disposed) return; if(!host.value || !props.chart?.labels.length) { observer?.disconnect(); instance?.dispose(); instance=undefined; return } if(instance?.getDom()!==host.value) { observer?.disconnect(); instance?.dispose(); instance=echarts.init(host.value); observer=new ResizeObserver(()=>instance?.resize()); observer.observe(host.value) }
  const labels=[...new Set([...props.chart.labels,...(props.forecast||[]).map(p=>p.date)])].sort((a,b)=>a.match(/^\d{4}-/) && b.match(/^\d{4}-/) ? a.localeCompare(b) : 0)
  instance!.setOption({ color:['#078760','#65a4e0','#dfa347','#c95963'], tooltip:{trigger:'axis'}, legend:{bottom:0}, grid:{left:48,right:20,top:24,bottom:64}, xAxis:{type:'category',data:labels}, yAxis:{type:'value',minInterval:1}, series:[...props.chart.series.map(s=>({name:s.name,type:props.bar?'bar':'line',smooth:false,data:labels.map(d=>{const i=props.chart!.labels.indexOf(d);return i<0?null:s.data[i]}), areaStyle:props.bar?undefined:{opacity:.06}})), ...(props.forecast?.length?[{name:'同星期均值预测',type:'line',lineStyle:{type:'dashed'},data:labels.map(d=>props.forecast!.find(p=>p.date===d)?.value??null)}]:[])] },true)
}
watch(()=>[props.chart,props.forecast,host.value],render,{deep:true,immediate:true})
onBeforeUnmount(()=>{disposed=true;observer?.disconnect();instance?.dispose()})
</script>
