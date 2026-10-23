<template>
  <!-- Every patient-facing AI text carries this label: what produced it and that it is not a diagnosis. -->
  <p class="ai-notice" role="note">
    <span class="ai-notice__tag">{{ fallback ? '规则生成' : 'AI 生成' }}</span>
    <span>{{ fallback ? '本内容由系统规则生成' : '本内容由人工智能生成' }}，仅供健康管理参考，不能替代医生诊断和治疗。身体不适请及时就医，紧急情况请拨打 120。</span>
  </p>
</template>

<script setup lang="ts">
defineProps<{ fallback?: boolean }>()
</script>

<style scoped>
.ai-notice { display: flex; align-items: flex-start; gap: 8px; margin: 0; padding: 10px 12px; border-radius: 8px; background: var(--bg, #f6f7f9); color: var(--muted, #5f6b7a); font-size: 12px; line-height: 1.6; }
.ai-notice__tag { flex: 0 0 auto; padding: 1px 8px; border-radius: 999px; background: var(--accent-soft, #e8f0fe); color: var(--accent, #2563eb); font-weight: 600; }
</style>
