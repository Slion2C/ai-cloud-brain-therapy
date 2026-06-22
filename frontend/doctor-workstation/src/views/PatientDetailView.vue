<template>
  <div>
    <!-- Patient header -->
    <div class="section-card">
      <div class="patient-header">
        <div class="big-avatar" aria-hidden="true">王</div>
        <div class="patient-header-info">
          <h2>王建国 <span class="badge badge-danger">高风险</span></h2>
          <div class="meta">男 · 67 岁 · 门诊号: M20260616001</div>
          <div class="meta triage-suggestion">
            <span class="risk-indicator high"><span class="dot"></span> AI 分诊建议: 神经内科优先接诊</span>
          </div>
        </div>
        <div class="patient-header-actions">
          <router-link to="/consultation-record?patientId=1" class="btn btn-primary">开始问诊</router-link>
          <router-link to="/orders/exam/create?patientId=1" class="btn btn-outline">
            <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" style="vertical-align:-2px;margin-right:4px;"><path d="M8 3v10M3 8h10"/><circle cx="8" cy="8" r="7"/></svg>
            申请检查
          </router-link>
          <router-link to="/prescription?patientId=1" class="btn btn-primary">开具处方</router-link>
          <router-link to="/patient-list" class="btn btn-secondary">返回列表</router-link>
        </div>
      </div>
      <div class="section-body">
        <div class="grid-2">
          <div>
            <div v-for="info in basicInfo" :key="info.label" class="detail-row">
              <span class="detail-label">{{ info.label }}</span>
              <span class="detail-value" :class="{ 'text-danger': info.danger }">{{ info.value }}</span>
            </div>
          </div>
          <div>
            <div v-for="info in regInfo" :key="info.label" class="detail-row">
              <span class="detail-label">{{ info.label }}</span>
              <span class="detail-value" v-html="info.value"></span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Complaint + Triage -->
    <div class="grid-2">
      <div class="section-card">
        <div class="section-title">主诉</div>
        <div class="section-body">
          <p class="chief-complaint-text">突发性头痛伴呕吐 2 小时</p>
          <p class="chief-complaint-detail">患者于 2 小时前无明显诱因出现剧烈头痛，呈持续性胀痛，伴恶心呕吐 2 次，呕吐物为胃内容物。无发热、无意识障碍。</p>
        </div>
      </div>
      <div class="section-card">
        <div class="section-title">AI 分诊结果</div>
        <div class="section-body">
          <div v-for="item in triageInfo" :key="item.label" class="detail-row" :class="{ 'no-border': item.last }">
            <span class="detail-label">{{ item.label }}</span>
            <span class="detail-value" v-html="item.value"></span>
          </div>
        </div>
      </div>
    </div>

    <!-- AI Risk -->
    <div class="ai-risk-card" role="alert">
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="var(--danger)" stroke-width="1.8" class="risk-alert-icon" aria-hidden="true"><path d="M12 2L2 18h20L12 2z"/><path d="M12 10v4"/><path d="M12 16v.5"/></svg>
      <div class="ai-risk-content">
        <h3 class="risk-alert-heading">AI 风险提醒</h3>
        <p>患者年龄 67 岁，突发剧烈头痛伴呕吐，需排除脑出血/蛛网膜下腔出血可能。建议立即进行头颅 CT 检查。患者有青霉素过敏史，用药时需注意规避。</p>
      </div>
    </div>

    <!-- Exam Results -->
    <div class="section-card exam-results-section">
      <div class="section-title">检查/检验结果</div>
      <div class="section-body card-list-body">
        <div v-for="o in patientOrders" :key="o.id" class="order-item" :class="{ 'no-border': o === patientOrders[patientOrders.length - 1] }">
          <div class="order-item-header">
            <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '影像' }}</span>
            <strong>{{ o.category }}</strong>
            <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'" style="margin-left:auto;">{{ o.status === 'completed' ? '已完成' : '待结果' }}</span>
          </div>
          <div v-if="o.status === 'completed' && o.result" class="order-result">
            <p>{{ o.result }}</p>
          </div>
          <div class="order-meta">开单: {{ o.createdAt }}</div>
        </div>
        <div v-if="patientOrders.length === 0" class="empty-hint">暂无检查/检验记录</div>
      </div>
    </div>

    <!-- History + Prescriptions -->
    <div class="grid-2-1">
      <div class="section-card">
        <div class="section-title">历史病历</div>
        <div class="section-body card-list-body">
          <div v-for="h in history" :key="h.date" class="history-item" :class="{ 'no-border': h.last }">
            <div class="history-date">{{ h.date }}</div>
            <div class="history-diag">{{ h.diagnosis }}</div>
            <div class="history-dept">{{ h.dept }}</div>
          </div>
        </div>
      </div>
      <div class="section-card">
        <div class="section-title">历史处方</div>
        <div class="section-body card-list-body">
          <div v-for="rx in prescriptions" :key="rx.name" class="prescription-item" :class="{ 'no-border': rx.last }">
            <div>
              <div class="prescription-name">{{ rx.name }}</div>
              <div class="prescription-detail">{{ rx.detail }}</div>
            </div>
            <span class="badge badge-success">已用</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { mockOrders } from '@/data/mockData'

const patientOrders = mockOrders.filter(o => o.patientId === 1)

const basicInfo = [
  { label: '姓名', value: '王建国' },
  { label: '性别', value: '男' },
  { label: '年龄', value: '67 岁' },
  { label: '联系电话', value: '138****5678' },
  { label: '过敏史', value: '青霉素过敏', danger: true },
]

const regInfo = [
  { label: '挂号科室', value: '神经内科' },
  { label: '挂号医生', value: '张明远 主任医师' },
  { label: '排队号', value: '01 号' },
  { label: '挂号时间', value: '2026-06-16 08:30' },
  { label: '就诊状态', value: '<span class="badge badge-warning">待诊</span>' },
]

const triageInfo = [
  { label: '分诊科室', value: '神经内科' },
  { label: '风险等级', value: '<span class="badge badge-danger">高危</span>' },
  { label: '推荐医生', value: '张明远 主任医师' },
  { label: '分诊依据', value: '突发性剧烈头痛 + 年龄 > 60 岁 + 呕吐，疑似脑血管意外', last: true },
]

const history = [
  { date: '2025-12-03', diagnosis: '高血压病 2 级（中危组）', dept: '心血管内科 · 李明医生' },
  { date: '2025-08-15', diagnosis: '2 型糖尿病', dept: '内分泌科 · 王芳医生' },
  { date: '2024-06-20', diagnosis: '腔隙性脑梗死', dept: '神经内科 · 张明远医生', last: true },
]

const prescriptions = [
  { name: '硝苯地平控释片 30mg', detail: '每日 1 次 · 2025-12 开具' },
  { name: '盐酸二甲双胍 500mg', detail: '每日 2 次 · 2025-08 开具' },
  { name: '阿司匹林肠溶片 100mg', detail: '每日 1 次 · 2024-06 开具', last: true },
]
</script>

<style scoped>
.patient-header { display: flex; align-items: center; gap: 20px; padding: 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.big-avatar { width: 56px; height: 56px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 22px/1 var(--font-display); flex-shrink: 0; }
.patient-header-info { flex: 1; }
.patient-header-info h2 { font: 600 20px/1.3 var(--font-display); display: flex; align-items: center; gap: 8px; }
.patient-header-info .meta { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-top: 4px; }
.triage-suggestion { margin-top: 6px; }
.patient-header-actions { display: flex; gap: 8px; }
.text-danger { color: var(--danger); }

.chief-complaint-text { font: 400 15px/1.6 var(--font-body); }
.chief-complaint-detail { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin-top: 8px; }

.ai-risk-card { background: var(--danger-soft); border: 1px solid color-mix(in oklch, var(--danger) 15%, transparent); border-radius: var(--radius-md); padding: 16px 20px; display: flex; gap: 12px; align-items: flex-start; margin-bottom: 20px; }
.risk-alert-icon { flex-shrink: 0; margin-top: 2px; }
.ai-risk-content h3 { font: 600 14px/1 var(--font-body); color: var(--danger); }
.ai-risk-content p { font: 400 13px/1.4 var(--font-body); color: var(--fg); margin-top: 4px; }

.card-list-body { padding: 0 20px; }
.history-item, .prescription-item { padding: 12px 0; border-bottom: 1px solid var(--border); }
.history-item.no-border, .prescription-item.no-border { border-bottom: 0; }
.history-date { font: 400 12px/1 var(--font-body); color: var(--muted); }
.history-diag { font: 500 14px/1.3 var(--font-body); margin: 4px 0; }
.history-dept { font: 400 12px/1 var(--font-body); color: var(--muted); }
.prescription-item { display: flex; justify-content: space-between; align-items: center; }
.prescription-name { font: 500 13px/1 var(--font-body); }
.prescription-detail { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }
.no-border { border-bottom: 0; }

.exam-results-section { margin-bottom: 20px; }
.order-item { padding: 12px 0; border-bottom: 1px solid var(--border); }
.order-item.no-border { border-bottom: 0; }
.order-item-header { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.order-result { font: 400 13px/1.5 var(--font-body); color: var(--fg); background: var(--accent-bg); padding: 10px 12px; border-radius: 6px; margin: 6px 0; }
.order-meta { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 4px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 12px 0; text-align: center; }
</style>
