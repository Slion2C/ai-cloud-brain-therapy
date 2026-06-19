<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" ref="mainRef" class="main-content">
      <HeroSection />
      <!-- TrustMarquee 将于 Task 5 挂载 -->
      <div id="trust" class="trust-placeholder">
        <div class="wrap">
          <p>信任带占位,Task 5 实现。</p>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import TheNav from '../components/TheNav.vue'
import HeroSection from '../components/HeroSection.vue'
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

.trust-placeholder {
  min-height: 40vh;
  display: grid;
  place-items: center;
  background: var(--bg-cream);
  text-align: center;
}
.trust-placeholder p {
  color: var(--ink-soft);
}
</style>
