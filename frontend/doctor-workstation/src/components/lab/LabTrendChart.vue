<template>
  <section class="lab-card"><h3>同指标历史趋势</h3><p class="lab-muted">仅连接同标本、单位、采样条件和检测方法的精确数值；不同组独立显示。</p>
    <div v-for="(group,i) in groups" :key="group.key" class="trend-group"><small>{{ group.label }}</small><svg viewBox="0 0 720 220" role="img" :aria-label="group.label+'趋势图'"><line x1="50" y1="185" x2="690" y2="185" stroke="#c4d8cd"/><polyline :points="group.coords.map(p=>`${p.x},${p.y}`).join(' ')" fill="none" :stroke="colors[i%colors.length]" stroke-width="2"/><g v-for="p in group.coords" :key="p.point.orderId"><circle :cx="p.x" :cy="p.y" r="5" :fill="colors[i%colors.length]" tabindex="0"><title>{{ date(p.point.collectedAt) }} · {{ p.point.metric.rawValue }} {{ p.point.metric.unit }} · 参考范围 {{ p.point.metric.referenceText||'未提供' }} · {{ p.point.orderNo }}</title></circle><text :x="p.x" :y="p.y-12" text-anchor="middle" font-size="12">{{ p.point.metric.rawValue }}</text><text :x="p.x" y="208" text-anchor="middle" font-size="10">{{ p.point.collectedAt.slice(5,10) }}</text></g></svg></div>
    <div class="lab-table-wrap"><table class="lab-table"><thead><tr><th>采样时间</th><th>原值</th><th>本次参考范围</th><th>可比性 / 来源</th></tr></thead><tbody><tr v-for="p in points" :key="p.orderId+':'+p.metric.id"><td>{{ date(p.collectedAt) }}</td><td>{{ p.metric.rawValue }} {{ p.metric.unit }}</td><td>{{ p.metric.referenceText||'未提供' }}</td><td>{{ p.limitation }}<button @click="emit('open',p.orderId)">{{ p.orderNo }} →</button></td></tr></tbody></table></div><p v-if="!points.length" class="lab-empty">暂无已核对采样时间的同指标历史记录</p>
  </section>
</template>
<script setup lang="ts">
import {computed} from 'vue'
import type {TrendPoint} from '@/types/lab'
import {date} from '@/types/lab'
const props=defineProps<{points:TrendPoint[]}>(),emit=defineEmits<{open:[number]}>(),colors=['#087b58','#3d74b3','#ac7941','#8056a5']
const groups=computed(()=>{
  const grouped=new Map<string,TrendPoint[]>();for(const p of props.points)if(p.plottable){const list=grouped.get(p.group)||[];list.push(p);grouped.set(p.group,list)}
  return [...grouped.entries()].map(([key,list])=>{const vals=list.map(p=>Number(p.metric.rawValue)),low=Math.min(...vals),high=Math.max(...vals),times=list.map(p=>new Date(p.collectedAt).getTime()),start=Math.min(...times),end=Math.max(...times);return {key,label:JSON.parse(key).filter(Boolean).join(' · '),coords:list.map((point,i)=>({point,x:end===start?370:60+620*(times[i]!-start)/(end-start),y:high===low?110:175-140*(vals[i]!-low)/(high-low)}))}})
})
</script>
<style scoped>
svg{display:block;width:100%;max-height:250px;overflow:visible;color:inherit}text{fill:currentColor}.trend-group{padding:12px;border-bottom:1px solid #e3ebe6}.lab-table button{display:block;margin-top:6px}
</style>
