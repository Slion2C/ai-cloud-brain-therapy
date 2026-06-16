<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <div class="fade-in">
        <p class="eyebrow">挂号记录</p>
        <h1 class="h2">挂号记录</h1>
        <p class="lead">查看您所有挂号和就诊记录。</p>
      </div>

      <!-- 加载 -->
      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载挂号记录…</p>
      </div>

      <!-- 记录列表 -->
      <div v-else class="stack" style="gap: var(--gap-md);">
        <div class="card fade-in">
          <div class="tab-bar">
            <div class="tab" :class="{ active: activeTab === 'all' }" @click="activeTab = 'all'">全部</div>
            <div class="tab" :class="{ active: activeTab === 'pending' }" @click="activeTab = 'pending'">待就诊</div>
            <div class="tab" :class="{ active: activeTab === 'done' }" @click="activeTab = 'done'">已完成</div>
            <div class="tab" :class="{ active: activeTab === 'cancelled' }" @click="activeTab = 'cancelled'">已取消</div>
          </div>
        </div>

        <div v-if="filteredRecords.length === 0" class="card empty-state" style="padding: 48px 24px;">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" style="width:48px;height:48px;margin:0 auto 16px;color:var(--border);">
            <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/>
          </svg>
          <p>暂无挂号记录</p>
        </div>

        <div v-for="rec in filteredRecords" :key="rec.id" class="card fade-in visit-item" @click="goDetail(rec)" style="cursor:pointer;">
          <div class="vi-date">
            <div class="day">{{ rec.day }}</div>
            <div class="month">{{ rec.month }}</div>
          </div>
          <div class="vi-info">
            <div class="vi-dept">{{ rec.dept }} · {{ rec.doctor }}</div>
            <div class="vi-doc">{{ rec.time }} · {{ rec.location }}</div>
          </div>
          <div class="vi-status">
            <span class="badge" :class="statusClass(rec.status)">{{ rec.statusLabel }}</span>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const loading = ref(true)
const activeTab = ref('all')

const records = ref([
  { id: 1, dept: '呼吸内科', doctor: '李敏 副主任医师', day: '16', month: '06月', time: '10:00', location: '3 楼 305', status: 'pending', statusLabel: '待就诊' },
  { id: 2, dept: '消化内科', doctor: '陈建国 主任医师', day: '10', month: '06月', time: '09:30', location: '2 楼 208', status: 'done', statusLabel: '已完成' },
  { id: 3, dept: '心血管内科', doctor: '赵强 主治医师', day: '03', month: '06月', time: '14:00', location: '3 楼 310', status: 'done', statusLabel: '已完成' },
  { id: 4, dept: '呼吸内科', doctor: '张明华 主任医师', day: '25', month: '05月', time: '08:30', location: '3 楼 302', status: 'done', statusLabel: '已完成' },
  { id: 5, dept: '神经内科', doctor: '周伟 主治医师', day: '15', month: '05月', time: '10:00', location: '4 楼 405', status: 'cancelled', statusLabel: '已取消' },
])

const filteredRecords = computed(() => {
  if (activeTab.value === 'all') return records.value
  return records.value.filter(r => r.status === activeTab.value)
})

function statusClass(status) {
  const map = { pending: 'badge-accent', done: 'badge-success', cancelled: 'badge-neutral' }
  return map[status] || 'badge-neutral'
}

function goDetail(rec) {
  if (rec.status === 'pending') {
    router.push('/registration/detail')
  }
}

onMounted(() => {
  setTimeout(() => { loading.value = false }, 600)
})
</script>

<style scoped>
.state-container { text-align: center; padding: 40px 0; display: flex; flex-direction: column; align-items: center; }

.tab-bar { display: flex; gap: 0; }
.tab { padding: 10px 16px; font-size: 14px; color: var(--muted); cursor: pointer; border-bottom: 2px solid transparent; transition: all 0.15s; }
.tab:hover { color: var(--fg); }
.tab.active { color: var(--accent); border-bottom-color: var(--accent); font-weight: 600; }

.visit-item { display: flex; align-items: center; gap: var(--gap-md); }
.visit-item .vi-date { text-align: center; flex-shrink: 0; }
.visit-item .vi-date .day { font-size: 20px; font-weight: 700; font-family: var(--font-mono); }
.visit-item .vi-date .month { font-size: 11px; color: var(--muted); }
.visit-item .vi-info { flex: 1; }
.visit-item .vi-info .vi-dept { font-size: 14px; font-weight: 500; }
.visit-item .vi-info .vi-doc { font-size: 13px; color: var(--muted); margin-top: 2px; }
.visit-item .vi-status { flex-shrink: 0; }
</style>
