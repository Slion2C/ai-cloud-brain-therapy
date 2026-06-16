<template>
  <header class="topnav" role="banner">
    <div class="container topnav-inner">
      <router-link to="/" class="logo" aria-label="智慧云脑诊疗首页">
        <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <circle cx="14" cy="14" r="12"/><path d="M14 8v12M8 14h12"/>
        </svg>
        智慧云脑诊疗
      </router-link>
      <nav aria-label="主导航">
        <router-link
          v-for="item in navItems"
          :key="item.id"
          :to="item.to"
          :class="{ active: isActive(item.id) }"
        >{{ item.label }}</router-link>
      </nav>
      <div class="user-badge" aria-label="当前用户" @click="$router.push('/profile')">
        <div class="avatar" aria-hidden="true">王</div>
        <span>王小明</span>
      </div>
    </div>
  </header>
</template>

<script setup>
import { useRoute } from 'vue-router'

const route = useRoute()

const navItems = [
  { id: 'home', label: '首页', to: '/' },
  { id: 'triage', label: '智能分诊', to: '/triage' },
  { id: 'registration', label: '在线挂号', to: '/registration' },
  { id: 'records', label: '挂号记录', to: '/records' },
  { id: 'profile', label: '个人中心', to: '/profile' }
]

function isActive(id) {
  return route.meta?.navId === id
}
</script>
