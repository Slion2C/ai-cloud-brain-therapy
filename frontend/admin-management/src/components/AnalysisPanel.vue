<template>
  <section class="ai-panel" aria-label="AI 经营分析">
    <div class="ai-heading"><div><span class="ai-eyebrow">AI · {{ sceneNames[scope.scene] }}</span><h3>从数据到下一步行动</h3></div><el-button size="small" :loading="loading" @click="load">刷新分析</el-button></div>
    <p class="ai-muted">{{ scope.startDate }} — {{ scope.endDate }} · {{ report ? '更新于 ' + report.generatedAt.replace('T', ' ').slice(0,19) : '业务数据分析' }}</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div v-if="loading" class="ai-muted" role="status">正在读取业务数据…</div>
    <template v-if="report && !loading">
      <slot :report="report" />
      <div v-if="report.insights.length" class="ai-findings"><article v-for="item in report.insights" :key="item.id" class="ai-finding"><span class="ai-tag">业务规则发现</span><h4>{{ item.title }}</h4><p>{{ item.evidence }}</p><InsightActions :insight="item" @changed="load" /></article></div>
      <p v-else class="ai-empty">当前数据未触发待办建议。可继续向 AI 询问经营情况。</p>
      <details class="ai-limits"><summary>数据口径与分析边界</summary><p v-for="limit in report.limitations" :key="limit">{{ limit }}</p></details>
      <div class="ai-question"><el-input v-model="question" maxlength="2000" placeholder="向 AI 提问：当前有哪些值得关注的问题？" @keyup.enter="ask"/><el-button type="primary" :loading="asking" :disabled="!question.trim()" @click="ask">AI 解读</el-button></div>
      <div v-if="answer" class="ai-answer"><span class="ai-tag">{{ answer.modelUsed ? 'AI 生成 · ' + (answer.model || '模型') : '服务状态' }}</span><p>{{ answer.text }}</p><router-link v-if="answer.status==='DISABLED'" to="/ai/config">前往启用场景 →</router-link></div>
    </template>
  </section>
</template>
<script setup lang="ts">
import { ref, watch } from 'vue'
import { getReport, explain, sceneNames, type Scope, type Report, type Answer } from '@/api/intelligence'
import InsightActions from './InsightActions.vue'
const props=defineProps<{ scope: Scope }>()
const emit=defineEmits<{ loaded: [report: Report]; reset: [] }>()
const report=ref<Report>(), answer=ref<Answer>(), error=ref(''), loading=ref(false), asking=ref(false), question=ref('请根据当前数据，说明最值得关注的问题、证据和下一步建议。')
let revision=0
async function load() { const current=++revision; loading.value=true; report.value=undefined; answer.value=undefined; error.value=''; asking.value=false; emit('reset'); try { const result=await getReport({...props.scope}); if(current===revision) { report.value=result; emit('loaded', result) } } catch(e) { if(current===revision) error.value=(e as Error).message } finally { if(current===revision) loading.value=false } }
async function ask() { if(asking.value || !question.value.trim()) return; const current=revision; asking.value=true; error.value=''; try { const result=await explain({...props.scope}, question.value); if(current===revision) answer.value=result } catch(e) { if(current===revision) error.value=(e as Error).message } finally { if(current===revision) asking.value=false } }
watch(()=>props.scope, load, {deep:true, immediate:true})
</script>
