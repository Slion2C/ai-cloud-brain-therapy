<template>
  <div class="state-box" style="min-height:60vh;">
    <svg viewBox="0 0 24 24" width="48" height="48" fill="none" stroke="var(--muted)" stroke-width="1.5">
      <circle cx="12" cy="12" r="10"/>
      <path d="M12 8v4M12 16h.5"/>
    </svg>
    <h3>404 - 页面未找到</h3>
    <p>您访问的页面不存在或已被移除</p>
    <router-link to="/" class="btn btn-primary mt-md">返回首页</router-link>
  </div>
</template>
