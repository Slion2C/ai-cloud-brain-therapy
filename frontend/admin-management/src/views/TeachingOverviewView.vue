<template>
  <div>
    <div class="content-header fade-in">
      <h2>教学总览</h2>
      <p>实训案例由医生工作站的带教医生编写和发布，这里负责监督发布状态、隐私确认和学生作答进度。</p>
    </div>

    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon style="margin-bottom:14px" />

    <section v-loading="loading" class="teaching-kpis" aria-label="实训关键指标">
      <article v-for="item in kpis" :key="item.label" class="teaching-kpi">
        <span>{{ item.label }}</span>
        <strong>{{ item.value }}</strong>
        <small>{{ item.note }}</small>
      </article>
    </section>

    <div class="section-card">
      <div class="panel-heading">
        <div>
          <h3>研究数据导出</h3>
          <p>导出全部作答记录（学生登录账号、案例、每阶段得分与耗时），不含学生真实身份。导出操作会记入审计日志。</p>
        </div>
        <el-button type="primary" :loading="exporting" @click="exportCsv">导出 CSV</el-button>
      </div>
      <div class="quick-links">
        <router-link to="/teaching/cases">查看案例 →</router-link>
        <router-link to="/teaching/invites">管理场次与邀请码 →</router-link>
        <router-link to="/teaching/students">查看学生 →</router-link>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { downloadTrainingCsv, useTrainingOverview } from '@/composables/useTraining'

const { overview, loading, fetchOverview } = useTrainingOverview()
const error = ref('')
const exporting = ref(false)

const count = (map: Record<string, number> | undefined, key: string) => map?.[key] ?? 0

const kpis = computed(() => {
  const o = overview.value
  if (!o) return []
  return [
    { label: '已发布案例', value: count(o.casesByStatus, 'PUBLISHED'), note: `草稿 ${count(o.casesByStatus, 'DRAFT')} · 已下线 ${count(o.casesByStatus, 'RETIRED')}` },
    { label: '待隐私确认草稿', value: o.draftsAwaitingPrivacy, note: '发布前须由带教医生确认已脱敏' },
    { label: '案例类型', value: `${count(o.casesByType, 'EXAM_FINDINGS')} / ${count(o.casesByType, 'STAGED')}`, note: '单检查判读 / 分阶段虚拟病人' },
    { label: '学生账号', value: o.students, note: `启用 ${o.enabledStudents}` },
    { label: '作答', value: `${o.attemptsSubmitted} / ${o.attemptsStarted}`, note: '已提交 / 已开始' },
    { label: '近 7 天提交', value: o.submittedLast7Days, note: `有效邀请码 ${o.activeInvites} 个` },
  ]
})

onMounted(async () => {
  try { await fetchOverview() } catch (e) { error.value = (e as Error).message || '实训总览加载失败' }
})

async function exportCsv() {
  exporting.value = true
  try {
    await downloadTrainingCsv()
    ElMessage.success('已开始下载')
  } catch (e) { ElMessage.error((e as Error).message || '导出失败') } finally { exporting.value = false }
}
</script>

<style scoped>
.teaching-kpis { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 13px; margin-bottom: 18px; min-height: 90px; }
.teaching-kpi { display: flex; flex-direction: column; gap: 8px; padding: 16px 18px; border: 1px solid var(--border); border-radius: 10px; background: var(--surface); }
.teaching-kpi span { color: var(--muted); font-size: 12px; }
.teaching-kpi strong { font-size: 26px; line-height: 1; }
.teaching-kpi small { color: var(--muted); font-size: 11px; }
.panel-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding: 18px 20px; border-bottom: 1px solid var(--border); }
.panel-heading h3 { font-size: 15px; }
.panel-heading p { margin-top: 6px; color: var(--muted); font-size: 12px; }
.quick-links { display: flex; gap: 20px; padding: 14px 20px; flex-wrap: wrap; }
.quick-links a { color: var(--accent); font-size: 13px; }
@media (max-width: 900px) { .teaching-kpis { grid-template-columns: repeat(2, 1fr); } .panel-heading { flex-direction: column; } }
</style>
