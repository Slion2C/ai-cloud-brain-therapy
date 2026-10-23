<template>
  <div class="not-found">
    <svg width="64" height="64" viewBox="0 0 24 24" fill="none" stroke="var(--muted)" stroke-width="1.2">
      <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
    </svg>
    <h1 class="h2" style="margin-top: var(--gap-md);">404</h1>
    <p class="lead" style="margin-top: var(--gap-sm);">页面未找到</p>
    <router-link to="/" class="btn btn-primary" style="margin-top: var(--gap-lg);">返回首页</router-link>
  </div>
</template>

<style scoped>
.not-found { display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 60vh; padding: 40px; }
</style>
