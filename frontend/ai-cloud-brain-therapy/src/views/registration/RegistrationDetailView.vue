<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <!-- 加载 -->
      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载挂号信息…</p>
      </div>

      <!-- 错误 -->
      <div v-else-if="error" class="state-container">
        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <h2 class="h3" style="margin:16px 0">加载失败</h2>
        <p class="lead" style="max-width:400px;margin:0 auto 20px;">{{ errorMessage }}</p>
        <button type="primary" size="small" @click="retry">重新加载</button>
      </div>

      <!-- 详情内容 -->
      <template v-else>
        <div class="page-head" v-animate>
          <nav class="breadcrumb" aria-label="breadcrumb">
            <a href="/">首页</a>
            <span class="sep">/</span>
            <a href="/registration">在线挂号</a>
            <span class="sep">/</span>
            <span class="current">挂号详情</span>
          </nav>
          <h1 class="h1">挂号详情</h1>
        </div>

        <!-- 状态 -->
        <div class="card fade-in">
          <div class="status-hero">
            <div class="queue-badge num">{{ detail.queueNo }}</div>
            <div>
              <h2 class="h3" style="margin-bottom:4px">{{ detail.departmentName }} · {{ detail.doctorName }}医生</h2>
              <p style="color:var(--muted);font-size:14px">
                挂号编号：<span class="num">{{ detail.registrationNo }}</span>
              </p>
              <span class="badge badge-accent" style="margin-top:6px">{{ detail.statusLabel }}</span>
            </div>
          </div>
        </div>

        <!-- 详细信息 -->
        <div class="card fade-in">
          <div class="detail-grid">
            <div v-for="(field, i) in detailFields" :key="i" class="detail-field">
              <div class="label">{{ field.label }}</div>
              <div class="value" :class="{ 'price': field.highlight }">
                <span v-if="field.badge" class="badge badge-success">{{ field.value }}</span>
                <template v-else>{{ field.value }}</template>
              </div>
            </div>
          </div>
        </div>

        <!-- 时间线 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">就诊时间线</h3>
          <div class="timeline">
            <div v-for="(item, i) in timeline" :key="i" class="timeline-item" :class="item.status">
              <div class="dot"></div>
              <div class="tl-label">{{ item.label }}</div>
              <div class="tl-time">{{ item.time }}</div>
            </div>
          </div>
        </div>

        <!-- 操作 -->
        <div class="fade-in actions-row">
          <router-link to="/records" class="btn btn-secondary">查看全部挂号</router-link>
          <button class="btn btn-secondary" type="button">地图导航</button>
          <router-link to="/" class="btn btn-ghost">返回首页</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useRegistration } from '@/composables/useRegistration'
const { getRegistrationDetail } = useRegistration()

const route = useRoute()
const loading = ref(true)
const error = ref(false)
const errorMessage = ref('获取挂号详情时出错，请重试。')
const detail = ref(null)

const detailFields = computed(() => {
  if (!detail.value) return []
  return [
    { label: '就诊日期', value: detail.value.visitDate },
    { label: '就诊时间', value: detail.value.timeSlot },
    { label: '就诊科室', value: detail.value.departmentName },
    { label: '就诊医生', value: `${detail.value.doctorName} ${detail.value.doctorTitle}` },
    { label: '预计等待', value: `${detail.value.estimatedWaitMinutes} 分钟` },
    { label: '预计开始', value: formatDateTime(detail.value.estimatedStartTime) },
    { label: '就诊楼层', value: detail.value.floor },
    { label: '诊室', value: detail.value.room },
    { label: '挂号费', value: `¥${Number(detail.value.feeAmount || 0).toFixed(2)}`, highlight: true },
    { label: '支付状态', value: paymentStatusText(detail.value.paymentStatus), badge: true },
  ]
})

const timeline = computed(() => {
  if (!detail.value) return []
  const isCancelled = detail.value.status === 'CANCELLED'
  const isInProgress = detail.value.status === 'IN_PROGRESS'
  const isCompleted = detail.value.status === 'COMPLETED'
  return [
    { status: 'done', label: '挂号提交', time: formatDateTime(detail.value.createdAt) },
    { status: isCancelled ? '' : 'done', label: '模拟支付完成', time: paymentStatusText(detail.value.paymentStatus) },
    {
      status: detail.value.status === 'PENDING' ? 'active' : (isCancelled ? '' : 'done'),
      label: `排队候诊 · 当前前面还有 ${detail.value.queueAheadCount} 位`,
      time: `预计等待 ${detail.value.estimatedWaitMinutes} 分钟`
    },
    { status: isInProgress ? 'active' : (isCompleted ? 'done' : ''), label: '就诊中', time: '' },
    { status: isCompleted ? 'done' : '', label: isCancelled ? '已取消' : '就诊完成', time: '' },
  ]
})

function formatDateTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

function paymentStatusText(value) {
  if (value === 'PAID') return '已支付'
  if (value === 'UNPAID') return '未支付'
  return value || '—'
}

async function loadDetail() {
  const id = route.query.registrationId || sessionStorage.getItem('latestRegistrationId')
  if (!id) {
    throw new Error('缺少挂号记录编号，请从挂号记录页重新进入。')
  }
  detail.value = await getRegistrationDetail(id)
}

async function retry() {
  loading.value = true
  error.value = false
  try {
    await loadDetail()
    loading.value = false
  } catch (err) {
    errorMessage.value = err.message || '获取挂号详情时出错，请重试。'
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await loadDetail()
    loading.value = false
  } catch (err) {
    errorMessage.value = err.message || '获取挂号详情时出错，请重试。'
    loading.value = false
    error.value = true
  }
})
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; gap: var(--gap-md); }

.detail-grid { display: grid; grid-template-columns: 1fr 1fr; gap: var(--gap-md); }
@media(max-width:640px) { .detail-grid { grid-template-columns: 1fr; } }
.detail-field { padding: 10px 0; }
.detail-field .label { font-size: 12px; color: var(--muted); margin-bottom: 4px; }
.detail-field .value { font-size: 15px; font-weight: 500; }
.detail-field .value.price { color: var(--accent); font-weight: 600; }

.status-hero { display: flex; align-items: center; gap: var(--gap-lg); flex-wrap: wrap; }
.status-hero .queue-badge { width: 88px; height: 88px; border-radius: 50%; background: var(--fg-soft); border: 2px solid var(--border); display: grid; place-items: center; font-size: 28px; font-weight: 700; flex-shrink: 0; }

.timeline { position: relative; padding-left: 24px; }
.timeline::before { content: ''; position: absolute; left: 7px; top: 8px; bottom: 8px; width: 2px; background: var(--border); }
.timeline-item { position: relative; padding-bottom: 20px; }
.timeline-item:last-child { padding-bottom: 0; }
.timeline-item .dot { position: absolute; left: -20px; top: 4px; width: 14px; height: 14px; border-radius: 50%; background: var(--border); }
.timeline-item.done .dot { background: var(--success); border: 2px solid var(--success-soft); }
.timeline-item.active .dot { background: var(--accent); border: 2px solid var(--accent-soft); box-shadow: 0 0 0 3px var(--accent-soft); }
.timeline-item .tl-label { font-size: 14px; }
.timeline-item .tl-time { font-size: 12px; color: var(--muted); margin-top: 2px; }
.timeline-item.done .tl-label { color: var(--muted); }
.timeline-item.active .tl-label { font-weight: 500; }

.actions-row { display: flex; gap: var(--gap-sm); flex-wrap: wrap; justify-content: center; }
</style>
