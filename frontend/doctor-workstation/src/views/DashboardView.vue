<template>
  <div class="dashboard-root">
    <!-- 当主路由被替换为工作台时，这里作为后备角色仪表盘（药房/检验/检查） -->
    <div v-if="isRole('pharmacy')" class="role-summary">
      <h2>药房发药</h2>
      <p class="muted">从侧边栏进入具体操作</p>
      <router-link to="/pharmacy-dispense" class="btn btn-primary">前往发药</router-link>
    </div>
    <div v-else-if="isRole('lab') || isRole('imaging')" class="role-summary">
      <h2>{{ isRole('lab') ? '检验处理' : '检查处理' }}</h2>
      <p class="muted">从侧边栏进入具体操作</p>
      <router-link :to="isRole('lab') ? '/lab-orders' : '/exam-orders'" class="btn btn-primary">
        前往 {{ isRole('lab') ? '检验申请' : '检查申请' }}
      </router-link>
    </div>
    <div v-else>
      <p class="muted">请从侧边栏选择功能</p>
    </div>
  </div>
</template>

<script setup>
import { useRole } from '@/composables/useRole'
const { isRole } = useRole()
</script>

<style scoped>
.dashboard-root { padding: 20px 0; }
.role-summary { display: flex; flex-direction: column; gap: 12px; align-items: flex-start; }
.role-summary h2 { font: 600 18px/1.3 var(--font-display); margin: 0; }
.muted { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin: 0; }
</style>
