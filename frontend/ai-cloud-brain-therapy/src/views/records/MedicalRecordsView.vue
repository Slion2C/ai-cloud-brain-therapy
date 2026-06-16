<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <div class="fade-in">
        <p class="eyebrow">电子病历</p>
        <h1 class="h2">电子病历</h1>
        <p class="lead">查看您的历次就诊病历记录。</p>
      </div>

      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载病历记录…</p>
      </div>

      <template v-else>
        <div v-for="rec in records" :key="rec.id" class="card fade-in" style="cursor:pointer;">
          <div class="row-between" style="margin-bottom:var(--gap-sm);">
            <h2 class="h3" style="display:flex;align-items:center;gap:8px;font-size:16px;">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg>
              {{ rec.dept }} · {{ rec.doctor }}
            </h2>
            <span class="meta" style="font-size:12px;">{{ rec.date }}</span>
          </div>
          <div class="record-details">
            <div class="rd-row"><span class="rd-label">主诉</span><span>{{ rec.chiefComplaint }}</span></div>
            <div class="rd-row"><span class="rd-label">诊断</span><span>{{ rec.diagnosis }}</span></div>
            <div class="rd-row"><span class="rd-label">治疗意见</span><span>{{ rec.treatment }}</span></div>
          </div>
          <div style="margin-top:var(--gap-sm);display:flex;gap:var(--gap-sm);flex-wrap:wrap;">
            <span class="badge badge-success">医生已确认</span>
            <span v-if="rec.aiGenerated" class="badge badge-accent" style="font-size:11px;">AI 辅助生成</span>
          </div>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const records = ref([
  { id: 1, dept: '呼吸内科', doctor: '李敏 副主任医师', date: '2026-06-16', chiefComplaint: '咳嗽、咳痰伴发热 3 天', diagnosis: '急性上呼吸道感染', treatment: '口服抗生素，对症支持治疗，随诊', aiGenerated: true },
  { id: 2, dept: '消化内科', doctor: '陈建国 主任医师', date: '2026-06-10', chiefComplaint: '上腹部隐痛 1 周', diagnosis: '慢性胃炎', treatment: '口服抑酸药物，注意饮食，定期复查', aiGenerated: true },
  { id: 3, dept: '心血管内科', doctor: '赵强 主治医师', date: '2026-06-03', chiefComplaint: '头晕、心悸 2 天', diagnosis: '高血压 1 级', treatment: '口服降压药物，低盐饮食，监测血压', aiGenerated: false },
])

onMounted(() => { setTimeout(() => { loading.value = false }, 600) })
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; }
.record-details { display: flex; flex-direction: column; gap: 8px; }
.rd-row { display: flex; gap: var(--gap-sm); font-size: 14px; }
.rd-label { color: var(--muted); flex-shrink: 0; width: 64px; font-weight: 500; }
</style>
