<template>
  <div>
    <div class="page-header">
      <h2>患者档案</h2>
      <p class="page-subtitle">同一患者的历次检查记录、影像与 AI 趋势解读</p>
    </div>

    <div class="filter-bar">
      <el-input
        v-model="keyword"
        placeholder="按患者姓名 / 身份证号 / 住院号搜索"
        clearable
        disabled
        style="width:320px"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
    </div>

    <el-empty description="患者档案模块开发中，即将上线">
      <template #description>
        <p class="empty-title">患者档案模块开发中</p>
        <p class="empty-hint">规划功能：时间轴视图 · 多次影像并排对比 · AI 趋势解读</p>
      </template>
    </el-empty>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Search } from '@element-plus/icons-vue'

const keyword = ref('')
</script>

<style scoped>
.page-header { margin-bottom: 20px; }
.page-header h2 { font: 600 20px/1.3 var(--font-body, system-ui, sans-serif); margin: 0; }
.page-subtitle { font: 400 12px/1.4 var(--font-body); color: var(--el-text-color-secondary, oklch(48% 0.01 160)); margin: 4px 0 0; }

.filter-bar { margin-bottom: 32px; }

.empty-title { font: 500 14px/1.4 var(--font-body); color: var(--fg); margin: 0 0 6px; }
.empty-hint { font: 400 12px/1.5 var(--font-body); color: var(--el-text-color-secondary, oklch(48% 0.01 160)); margin: 0; }
</style>
