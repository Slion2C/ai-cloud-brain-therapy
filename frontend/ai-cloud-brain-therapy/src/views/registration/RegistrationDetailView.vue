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
        <p class="lead" style="max-width:400px;margin:0 auto 20px;">获取挂号详情时出错，请重试。</p>
        <button class="btn btn-primary" @click="retry">重新加载</button>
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
          <h1 class="h1">挂号成功</h1>
        </div>

        <!-- 状态 -->
        <div class="card fade-in">
          <div class="status-hero">
            <div class="queue-badge num">A023</div>
            <div>
              <h2 class="h3" style="margin-bottom:4px">呼吸内科 · 李敏医生</h2>
              <p style="color:var(--muted);font-size:14px">
                挂号编号：<span class="num">REG202606160023</span>
              </p>
              <span class="badge badge-accent" style="margin-top:6px">待就诊</span>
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
          <router-link to="/" class="btn btn-ghost">返回首页</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const error = ref(false)

const detailFields = [
  { label: '就诊日期', value: '2026 年 6 月 16 日' },
  { label: '就诊时间', value: '10:00 - 10:30' },
  { label: '就诊科室', value: '呼吸内科' },
  { label: '就诊医生', value: '李敏 副主任医师' },
  { label: '就诊楼层', value: '门诊楼 3 层 · 呼吸内科诊区' },
  { label: '诊室', value: '3 楼 305 诊室' },
  { label: '挂号费', value: '¥20.00', highlight: true },
  { label: '支付状态', value: '已支付', badge: true },
]

const timeline = [
  { status: 'done', label: '挂号提交', time: '09:15' },
  { status: 'done', label: '支付完成', time: '09:16' },
  { status: 'active', label: '排队候诊 · 当前前面还有 3 位', time: '预计等待 25 分钟' },
  { status: '', label: '就诊中', time: '' },
  { status: '', label: '就诊完成', time: '' },
]

function retry() {
  loading.value = true
  error.value = false
  setTimeout(() => { loading.value = false }, 800)
}

onMounted(() => {
  setTimeout(() => { loading.value = false }, 800)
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
