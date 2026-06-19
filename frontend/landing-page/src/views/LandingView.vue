<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" ref="mainRef" class="main-content">
      <HeroSection />
      <TrustMarquee />
      <JourneySection />
      <CapabilitiesSection />
      <WarmthSection />
    </main>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import TheNav from '../components/TheNav.vue'
import HeroSection from '../components/HeroSection.vue'
import TrustMarquee from '../components/TrustMarquee.vue'
import JourneySection from '../components/JourneySection.vue'
import CapabilitiesSection from '../components/CapabilitiesSection.vue'
import WarmthSection from '../components/WarmthSection.vue'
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
</style>
