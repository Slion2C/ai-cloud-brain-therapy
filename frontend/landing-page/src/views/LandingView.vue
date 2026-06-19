<template>
  <div class="landing-page">
    <TheNav />
    <main id="main" ref="mainRef" class="main-content">
      <HeroSection />
      <TrustMarquee />
      <JourneySection />
      <CapabilitiesSection />
      <WarmthSection />
      <CtaSection />
    </main>
    <TheFooter />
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
import CtaSection from '../components/CtaSection.vue'
import TheFooter from '../components/TheFooter.vue'
import { useReveal } from '../composables/useReveal.js'

const mainRef = ref(null)
useReveal(mainRef)
</script>

<style scoped>
.landing-page {
  min-height: 100vh;
}

.main-content {
  padding-top: 0; /* nav 已 fixed,内容自然滚动 */
}
</style>