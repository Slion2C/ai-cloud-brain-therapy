<template>
  <section :class="{'lab-metrics-compact':compact}"><div class="lab-tools"><h3>本次检验指标</h3><select v-model="filter" aria-label="指标筛选"><option value="ALL">全部指标</option><option value="ABNORMAL">异常或有报告标记</option><option value="REVIEW">待核对</option></select><template v-if="!readonly"><select v-model="selected" aria-label="新增指标"><option value="">自定义指标</option><option v-for="i in catalog" :key="i.code" :value="i.code">{{ i.name }} · {{ i.code }}</option></select><button @click="add">＋ 添加</button></template><small>{{ metrics.length }} 项</small></div>
    <div class="lab-table-wrap"><table class="lab-table"><thead><tr><th>项目 / 标准映射</th><th>原始结果 / 单位</th><th>本次参考范围</th><th>异常 / 来源</th><th>核对</th></tr></thead><tbody><tr v-for="m in visibleMetrics" :key="m.id" :class="{abnormal:flag(m).includes('偏'),unreviewed:!m.reviewed}">
      <td><input v-model="m.name" :disabled="readonly" placeholder="指标名称" aria-label="指标名称" maxlength="200" @input="changed(m)"/><select v-model="m.code" :disabled="readonly" aria-label="标准指标映射" @change="map(m)"><option value="">自定义／未映射</option><option v-for="i in catalog" :key="i.code" :value="i.code">{{ i.code }}</option></select><select v-model="m.valueType" :disabled="readonly" aria-label="结果类型" @change="changed(m)"><option value="NUMERIC">定量</option><option value="QUALITATIVE">定性</option></select></td>
      <td><input v-model="m.rawValue" :disabled="readonly" placeholder="保留小数、<、>或定性值" aria-label="原始结果" maxlength="200" @input="changed(m)"/><input v-model="m.unit" :disabled="readonly" placeholder="原单位" aria-label="指标单位" maxlength="100" @input="changed(m)"/><input v-if="!m.rawValue" v-model="m.unreadableReason" :disabled="readonly" placeholder="缺失／无法读取原因" aria-label="结果缺失原因" maxlength="500" @input="changed(m)"/></td>
      <td><input v-model="m.referenceText" :disabled="readonly" placeholder="未提供时留空" aria-label="原始参考范围" maxlength="200" @input="changed(m)"/><details v-if="m.valueType==='NUMERIC'"><summary>核对闭区间上下界</summary><small>仅明确闭区间可填写；不解析单侧比较符</small><input v-model="m.lower" :disabled="readonly" placeholder="下限" aria-label="参考下限" @input="changed(m)"/><input v-model="m.upper" :disabled="readonly" placeholder="上限" aria-label="参考上限" @input="changed(m)"/></details></td>
      <td><span>{{ flag(m) }}</span><input v-model="m.reportedFlag" :disabled="readonly" placeholder="报告原标记" aria-label="报告异常标记" maxlength="100" @input="changed(m)"/><small>原标记与范围不一致时请核对</small><button v-for="source in m.refs" :key="source" @click="emit('source',source)">{{ source.startsWith('lis:')?'LIS 导出导入':'报告' }} {{ source }}</button><small v-if="!m.refs.length">医生录入</small></td>
      <td><label class="lab-check"><input v-model="m.reviewed" type="checkbox" :disabled="readonly" aria-label="已核对此指标"/>已核对</label><button v-if="!readonly" @click="remove(m.id)">删除</button></td>
    </tr></tbody></table><div v-if="!filtered.length" class="lab-empty">{{ metrics.length?'当前筛选下没有指标':'上传报告识别，或添加指标手工录入。缺项不会自动补成正常。' }}</div></div>
    <nav v-if="compact&&filtered.length" class="lab-pagination" aria-label="检验指标翻页"><button :disabled="metricIndex===0" @click="metricIndex--">← 上一项</button><small aria-live="polite">指标 {{ metricIndex+1 }} / {{ filtered.length }}</small><button :disabled="metricIndex>=filtered.length-1" @click="metricIndex++">下一项 →</button></nav>
  </section>
</template>
<script setup lang="ts">
import {ref,computed,watch} from 'vue'
import {newMetric,flag} from '@/types/lab'
import type {Metric,Indicator} from '@/types/lab'
const props=defineProps<{metrics:Metric[];catalog:Indicator[];readonly?:boolean;compact?:boolean}>(),emit=defineEmits<{source:[string]}>(),filter=ref('ALL'),selected=ref('')
const filtered=computed(()=>props.metrics.filter(m=>filter.value==='ALL'||filter.value==='REVIEW'&&!m.reviewed||filter.value==='ABNORMAL'&&(flag(m).includes('偏')||!!m.reportedFlag)))
const metricIndex=ref(0)
const visibleMetrics=computed(()=>props.compact?filtered.value.slice(metricIndex.value,metricIndex.value+1):filtered.value)
watch(filter,()=>metricIndex.value=0,{flush:'sync'})
watch(()=>filtered.value.length,length=>metricIndex.value=Math.min(metricIndex.value,Math.max(0,length-1)))
function changed(m:Metric){m.reviewed=false}
function map(m:Metric){const indicator=props.catalog.find(i=>i.code===m.code);if(indicator){m.name=indicator.name;m.valueType=indicator.valueType}changed(m)}
function add(){if(props.metrics.length<200){filter.value='ALL';props.metrics.push(newMetric(props.catalog.find(i=>i.code===selected.value)));metricIndex.value=props.metrics.length-1}}
function remove(id:string){const i=props.metrics.findIndex(m=>m.id===id);if(i>=0)props.metrics.splice(i,1)}
</script>

<style scoped>
.lab-metrics-compact>.lab-tools{gap:6px;margin:14px 0 10px}
.lab-metrics-compact h3{font-size:13px;width:100%;margin:0 0 2px}
.lab-metrics-compact>.lab-tools select{min-width:0;max-width:160px;flex:1;padding:6px;font-size:12px}
.lab-metrics-compact>.lab-tools button{padding:6px 8px}
.lab-metrics-compact .lab-table-wrap{max-height:390px;border:1px solid var(--border);border-radius:7px}
.lab-metrics-compact .lab-table,.lab-metrics-compact tbody{display:block}
.lab-metrics-compact thead{position:absolute;width:1px;height:1px;overflow:hidden;clip-path:inset(50%)}
.lab-metrics-compact tr{display:grid;grid-template-columns:1fr 1fr;gap:12px;padding:12px}
.lab-metrics-compact td{display:flex;flex-direction:column;gap:6px;border:0;padding:0;min-width:0}
.lab-metrics-compact td::before{font-size:12px;color:var(--muted);font-weight:500}
.lab-metrics-compact td:nth-child(1)::before{content:'项目 / 标准映射'}
.lab-metrics-compact td:nth-child(2)::before{content:'原始结果 / 单位'}
.lab-metrics-compact td:nth-child(3)::before{content:'本次参考范围'}
.lab-metrics-compact td:nth-child(4)::before{content:'异常 / 资料来源'}
.lab-metrics-compact td:last-child{grid-column:1/-1;flex-direction:row;justify-content:space-between;align-items:center;border-top:1px solid var(--border);padding-top:10px}
.lab-metrics-compact td input,.lab-metrics-compact td select{max-width:none;min-width:0;width:100%;padding:6px;font-size:12px}
.lab-metrics-compact td input[type=checkbox]{width:auto}.lab-metrics-compact td small{margin:0;font-size:11px}
.lab-metrics-compact td button{padding:5px 8px;font-size:12px;overflow-wrap:anywhere}
.lab-metrics-compact .lab-empty{padding:24px 16px;font-size:12px}.lab-metrics-compact .lab-pagination{margin:10px 0;justify-content:space-between;gap:8px}.lab-metrics-compact .lab-pagination button{font-size:12px;padding:6px 10px}
</style>
