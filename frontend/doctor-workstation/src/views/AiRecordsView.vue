<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 病历生成</h2>
      <p>AI 辅助生成的结构化病历草稿</p>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>AI 生成中...</h3>
      <p>正在基于问诊记录生成结构化病历</p>
    </div>

    <template v-else>
      <div class="alert alert-info mb-md" role="alert">
        <span>ℹ</span>
        <span>以下病历由 AI 根据问诊记录自动生成，请医生确认后签名。</span>
      </div>

      <div class="section-card fade-in">
        <div class="section-title">病历草稿</div>
        <div class="section-body">
          <div class="detail-row"><span class="detail-label">患者</span><span class="detail-value">王建国</span></div>
          <div class="detail-row"><span class="detail-label">性别</span><span class="detail-value">男</span></div>
          <div class="detail-row"><span class="detail-label">年龄</span><span class="detail-value">67 岁</span></div>
          <div class="detail-row"><span class="detail-label">主诉</span><span class="detail-value">突发性头痛伴呕吐 2 小时</span></div>
          <div class="detail-row"><span class="detail-label">现病史</span><span class="detail-value">患者于 2 小时前无明显诱因出现剧烈头痛，呈持续性胀痛，伴恶心呕吐 2 次。无发热、无意识障碍。</span></div>
          <div class="detail-row"><span class="detail-label">既往史</span><span class="detail-value">高血压病 10 年，2 型糖尿病 3 年。腔隙性脑梗死病史 2 年。青霉素过敏。</span></div>
          <div class="detail-row"><span class="detail-label">体格检查</span><span class="detail-value">BP 165/95mmHg, HR 88次/分, 神清，颈抵抗可疑阳性。</span></div>
          <div class="detail-row no-border"><span class="detail-label">初步诊断</span><span class="detail-value">疑似脑出血？蛛网膜下腔出血待排</span></div>
        </div>
      </div>

      <div class="ai-records-actions">
        <button type="button" class="btn btn-primary" @click="confirmRecord">确认并签名</button>
        <router-link to="/prescription?patientId=1" class="btn btn-primary">开具处方</router-link>
        <router-link to="/orders/exam/create?patientId=1" class="btn btn-outline">
          <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" style="vertical-align:-2px;margin-right:4px;"><path d="M8 3v10M3 8h10"/><circle cx="8" cy="8" r="7"/></svg>
          申请检查
        </router-link>
        <router-link to="/consultation-record" class="btn btn-secondary">返回修改</router-link>
      </div>
    </template>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

function showToastMsg(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function confirmRecord() {
  showToastMsg('病历已确认并签名', 'success')
}

onMounted(() => { setTimeout(() => { loading.value = false }, 1500) })
</script>

<style scoped>
.no-border { border-bottom: 0; }
.ai-records-actions { display: flex; gap: 12px; justify-content: center; margin-top: 24px; }
</style>
