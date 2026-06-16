<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="patient-search" class="visually-hidden">搜索患者</label>
          <input id="patient-search" type="text" class="search-input" v-model="searchQuery" placeholder="搜索患者姓名或主诉…" />
        </div>
        <select class="form-control filter-select" v-model="riskFilter">
          <option value="all">全部风险</option>
          <option value="high">高风险</option>
          <option value="mid">中风险</option>
          <option value="low">低风险</option>
        </select>
        <select class="form-control filter-select" v-model="statusFilter">
          <option value="all">全部状态</option>
          <option value="wait">待诊</option>
          <option value="treating">就诊中</option>
          <option value="done">已完成</option>
        </select>
        <span class="patient-count">共 {{ filteredPatients.length }} 位患者</span>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="state-box">
        <div class="spinner"></div>
        <h3>加载中...</h3>
        <p>正在获取今日挂号患者列表</p>
      </div>

      <!-- Empty -->
      <div v-else-if="filteredPatients.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="3" y="2" width="18" height="20" rx="2"/><path d="M9 10h6"/><path d="M9 14h6"/><path d="M9 18h3"/></svg>
        <h3>暂无匹配患者</h3>
        <p>尝试调整筛选条件</p>
        <button class="btn btn-primary mt-md" @click="resetFilters">重置筛选</button>
      </div>

      <!-- Table -->
      <div v-else class="table-wrapper">
        <table>
          <caption class="visually-hidden">今日挂号患者列表</caption>
          <thead>
            <tr>
              <th>排队号</th>
              <th>患者姓名</th>
              <th>年龄</th>
              <th>性别</th>
              <th>主诉摘要</th>
              <th>风险等级</th>
              <th>就诊状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="p in filteredPatients" :key="p.id" :class="'patient-row'">
              <td><strong>{{ p.queNo }}</strong></td>
              <td><strong>{{ p.name }}</strong></td>
              <td>{{ p.age }}</td>
              <td>{{ p.gender }}</td>
              <td class="complaint-cell truncate">{{ p.complaint }}</td>
              <td><span :class="['badge', 'risk-' + p.risk]">{{ riskText(p.risk) }}</span></td>
              <td><span class="status-tag" :class="p.status">{{ statusText(p.status) }}</span></td>
              <td>
                <div class="table-actions">
                  <router-link :to="'/patient-detail?id=' + p.id" class="btn btn-sm btn-ghost">详情</router-link>
                  <router-link v-if="p.status === 'wait'" :to="'/consultation-record?patientId=' + p.id" class="btn btn-sm btn-primary">开始问诊</router-link>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'

const loading = ref(true)
const searchQuery = ref('')
const riskFilter = ref('all')
const statusFilter = ref('all')

const allPatients = [
  { id: 1, name: '王建国', age: 67, gender: '男', complaint: '突发性头痛伴呕吐 2 小时', risk: 'high', queNo: '01', status: 'wait' },
  { id: 2, name: '李秀英', age: 52, gender: '女', complaint: '右侧肢体麻木 3 天', risk: 'mid', queNo: '02', status: 'wait' },
  { id: 3, name: '陈志强', age: 43, gender: '男', complaint: '反复头晕 1 周', risk: 'low', queNo: '03', status: 'treating' },
  { id: 4, name: '赵丽华', age: 35, gender: '女', complaint: '睡眠障碍 2 月', risk: 'low', queNo: '04', status: 'done' },
  { id: 5, name: '刘伟', age: 58, gender: '男', complaint: '面部麻木、口角歪斜 4h', risk: 'high', queNo: '05', status: 'wait' },
  { id: 6, name: '孙晓梅', age: 28, gender: '女', complaint: '偏头痛 3 天', risk: 'low', queNo: '06', status: 'done' },
  { id: 7, name: '周建国', age: 71, gender: '男', complaint: '行走不稳伴言语不清 1 天', risk: 'high', queNo: '07', status: 'wait' },
  { id: 8, name: '吴芳', age: 45, gender: '女', complaint: '颈后部疼痛 2 周', risk: 'low', queNo: '08', status: 'treating' },
]

const filteredPatients = computed(() => {
  return allPatients.filter(p => {
    if (searchQuery.value && !p.name.includes(searchQuery.value) && !p.complaint.includes(searchQuery.value)) return false
    if (riskFilter.value !== 'all' && p.risk !== riskFilter.value) return false
    if (statusFilter.value !== 'all' && p.status !== statusFilter.value) return false
    return true
  })
})

function riskText(r) { return { high: '高风险', mid: '中风险', low: '低风险' }[r] || '' }
function statusText(s) { return { wait: '待诊', treating: '就诊中', done: '已完成' }[s] || '' }
function resetFilters() { searchQuery.value = ''; riskFilter.value = 'all'; statusFilter.value = 'all' }

onMounted(() => { setTimeout(() => { loading.value = false }, 600) })
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); transition: border-color 0.15s; }
.search-input:focus { border-color: var(--accent); }
.filter-select { width: auto; min-width: 100px; padding: 7px 28px 7px 10px; font-size: 13px; }
.patient-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.patient-row td { transition: background 0.15s; }
.table-actions { display: flex; gap: 6px; }
.complaint-cell { max-width: 200px; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
</style>
