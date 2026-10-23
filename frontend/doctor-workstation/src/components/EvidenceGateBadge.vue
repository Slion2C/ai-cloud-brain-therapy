<template>
  <section v-if="summary || modelUsed !== undefined" class="evidence-gate" :class="`gate-${summary?.gate || 'REVIEW_REQUIRED'}`" aria-label="AI 证据状态">
    <div class="evidence-heading">
      <strong>{{ summary?.evidenceMode === 'RULE' ? '规则生成' : modelUsed === false ? '规则或降级结果' : 'AI 生成' }}</strong>
      <span class="gate-label">{{ gateLabel }}</span>
    </div>
    <p>证据 {{ summary?.validSourceCount ?? 0 }} 条<span v-if="summary?.claimCount"> · 结论 {{ summary.claimCount }} 条</span><span v-if="summary?.supportedClaimCount !== null && summary?.supportedClaimCount !== undefined"> · 已支持 {{ summary.supportedClaimCount }} 条</span></p>
    <p v-if="summary?.reasonCodes?.length" class="reason">人工复核：{{ reasonText }}</p>
    <details v-if="displayClaims.length" class="claim-details">
      <summary>展开声明级证据（{{ displayClaims.length }} 条）</summary>
      <ol class="claim-list">
        <!-- A logical claim can have several source edges and therefore share a
             claimId. Keep the edge rows distinct so Vue does not reuse the
             wrong DOM node when a source is added or revoked. -->
        <li v-for="(claim, index) in displayClaims" :key="`${claim.claimId || 'claim'}-${index}`" class="claim-item">
          <div class="claim-head"><strong>{{ claim.claimText || '未提供声明文本' }}</strong><span :class="['claim-status', statusClass(claim)]">{{ statusLabel(claim) }}</span></div>
          <div class="claim-meta">
            <span>类型：{{ claim.claimType || '未标注' }}</span>
            <span>来源：{{ claim.sourceId || '缺失' }}</span>
            <span>版本：{{ claim.sourceVersion || '缺失' }}</span>
            <span v-if="claim.conflictType && claim.conflictType !== 'NONE' && claim.conflictType !== 'NO_CONFLICT'">冲突：{{ claim.conflictType }}</span>
          </div>
        </li>
      </ol>
      <p class="claim-hint">门控只检查来源和证据关系，最终仍需医生确认。</p>
    </details>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { AiEvidenceClaim, AiEvidenceSummary } from '@/types'
const props = defineProps<{ summary?: AiEvidenceSummary | null; claims?: AiEvidenceClaim[] | null; modelUsed?: boolean }>()
const displayClaims = computed(() => props.claims?.length ? props.claims : (props.summary?.claims || []))
const gateLabel = computed(() => ({ READY_FOR_REVIEW: '待医生确认', REVIEW_REQUIRED: '需要人工复核', BLOCKED: '已阻断' }[props.summary?.gate || 'REVIEW_REQUIRED'] || '需要人工复核'))
const reasonText = computed(() => (props.summary?.reasonCodes || []).map(code => ({ NO_VERIFIABLE_SOURCE: '没有可验证来源', SOURCE_TRACE_UNAVAILABLE: '当前结果没有可追溯的来源记录', SOURCE_NOT_MEDICALLY_REVIEWED: '来源尚未完成医学审核', SOURCE_VERSION_MISSING: '来源缺少版本信息', SOURCE_ID_MISSING: '来源标识缺失', INVALID_SOURCE: '来源已失效或不合法', PATIENT_SCOPE_MISMATCH: '患者范围不匹配', ORDER_SCOPE_MISMATCH: '订单范围不匹配', PATIENT_SCOPE_MISSING: '患者范围缺失', ORDER_SCOPE_MISSING: '订单范围缺失', CLAIM_INCOMPLETE: '声明字段不完整', SOURCE_CONFLICT: '来源存在冲突', UNSUPPORTED_CLAIM: '存在未被依据支持的结论', NO_RAG_SOURCE: '未检索到知识库依据', KNOWLEDGE_BASE_UNAVAILABLE: '药品知识库不可用', UNKNOWN_DRUG: '存在未收录药品', IMAGE_QUALITY_LIMITATION: '图像质量限制', MISSING_INFORMATION: '缺少必要资料' }[code] || code)).join('、'))
const supportedStatuses = ['DIRECTLY_SUPPORTED', 'DIRECT_FACT', 'RULE_SUPPORTED']
const statusLabel = (claim: AiEvidenceClaim) => {
  if (claim.conflictType && claim.conflictType !== 'NONE' && claim.conflictType !== 'NO_CONFLICT') return '存在冲突'
  if (['REVOKED', 'EXPIRED', 'INVALID', 'DELETED', 'WITHDRAWN'].includes((claim.reviewStatus || '').toUpperCase())) return '来源已失效'
  if (['REVIEWED', 'VALIDATED', 'SYSTEM_VALIDATED'].includes((claim.reviewStatus || '').toUpperCase()) && supportedStatuses.includes((claim.supportStatus || '').toUpperCase())) return '已支持'
  if (supportedStatuses.includes((claim.supportStatus || '').toUpperCase())) return '待审核'
  return '未支持'
}
const statusClass = (claim: AiEvidenceClaim) => {
  const label = statusLabel(claim)
  return label === '已支持' ? 'ok' : label === '存在冲突' || label === '来源已失效' ? 'blocked' : 'review'
}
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
.claim-details { margin-top: 8px; border-top: 1px solid var(--border); padding-top: 7px; }
.claim-details summary { cursor: pointer; color: var(--accent); font-weight: 600; }
.claim-list { margin: 8px 0 0 18px; padding: 0; display: grid; gap: 7px; }
.claim-item { padding: 7px 8px; border: 1px solid var(--border); border-radius: 6px; background: var(--surface-muted, #fafafa); }
.claim-head { display: flex; justify-content: space-between; gap: 8px; align-items: flex-start; }
.claim-head strong { font-weight: 500; color: var(--text, #24312c); }
.claim-status { flex: 0 0 auto; font-size: 11px; border-radius: 999px; padding: 2px 6px; }
.claim-status.ok { color: #176448; background: #e5f5ec; }
.claim-status.review { color: #8a5a00; background: #fff4d6; }
.claim-status.blocked { color: #a12a22; background: #fde9e7; }
.claim-meta { display: flex; flex-wrap: wrap; gap: 4px 12px; margin-top: 4px; color: var(--muted); font-size: 11px; overflow-wrap: anywhere; }
.claim-hint { margin-top: 7px !important; font-size: 11px; }
</style>
