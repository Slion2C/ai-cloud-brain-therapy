<template>
  <div>
    <div class="content-header fade-in">
      <h2>知识库管理</h2>
      <p>管理 AI 知识库文档、分类与向量化状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <input type="text" class="search-input" v-model="searchQuery" placeholder="搜索文件名…" />
        </div>
        <select class="form-control filter-select" v-model="catFilter">
          <option value="all">全部分类</option>
          <option v-for="c in categories" :key="c" :value="c">{{ c }}</option>
        </select>
        <span class="record-count">共 {{ filteredDocs.length }} 个文档</span>
        <button class="btn btn-primary btn-sm" @click="triggerUpload">+ 上传文档</button>
        <input type="file" ref="fileInput" style="display:none" accept=".pdf,.docx,.txt,.xlsx" @change="handleUpload" />
      </div>

      <div class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>文档 ID</th>
              <th>文件名</th>
              <th>分类</th>
              <th>上传时间</th>
              <th>分片状态</th>
              <th>向量化状态</th>
              <th>启用状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="doc in filteredDocs" :key="doc.id">
              <td>{{ doc.id }}</td>
              <td class="truncate" :title="doc.name" style="max-width:280px;"><strong>{{ doc.name }}</strong></td>
              <td><span class="badge badge-accent">{{ doc.category }}</span></td>
              <td>{{ doc.uploadedAt }}</td>
              <td>
                <span class="status-tag" :class="statusClass(doc.chunkStatus)">{{ statusLabel(doc.chunkStatus) }}</span>
              </td>
              <td>
                <span class="status-tag" :class="statusClass(doc.vectorStatus)">{{ statusLabel(doc.vectorStatus) }}</span>
              </td>
              <td>
                <span class="status-tag" :class="doc.enabled ? 'active' : 'inactive'">{{ doc.enabled ? '启用' : '禁用' }}</span>
              </td>
              <td>
                <div class="table-actions">
                  <button v-if="doc.enabled" class="btn btn-sm btn-ghost" style="color:var(--warning);" @click="doc.enabled = false">禁用</button>
                  <button v-else class="btn btn-sm btn-ghost" style="color:var(--success);" @click="doc.enabled = true">启用</button>
                  <button class="btn btn-sm btn-ghost" style="color:var(--danger);" @click="deleteDoc(doc)">删除</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockDocuments } from '@/data/mockData'

const searchQuery = ref('')
const catFilter = ref('all')
const fileInput = ref(null)

const categories = computed(() => [...new Set(mockDocuments.map((d: any) => d.category))])

const filteredDocs = computed(() => {
  return mockDocuments.filter((d: any) => {
    if (searchQuery.value && !d.name.includes(searchQuery.value)) return false
    if (catFilter.value !== 'all' && d.category !== catFilter.value) return false
    return true
  })
})

function statusClass(s: any) {
  return ({ completed: 'active', processing: 'pending', pending: 'inactive', failed: 'disabled' } as Record<string, string>)[s] || 'inactive'
}

function statusLabel(s: any) {
  return ({ completed: '已完成', processing: '处理中', pending: '待处理', failed: '失败' } as Record<string, string>)[s] || s
}

function triggerUpload() {
  // @ts-expect-error fileInput ref
  fileInput.value?.click()
}

function handleUpload(e: any) {
  const files = e.target.files
  if (!files?.length) return
  for (const file of files) {
    mockDocuments.unshift({
      id: 'doc-' + String(mockDocuments.length + 1).padStart(3, '0'),
      name: file.name,
      category: '系统文档',
      uploadedAt: new Date().toLocaleString('zh-CN', { hour12: false }),
      chunkStatus: 'pending',
      vectorStatus: 'pending',
      enabled: true,
    })
  }
  e.target.value = ''
}

function deleteDoc(doc: any) {
  const idx = mockDocuments.indexOf(doc)
  if (idx > -1) mockDocuments.splice(idx, 1)
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.filter-select { width: auto; min-width: 110px; padding: 7px 28px 7px 10px; font-size: 13px; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 4px; }
</style>
