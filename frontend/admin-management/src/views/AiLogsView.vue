<template>
  <div>
    <div class="content-header fade-in">
      <h2>AI 调用日志</h2>
      <p>查看 AI 服务调用记录、失败原因与 Mock 使用情况</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索请求摘要…" />
        </div>
        <select class="form-control filter-select" v-model="moduleFilter">
          <option value="all">全部模块</option>
          <option v-for="m in modules" :key="m" :value="m">{{ m }}</option>
        </select>
        <select class="form-control filter-select" v-model="statusFilter">
          <option value="all">全部状态</option>
          <option value="success">成功</option>
          <option value="failed">失败</option>
        </select>
        <select class="form-control filter-select" v-model="mockFilter">
          <option value="all">全部模式</option>
          <option value="false">真实调用</option>
          <option value="true">Mock 调用</option>
        </select>
        <span class="record-count">共 {{ filteredLogs.length }} 条日志</span>
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>日志 ID</th>
              <th>调用模块</th>
              <th>用户角色</th>
              <th style="min-width:200px;">请求摘要</th>
              <th>响应状态</th>
              <th>耗时</th>
              <th>Mock</th>
              <th>错误信息</th>
              <th>调用时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="log in filteredLogs" :key="log.id">
              <td>{{ log.id }}</td>
              <td><span class="badge badge-info">{{ log.module || '-' }}</span></td>
              <td>{{ log.role }}</td>
              <td class="truncate" :title="log.summary || ''" style="max-width:240px;">{{ log.summary || '' }}</td>
              <td>
                <span class="status-tag" :class="log.status === 'success' ? 'active' : 'disabled'">
                  {{ log.status === 'success' ? '成功' : '失败' }}
                </span>
              </td>
              <td>{{ log.duration }}</td>
              <td>
                <span class="badge" :class="log.isMock ? 'badge-warning' : 'badge-neutral'">
                  {{ log.isMock ? 'Mock' : '真实' }}
                </span>
              </td>
              <td class="truncate" :title="log.error" style="max-width:180px;">
                <span v-if="log.error !== '-'" style="color:var(--danger);">{{ log.error }}</span>
                <span v-else style="color:var(--muted);">-</span>
              </td>
              <td style="white-space:nowrap;">{{ log.time }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockAiLogs } from '@/data/mockData'

const searchQuery = ref('')
const moduleFilter = ref('all')
const statusFilter = ref('all')
const mockFilter = ref('all')

const modules = computed(() => [...new Set(mockAiLogs.map(l => l.module))])

const filteredLogs = computed(() => {
  return mockAiLogs.filter(log => {
    if (searchQuery.value && !(log.summary || '').includes(searchQuery.value)) return false
    if (moduleFilter.value !== 'all' && (log.module || '') !== moduleFilter.value) return false
    if (statusFilter.value !== 'all' && log.status !== statusFilter.value) return false
    if (mockFilter.value !== 'all' && String(log.isMock) !== mockFilter.value) return false
    return true
  })
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 110px; padding: 7px 28px 7px 10px; font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
