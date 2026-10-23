<template><el-drawer v-model="visible" title="AI 管理助手" size="min(620px, 96vw)" destroy-on-close><p class="ai-muted">选择业务范围后提问。助手提供分析与建议，执行情况通过任务中心跟进。</p><div class="ai-filter"><el-select v-model="scene" style="width:180px"><el-option v-for="(name,key) in sceneNames" :key="key" :value="key" :label="name"/></el-select><label>开始日期<input type="date" v-model="start" class="form-control"/></label><label>结束日期<input type="date" v-model="end" class="form-control"/></label></div><AnalysisPanel v-if="visible" :scope="{scene,startDate:start,endDate:end}"/></el-drawer></template>
<script setup lang="ts">
import { ref,watch } from 'vue'
import { useRoute } from 'vue-router'
import AnalysisPanel from './AnalysisPanel.vue'
import { sceneNames,defaultScope,type Scene } from '@/api/intelligence'
const visible=defineModel<boolean>({default:false}),route=useRoute(),scene=ref<Scene>('OVERVIEW'),defaults=defaultScope('OVERVIEW'),start=ref(defaults.startDate),end=ref(defaults.endDate)
watch(visible,open=>{if(open)scene.value=({'/schedules':'SCHEDULES','/drugs':'DRUGS','/statistics/prescriptions':'PRESCRIPTIONS','/statistics/visits':'VISITS'} as Record<string,Scene>)[route.path]||'OVERVIEW'})
</script>
