<template>
  <section class="section"><div class="container portal-stack">
    <div class="page-head"><h1 class="h1">健康建议</h1><p class="lead">结合就诊记录，关注饮食、运动与日常恢复。</p></div>
    <div v-if="loading" class="portal-card portal-empty" role="status">正在读取健康建议…</div>
    <div v-else-if="error" class="portal-error" role="alert">{{ error }}<button class="btn btn-secondary" @click="load">重试</button></div>
    <div v-else-if="!advice" class="portal-card portal-empty">暂无健康建议，您可以根据已有就诊记录生成建议。</div>
    <template v-else><div class="portal-card portal-soft"><span class="portal-tag">{{ advice.mockUsed ? '演示建议' : 'AI 辅助建议' }}</span><p style="margin-top:12px">以下内容仅供健康管理参考，诊疗及用药请遵循医生指导。</p></div><div class="advice-grid"><article v-for="item in sections" :key="item.title" class="portal-card"><h2>{{ item.title }}</h2><p class="advice-text">{{ item.text || '暂无相关建议' }}</p><router-link v-if="item.followup" to="/registration" class="btn btn-secondary" style="margin-top:20px">预约复诊</router-link></article></div></template>
    <article class="portal-card"><h2>更新健康建议</h2><p class="portal-muted">根据您当前的就诊资料重新生成建议。</p><div v-if="generationError" class="portal-error" role="alert" style="margin-top:16px">{{ generationError }}</div><button class="btn btn-primary" :disabled="generating || loading" style="margin-top:20px" @click="generate">{{ generating ? '正在生成…' : '生成健康建议' }}</button></article>
  </div></section>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useHealth } from '@/composables/useHealth'
import type { HealthAdvice } from '@/types'
const api = useHealth(), advice = ref<HealthAdvice | null>(null), loading = ref(false), generating = ref(false), error = ref(''), generationError = ref('')
const sections = computed(() => [{ title:'饮食建议', text:advice.value?.dietAdvice }, { title:'运动建议', text:advice.value?.exerciseAdvice }, { title:'生活方式', text:advice.value?.lifestyleAdvice }, { title:'复诊提醒', text:advice.value?.followUpReminder, followup:true }])
async function load() { loading.value = true; error.value = ''; try { advice.value = await api.getLatestAdvice() } catch { error.value = '健康建议加载失败，请重试。' } finally { loading.value = false } }
async function generate() { if (generating.value) return; generating.value = true; generationError.value = ''; try { advice.value = await api.generateAdvice(); error.value = '' } catch (e) { generationError.value = e instanceof Error ? e.message : '生成失败，请稍后重试。' } finally { generating.value = false } }
onMounted(load)
</script>
<style scoped>.advice-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:24px; }.advice-text { white-space:pre-wrap; }@media(max-width:700px){.advice-grid{grid-template-columns:1fr}}</style>
