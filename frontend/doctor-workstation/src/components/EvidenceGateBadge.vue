<template>
  <section v-if="summary || modelUsed !== undefined" class="evidence-gate" :class="`gate-${summary?.gate || 'REVIEW_REQUIRED'}`" aria-label="AI 证据状态">
    <div class="evidence-heading">
      <strong>{{ summary?.evidenceMode === 'RULE' ? '规则生成' : modelUsed === false ? '规则或降级结果' : 'AI 生成' }}</strong>
      <span class="gate-label">{{ gateLabel }}</span>
    </div>
    <p>证据 {{ summary?.validSourceCount ?? 0 }} 条<span v-if="summary?.claimCount"> · 结论 {{ summary.claimCount }} 条</span><span v-if="summary?.supportedClaimCount !== null && summary?.supportedClaimCount !== undefined"> · 已支持 {{ summary.supportedClaimCount }} 条</span></p>
    <p v-if="summary?.reasonCodes?.length" class="reason">人工复核：{{ reasonText }}</p>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { AiEvidenceSummary } from '@/types'
const props = defineProps<{ summary?: AiEvidenceSummary | null; modelUsed?: boolean }>()
const gateLabel = computed(() => ({ READY_FOR_REVIEW: '待医生确认', REVIEW_REQUIRED: '需要人工复核', BLOCKED: '已阻断' }[props.summary?.gate || 'REVIEW_REQUIRED'] || '需要人工复核'))
const reasonText = computed(() => (props.summary?.reasonCodes || []).map(code => ({ NO_VERIFIABLE_SOURCE: '没有可验证来源', SOURCE_TRACE_UNAVAILABLE: '当前结果没有可追溯的来源记录', SOURCE_NOT_MEDICALLY_REVIEWED: '来源尚未完成医学审核', SOURCE_CONFLICT: '来源存在冲突', UNSUPPORTED_CLAIM: '存在未被依据支持的结论', NO_RAG_SOURCE: '未检索到知识库依据', KNOWLEDGE_BASE_UNAVAILABLE: '药品知识库不可用', UNKNOWN_DRUG: '存在未收录药品', IMAGE_QUALITY_LIMITATION: '图像质量限制', MISSING_INFORMATION: '缺少必要资料' }[code] || code)).join('、'))
</script>

<style scoped>
.evidence-gate { margin: 10px 0; padding: 10px 12px; border: 1px solid var(--border); border-left: 4px solid var(--accent); border-radius: 8px; background: var(--surface); font-size: 13px; }
.evidence-heading { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.gate-label { font-weight: 600; color: var(--accent); }
.evidence-gate p { margin: 4px 0 0; color: var(--muted); line-height: 1.5; }
.evidence-gate .reason { color: var(--danger, #b42318); }
.gate-REVIEW_REQUIRED { border-left-color: var(--warning, #b54708); }
.gate-REVIEW_REQUIRED .gate-label { color: var(--warning, #b54708); }
.gate-BLOCKED { border-left-color: var(--danger, #b42318); }
.gate-BLOCKED .gate-label { color: var(--danger, #b42318); }
</style>
