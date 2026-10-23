<template>
  <div class="ai-page">
    <div class="ai-page-header"><div><span class="ai-eyebrow">云脑 · 智能运营工作台</span><h2>{{ titles[scene] }}</h2><p>{{ descriptions[scene] }}</p></div><router-link class="btn btn-outline" to="/ai/tasks">建议与任务中心 →</router-link></div>
    <form class="ai-filter" @submit.prevent="apply"><label>开始日期<input v-model="start" class="form-control" type="date" required /></label><label>结束日期<input v-model="end" class="form-control" type="date" required /></label><label>科室<select v-model="departmentId" class="form-control"><option :value="undefined">全院</option><option v-for="d in departments" :key="d.departmentId" :value="d.departmentId">{{ d.name }}</option></select></label><el-button type="primary" native-type="submit">应用筛选</el-button></form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <div class="ai-metrics"><div v-for="metric in metrics" :key="metric.label" class="ai-metric"><span>{{ metric.label }}</span><strong>{{ formatMetric(metric.value) }}</strong><small>{{ metric.note }}</small></div></div>
    <div class="ai-workspace"><div class="ai-main-stack">
      <section class="card"><div class="ai-heading"><h3>{{ scene==='PRESCRIPTIONS' ? '处方风险分布' : '门诊量趋势' }}</h3><router-link v-if="scene==='OVERVIEW'" to="/statistics/visits">查看趋势分析 →</router-link></div><ManagementChart :chart="scene==='PRESCRIPTIONS' ? report?.facts.riskChart : report?.facts.trend" :bar="scene==='PRESCRIPTIONS'" :forecast="report?.facts.forecast?.points" label="当前筛选范围的业务统计"/><p v-if="report?.facts.forecast" class="ai-muted">{{ report.facts.forecast.message }}</p></section>
      <section v-if="scene==='OVERVIEW'" class="card"><h3>业务快捷入口</h3><div class="ai-shortcuts"><router-link v-for="link in links" :key="link.to" :to="link.to"><strong>{{ link.title }}</strong><span>{{ link.text }} →</span></router-link></div></section>
      <section class="card"><h3>统计说明</h3><p class="ai-muted">图表仅展示已返回的统计记录。AI 解读依据当前范围的业务数据生成，管理建议需核实后执行。</p><p v-if="scene==='VISITS'" class="ai-muted">虚线为最近八周同星期均值预测；缺失日期不会自动补零。该基线预测不含节假日和突发事件影响。</p><p v-if="scene==='PRESCRIPTIONS'" class="ai-muted">高风险、未审方与低风险分别统计；不按固定比例补出风险分布。</p></section>
    </div><AnalysisPanel :scope="scope" @loaded="report=$event" @reset="report=undefined" /></div>
  </div>
</template>
<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { defaultScope, requestData, formatMetric, type Scope, type Report } from '@/api/intelligence'
import AnalysisPanel from '@/components/AnalysisPanel.vue'
import ManagementChart from '@/components/ManagementChart.vue'
const props=withDefaults(defineProps<{scene?: 'OVERVIEW'|'VISITS'|'PRESCRIPTIONS'}>(),{scene:'OVERVIEW'})
const scope=ref<Scope>(defaultScope(props.scene)), start=ref(scope.value.startDate),end=ref(scope.value.endDate),departmentId=ref<number>(), report=ref<Report>(),error=ref(''),departments=ref<{departmentId:number;name:string}[]>([])
const titles={OVERVIEW:'让每一项数据，成为可执行的行动',VISITS:'门诊趋势与需求分析',PRESCRIPTIONS:'处方风险与质量管理'}
const descriptions={OVERVIEW:'掌握运营情况，发现值得关注的问题，持续跟进改善任务。',VISITS:'回看真实就诊变化，以完整历史数据评估未来需求。',PRESCRIPTIONS:'基于原始审方结果，定位需要专业复核的风险。'}
const links=[{to:'/schedules',title:'排班管理',text:'查看号源与排班覆盖'},{to:'/drugs',title:'药品管理',text:'核查当前库存预警'},{to:'/statistics/prescriptions',title:'处方风险',text:'跟进专业复核'},{to:'/knowledge-base',title:'知识库',text:'维护可信知识来源'}]
const metrics=computed(()=>{const f=report.value?.facts,o=f?.overview,p=f?.prescriptions; if(props.scene==='PRESCRIPTIONS') return [{label:'处方总量',value:p?.prescriptionCount,note:'所选时间范围'},{label:'高风险处方',value:p?.highRiskCount,note:'原审方结果'},{label:'审核通过',value:p?.approvedCount,note:'已完成审核'},{label:'审核驳回',value:p?.rejectedCount,note:'需按业务流程处理'}]; if(props.scene==='VISITS') return (f?.trend?.series||[{name:'挂号量',data:[]},{name:'完成就诊',data:[]}]).map(s=>({label:s.name,value:report.value?s.data.reduce((a,b)=>a+b,0):undefined,note:'所选范围合计'})); return [{label:'挂号人次',value:o?.visitCount,note:'按就诊日期统计'},{label:'完成就诊',value:o?.completedVisitCount,note:'当前状态为已完成'},{label:'高风险处方',value:o?.highRiskCount,note:'所选范围审方结果'},{label:'库存预警',value:f?.pharmacy?.inventoryWarningCount,note:'全院当前库存快照'}]})
function apply(){error.value='';if(!start.value||!end.value||start.value>end.value){error.value='请选择有效的日期范围';return}scope.value={scene:props.scene,startDate:start.value,endDate:end.value,departmentId:departmentId.value}}
watch(()=>props.scene,()=>{ scope.value={...scope.value,scene:props.scene}; report.value=undefined })
onMounted(async()=>{try{departments.value=await requestData('GET','/api/admin/departments')}catch(e){error.value=(e as Error).message}})
</script>
