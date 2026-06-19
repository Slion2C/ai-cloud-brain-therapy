<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" ref="mainRef" class="main-content">
      <!-- 后续章节在此处依次挂载 -->
      <section id="hero" class="hero-placeholder">
        <div class="wrap">
          <h1>让每一次就医,都被温柔以待</h1>
          <p>Hero 区占位,Task 4 实现。</p>
        </div>
      </section>
    </main>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import TheNav from '../components/TheNav.vue'
import { useReveal } from '../composables/useReveal.js'

const mainRef = ref(null)
useReveal(mainRef)
</script>

<style scoped>
.landing-page {
  min-height: 100vh;
}

.main-content {
  padding-top: 80px; /* 给 fixed nav 留位 */
}

.hero-placeholder {
  min-height: 80vh;
  display: grid;
  place-items: center;
  background: var(--bg-cream);
  text-align: center;
}
.hero-placeholder h1 {
  font-size: clamp(2.4rem, 5vw, 4rem);
  font-weight: 800;
  color: var(--ink);
  margin-bottom: 16px;
}
.hero-placeholder p {
  color: var(--ink-soft);
}
</style>
