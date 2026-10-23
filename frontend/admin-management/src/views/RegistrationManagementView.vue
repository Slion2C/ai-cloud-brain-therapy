<template>
  <div class="registration-page">
    <div class="page-intro">
      <div><span class="eyebrow">门诊运营</span><h2>挂号与候诊</h2><p>按真实挂号记录管理签到、叫号和异常队列，所有状态变化都会留下管理员审计。</p></div>
      <el-button :loading="loading" @click="load">刷新队列</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div class="filters">
      <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" />
      <el-input v-model="keyword" clearable placeholder="患者姓名 / 挂号号 / 队列号" @keyup.enter="load" />
      <el-select v-model="status" clearable placeholder="全部状态"><el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" /></el-select>
      <el-button type="primary" @click="load">应用筛选</el-button>
    </div>
    <div class="metrics" v-loading="loadingSummary">
      <div v-for="metric in metricItems" :key="metric.key" class="metric"><span>{{ metric.label }}</span><strong>{{ summary?.[metric.key] ?? '—' }}</strong></div>
    </div>
    <section class="table-panel" v-loading="loading">
      <div class="panel-head"><div><h3>候诊队列</h3><span>共 {{ total }} 条记录，更新时间 {{ updatedAt || '—' }}</span></div><el-button plain @click="exportCsv">导出当前队列</el-button></div>
      <el-table :data="items" stripe empty-text="当前筛选范围暂无挂号记录">
        <el-table-column prop="queueNo" label="队列号" width="90" />
        <el-table-column label="患者" min-width="150"><template #default="{ row }"><strong>{{ row.patientName }}</strong><small>{{ row.registrationNo }}</small></template></el-table-column>
        <el-table-column prop="departmentName" label="科室" width="120" />
        <el-table-column prop="doctorName" label="医生" width="110" />
        <el-table-column prop="timeSlot" label="预约时段" width="130" />
        <el-table-column label="状态" width="110"><template #default="{ row }"><el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" fixed="right" width="220"><template #default="{ row }"><el-button v-if="row.status === 'PENDING'" size="small" type="primary" @click="action(row, 'CHECK_IN')">签到</el-button><el-button v-if="row.status === 'PENDING'" size="small" @click="action(row, 'CALL')">叫号</el-button><el-dropdown v-if="['PENDING','CHECKED_IN','IN_PROGRESS'].includes(row.status)" @command="(command: string) => action(row, command)"><el-button size="small">更多</el-button><template #dropdown><el-dropdown-menu><el-dropdown-item v-if="['PENDING','CHECKED_IN'].includes(row.status)" command="SKIP">跳过候诊</el-dropdown-item><el-dropdown-item command="NO_SHOW">标记爽约</el-dropdown-item><el-dropdown-item command="CANCEL">取消挂号</el-dropdown-item></el-dropdown-menu></template></el-dropdown></template></el-table-column>
      </el-table>
      <el-pagination v-model:current-page="page" v-model:page-size="pageSize" :total="total" layout="prev, pager, next, sizes" :page-sizes="[20, 50, 100]" @change="load" />
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { get, post } from '@/api/client'
import { apiBaseUrl } from '@/config'

type Row = { registrationId:number; registrationNo:string; patientName:string; departmentName:string; doctorName:string; queueNo:string; timeSlot:string; status:string }
	type Summary = { total:number; pending:number; checkedIn:number; inProgress:number; completed:number; cancelled:number; noShow:number; skipped:number }
const items = ref<Row[]>([]), summary = ref<Summary>(), total = ref(0), page = ref(1), pageSize = ref(20), loading = ref(false), loadingSummary = ref(false), error = ref(''), updatedAt = ref('')
const dateRange = ref<string[]>([]), keyword = ref(''), status = ref('')
	const statuses = [{ value:'PENDING', label:'待签到' }, { value:'CHECKED_IN', label:'已签到' }, { value:'IN_PROGRESS', label:'就诊中' }, { value:'COMPLETED', label:'已完成' }, { value:'CANCELLED', label:'已取消' }, { value:'NO_SHOW', label:'爽约' }, { value:'SKIPPED', label:'已跳过' }]
	const metricItems = [{ key:'total', label:'预约量' }, { key:'pending', label:'候诊中' }, { key:'checkedIn', label:'已签到' }, { key:'inProgress', label:'就诊中' }, { key:'completed', label:'已完成' }, { key:'skipped', label:'已跳过' }, { key:'cancelled', label:'已取消' }, { key:'noShow', label:'爽约' }] as const
const query = computed(() => { const p = new URLSearchParams(); if (dateRange.value[0]) p.set('dateFrom', dateRange.value[0]); if (dateRange.value[1]) p.set('dateTo', dateRange.value[1]); if (status.value) p.set('status', status.value); if (keyword.value.trim()) p.set('keyword', keyword.value.trim()); return p.toString() })
async function load() { loading.value = true; loadingSummary.value = true; error.value = ''; try { const suffix = query.value ? `?${query.value}&` : '?'; const [pageRes, summaryRes] = await Promise.all([get<any>(`/api/admin/registrations${suffix}page=${page.value}&pageSize=${pageSize.value}`), get<any>(`/api/admin/registrations/queue-summary${query.value ? `?${query.value}` : ''}`)]); items.value = pageRes.items ?? pageRes.data?.items ?? []; total.value = pageRes.total ?? pageRes.data?.total ?? 0; summary.value = summaryRes.data ?? summaryRes; updatedAt.value = new Date().toLocaleString('zh-CN') } catch (e) { error.value = (e as Error).message || '队列加载失败' } finally { loading.value = false; loadingSummary.value = false } }
	async function action(row: Row, actionName: string) { const reason = ['CANCEL','NO_SHOW','SKIP'].includes(actionName) ? await askReason(actionName) : ''; if (reason === null) return; try { await post(`/api/admin/registrations/${row.registrationId}/action`, { action: actionName, reason }); ElMessage.success('状态已更新'); await load() } catch (e) { ElMessage.error((e as Error).message || '操作失败') } }
	async function askReason(actionName: string) { try { const labels: Record<string, string> = { NO_SHOW:'爽约', SKIP:'跳过候诊', CANCEL:'取消' }; const result = await ElMessageBox.prompt(`请填写${labels[actionName] ?? '操作'}原因`, '操作原因', { inputPlaceholder:'原因将写入管理员审计', inputValidator: value => value.trim() ? true : '原因不能为空' }); return result.value } catch { return null } }
	function statusLabel(value: string) { return statuses.find(item => item.value === value)?.label ?? value }
	function statusType(value: string) { return value === 'COMPLETED' ? 'success' : value === 'CANCELLED' || value === 'NO_SHOW' || value === 'SKIPPED' ? 'info' : value === 'IN_PROGRESS' ? 'warning' : '' }
async function exportCsv() { const token = localStorage.getItem('adminToken'); const params = query.value ? `?${query.value}&module=registrations&format=csv` : '?module=registrations&format=csv'; const response = await fetch(`${apiBaseUrl}/api/admin/analytics/export${params}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} }); if (!response.ok) { ElMessage.error('导出失败'); return } const blob = await response.blob(); const url = URL.createObjectURL(blob); const anchor = document.createElement('a'); anchor.href = url; anchor.download = `registrations-${new Date().toISOString().slice(0,10)}.csv`; anchor.click(); URL.revokeObjectURL(url) }
onMounted(load)
</script>

<style scoped>
.registration-page { display:flex; flex-direction:column; gap:16px; }.page-intro,.panel-head { display:flex; justify-content:space-between; align-items:flex-start; gap:16px; }.eyebrow { color:var(--accent); font-size:11px; font-weight:700; letter-spacing:.08em; }.page-intro h2 { margin:5px 0; font-size:23px; }.page-intro p,.panel-head span { color:var(--muted); font-size:12px; }.filters { display:flex; flex-wrap:wrap; gap:10px; padding:12px; background:var(--surface); border:1px solid var(--border); border-radius:8px; }.filters .el-input { width:240px; }.filters .el-select { width:140px; }.metrics { display:grid; grid-template-columns:repeat(6,minmax(110px,1fr)); gap:10px; }.metric { padding:14px 16px; background:var(--surface); border:1px solid var(--border); border-radius:8px; }.metric span { display:block; color:var(--muted); font-size:11px; }.metric strong { display:block; margin-top:7px; font-size:24px; color:var(--fg); }.table-panel { padding:16px; background:var(--surface); border:1px solid var(--border); border-radius:8px; }.panel-head h3 { margin:0 0 4px; font-size:16px; }.panel-head span { font-size:11px; }.el-table small { display:block; color:var(--muted); font-size:10px; margin-top:3px; }.el-pagination { justify-content:flex-end; margin-top:14px; }@media(max-width:900px){.metrics{grid-template-columns:repeat(3,1fr)}}@media(max-width:600px){.page-intro{flex-direction:column}.filters .el-input,.filters .el-select{width:100%}.metrics{grid-template-columns:repeat(2,1fr)}.table-panel{padding:10px;overflow:auto}}
</style>
