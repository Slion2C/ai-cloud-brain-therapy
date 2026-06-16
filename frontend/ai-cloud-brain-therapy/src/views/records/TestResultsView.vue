<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <div class="fade-in">
        <p class="eyebrow">检查结果</p>
        <h1 class="h2">检查结果</h1>
        <p class="lead">查看您的检验检查报告。</p>
      </div>

      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载检查结果…</p>
      </div>

      <template v-else>
        <div v-for="report in reports" :key="report.id" class="card fade-in">
          <div class="row-between" style="margin-bottom:var(--gap-md);">
            <div>
              <h2 class="h3" style="font-size:16px;">{{ report.name }}</h2>
              <p style="font-size:13px;color:var(--muted);margin-top:4px;">{{ report.date }} · {{ report.dept }}</p>
            </div>
            <span class="badge" :class="report.abnormal ? 'badge-warn' : 'badge-success'">
              {{ report.abnormal ? '有异常指标' : '正常' }}
            </span>
          </div>

          <div class="test-items">
            <div v-for="item in report.items" :key="item.name" class="test-item" :class="{ abnormal: item.flag }">
              <span class="ti-name">{{ item.name }}</span>
              <span class="ti-value" :class="{ 'abnormal-value': item.flag }">
                {{ item.value }}
                <span v-if="item.flag" class="flag">{{ item.flag }}</span>
              </span>
              <span class="ti-range">{{ item.range }}</span>
            </div>
          </div>

          <div v-if="report.note" style="margin-top:var(--gap-sm);padding:10px;background:var(--accent-bg);border-radius:var(--radius);font-size:13px;color:var(--fg);">
            {{ report.note }}
          </div>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const reports = ref([
  { id: 1, name: '血常规', dept: '呼吸内科', date: '2026-06-16', abnormal: true, note: 'WBC 和 CRP 偏高，提示可能存在细菌感染，建议结合临床判断。', items: [
    { name: '白细胞计数 (WBC)', value: '11.2', flag: '↑', range: '3.5-9.5 ×10⁹/L' },
    { name: '红细胞计数 (RBC)', value: '4.8', flag: '', range: '4.3-5.8 ×10¹²/L' },
    { name: '血红蛋白 (HGB)', value: '145', flag: '', range: '130-175 g/L' },
    { name: '血小板 (PLT)', value: '220', flag: '', range: '125-350 ×10⁹/L' },
    { name: 'C 反应蛋白 (CRP)', value: '18', flag: '↑', range: '&lt;5 mg/L' },
  ]},
  { id: 2, name: '生化全套', dept: '心血管内科', date: '2026-06-03', abnormal: false, items: [
    { name: '谷丙转氨酶 (ALT)', value: '22', flag: '', range: '10-40 U/L' },
    { name: '肌酐 (Cr)', value: '78', flag: '', range: '44-104 μmol/L' },
    { name: '血糖 (GLU)', value: '5.2', flag: '', range: '3.9-6.1 mmol/L' },
    { name: '总胆固醇 (TC)', value: '4.5', flag: '', range: '2.8-5.2 mmol/L' },
  ]},
])

onMounted(() => { setTimeout(() => { loading.value = false }, 600) })
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; }
.test-items { display: flex; flex-direction: column; gap: 0; }
.test-item { display: flex; align-items: center; padding: 10px 0; border-bottom: 1px solid var(--border); gap: var(--gap-md); }
.test-item:last-child { border-bottom: 0; }
.test-item.abnormal { background: var(--danger-soft); margin: 0 -24px; padding: 10px 24px; }
.ti-name { flex: 1; font-size: 14px; }
.ti-value { font-size: 14px; font-weight: 600; min-width: 60px; text-align: right; font-family: var(--font-mono); }
.ti-value.abnormal-value { color: var(--danger); }
.flag { font-size: 12px; color: var(--danger); }
.ti-range { font-size: 12px; color: var(--muted); min-width: 100px; text-align: right; }
</style>
