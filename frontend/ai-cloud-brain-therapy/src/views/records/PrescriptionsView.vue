<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <div class="fade-in">
        <p class="eyebrow">处方记录</p>
        <h1 class="h2">处方记录</h1>
        <p class="lead">查看您的处方信息和用药提醒。</p>
      </div>

      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载处方记录…</p>
      </div>

      <template v-else>
        <div v-for="rx in prescriptions" :key="rx.id" class="card fade-in">
          <div class="row-between" style="margin-bottom:var(--gap-md);">
            <div>
              <h2 class="h3" style="font-size:16px;">处方 #{{ rx.no }}</h2>
              <p style="font-size:13px;color:var(--muted);margin-top:4px;">{{ rx.dept }} · {{ rx.doctor }} · {{ rx.date }}</p>
            </div>
            <span class="badge" :class="statusClass(rx.status)">{{ rx.statusLabel }}</span>
          </div>

          <div class="rx-meds">
            <div v-for="med in rx.medications" :key="med.name" class="med-item">
              <div class="med-name">{{ med.name }}</div>
              <div class="med-detail">{{ med.dosage }} · {{ med.frequency }}</div>
            </div>
          </div>

          <div style="margin-top:var(--gap-sm);font-size:12px;color:var(--muted);display:flex;gap:var(--gap-md);flex-wrap:wrap;">
            <span class="badge-neutral" style="padding:2px 8px;">AI 审核通过</span>
            <span v-if="rx.status === 'pending'">剩余 {{ rx.remaining }} 天</span>
          </div>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const prescriptions = ref([
  { id: 1, no: 'RX20260616001', dept: '呼吸内科', doctor: '李敏', date: '2026-06-16', status: 'pending', statusLabel: '待取药', remaining: 2, medications: [
    { name: '硝苯地平缓释片', dosage: '30mg', frequency: '每日一次 · 口服' },
    { name: '阿莫西林胶囊', dosage: '0.5g', frequency: '每日三次 · 口服' },
    { name: '氨溴索片', dosage: '30mg', frequency: '每日两次 · 口服' },
  ]},
  { id: 2, no: 'RX20260603002', dept: '心血管内科', doctor: '赵强', date: '2026-06-03', status: 'done', statusLabel: '已完成', remaining: 0, medications: [
    { name: '硝苯地平缓释片', dosage: '30mg', frequency: '每日一次 · 口服' },
  ]},
])

function statusClass(status) {
  return status === 'pending' ? 'badge-warn' : 'badge-success'
}

onMounted(() => { setTimeout(() => { loading.value = false }, 600) })
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; }
.rx-meds { display: flex; flex-direction: column; gap: var(--gap-sm); }
.med-item { padding: 10px; background: var(--bg); border-radius: var(--radius); }
.med-name { font-size: 13px; font-weight: 600; }
.med-detail { font-size: 12px; color: var(--muted); margin-top: 2px; }
</style>
