<template>
  <div class="forbidden-page">
    <h1>403</h1>
    <h2>当前角色无权访问该功能</h2>
    <p>请返回当前账号可访问的管理页面。</p>
    <router-link :to="homePath" class="btn btn-primary">返回可访问页面</router-link>
  </div>
</template>

<script setup lang="ts">
import { firstAccessiblePath } from '@/auth/access'

// 首页不一定对当前角色开放，跳到第一个有权限的页面，避免 403 循环
const homePath = firstAccessiblePath()
</script>

<style scoped>
.forbidden-page { min-height: 60vh; display:grid; place-content:center; justify-items:center; gap:10px; color:var(--fg); }
.forbidden-page h1 { margin:0; font-size:56px; color:var(--accent); }
.forbidden-page h2 { margin:0; font-size:20px; }
.forbidden-page p { color:var(--muted); }
</style>
