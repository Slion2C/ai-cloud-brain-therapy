<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 处方审核</h2>
      <p>药物相互作用分析及用药风险提示</p>
    </div>

    <div class="grid-2-1">
      <div class="review-stack">
        <div v-for="drug in reviewedDrugs" :key="drug.name" class="section-card fade-in">
          <div class="section-title">
            {{ drug.name }}
            <span class="badge" :class="'risk-' + drug.risk" style="margin-left:auto;">{{ riskLabel(drug.risk) }}</span>
          </div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">规格</span><span class="detail-value">{{ drug.spec }}</span></div>
            <div class="detail-row"><span class="detail-label">用量</span><span class="detail-value">{{ drug.dosage }}</span></div>
            <div class="detail-row"><span class="detail-label">用法</span><span class="detail-value">{{ drug.route }}</span></div>
            <div class="detail-row no-border">
              <span class="detail-label">交互风险</span>
              <span class="detail-value">
                <span v-for="(intx, i) in drug.interactions" :key="i" class="interaction-tag" :class="'intx-' + intx.level" :aria-label="'交互风险: ' + intx.level">{{ intx.text }}</span>
                <span v-if="!drug.interactions.length" class="no-interaction">无已知相互作用</span>
              </span>
            </div>
          </div>
        </div>
      </div>

      <div class="review-stack">
        <div class="section-card fade-in">
          <div class="section-title">AI 审核结论</div>
          <div class="section-body">
            <div class="ai-verdict" :class="'verdict-' + verdict.level">
              <div class="verdict-icon" aria-hidden="true">{{ verdict.icon }}</div>
              <div class="verdict-text">
                <strong>{{ verdict.title }}</strong>
                <p>{{ verdict.desc }}</p>
              </div>
            </div>
          </div>
        </div>
        <div class="section-card fade-in">
          <div class="section-title">建议操作</div>
          <div class="section-body">
            <p class="review-hint">根据 AI 审核结果，建议：</p>
            <div class="review-actions">
              <button type="button" class="btn btn-primary action-btn" @click="confirmRx">确认处方</button>
              <button type="button" class="btn btn-secondary action-btn" @click="backToEdit">返回修改</button>
              <router-link to="/dashboard" class="btn btn-ghost btn-sm action-btn">暂不处理</router-link>
            </div>
          </div>
        </div>
      </div>
    </div>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

function riskLabel(r) { return { high: '高风险', mid: '中风险', low: '低风险' }[r] || '' }

const reviewedDrugs = ref([
  { name: '甘露醇注射液 250ml:50g', spec: '250ml:50g', dosage: '250ml 每日 2 次', route: '静脉滴注', risk: 'low', interactions: [] },
  { name: '氨甲环酸注射液 5ml:0.5g', spec: '5ml:0.5g', dosage: '1g 每日 2 次', route: '静脉滴注', risk: 'mid', interactions: [
    { text: '与甘露醇联用增加肾损伤风险', level: 'mid' }
  ]},
])

const verdict = ref({
  level: 'mid',
  icon: '⚠',
  title: '审核通过，有注意事项',
  desc: '处方整体合理。氨甲环酸与甘露醇联用时建议监测肾功能。未检测到严重药物相互作用。'
})

function showToastMsg(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function confirmRx() {
  showToastMsg('处方已确认', 'success')
}
function backToEdit() { router.push('/prescription') }
</script>

<style scoped>
.review-stack { display: flex; flex-direction: column; gap: 20px; }
.interaction-tag { display: inline-block; padding: 2px 8px; border-radius: 999px; font: 500 11px/1 var(--font-body); margin: 2px 4px 2px 0; }
.intx-mid { background: var(--warning-soft); color: var(--warning); }
.intx-high { background: var(--danger-soft); color: var(--danger); }
.intx-low { background: var(--info-soft); color: var(--info); }
.no-border { border-bottom: 0; }
.no-interaction { color: var(--success); }

.ai-verdict { display: flex; gap: 12px; align-items: flex-start; padding: 16px; border-radius: 8px; }
.verdict-mid { background: var(--warning-soft); }
.verdict-low { background: var(--success-soft); }
.verdict-high { background: var(--danger-soft); }
.verdict-icon { font-size: 24px; flex-shrink: 0; }
.verdict-text { flex: 1; }
.verdict-text strong { font: 600 14px/1 var(--font-body); display: block; margin-bottom: 4px; }
.verdict-text p { font: 400 13px/1.4 var(--font-body); color: var(--fg); }

.review-hint { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-bottom: 12px; }
.review-actions { display: flex; flex-direction: column; gap: 8px; }
.action-btn { justify-content: center; width: 100%; }
</style>
