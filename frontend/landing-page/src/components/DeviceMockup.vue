<template>
  <div class="mockup" :class="[`type-${type}`, `scene-${scene}`]">
    <template v-if="type === 'phone'">
      <div class="phone-shell">
        <div class="phone-notch" aria-hidden="true"></div>
        <div class="phone-screen">
          <div class="status-bar">
            <span>9:41</span>
            <span class="status-icons">
              <span class="dot-s"></span><span class="dot-s"></span><span class="dot-s"></span>
            </span>
          </div>

          <!-- 分诊 -->
          <template v-if="scene === 'triage'">
            <div class="app-header">
              <span class="app-title">智能问诊</span>
            </div>
            <div class="chat-list">
              <div class="chat-bubble ai">
                <span class="bubble-dot"></span>
                <div class="bubble-line"></div>
                <div class="bubble-line short"></div>
              </div>
              <div class="chat-bubble user">
                <div class="bubble-line"></div>
              </div>
              <div class="chat-bubble ai">
                <div class="bubble-line"></div>
                <div class="bubble-line short"></div>
              </div>
              <div class="chat-bubble user">
                <div class="bubble-line"></div>
              </div>
            </div>
            <div class="chat-card">
              <div class="card-line"></div>
              <div class="card-tag">建议 → 神经内科</div>
            </div>
          </template>

          <!-- 挂号 -->
          <template v-else-if="scene === 'register'">
            <div class="app-header">
              <span class="app-title">在线挂号</span>
            </div>
            <div class="doctor-card">
              <div class="doctor-avatar"></div>
              <div class="doctor-info">
                <div class="line name"></div>
                <div class="line small"></div>
              </div>
            </div>
            <div class="slot-grid">
              <div v-for="n in 6" :key="n" class="slot" :class="{ active: n === 4 }">
                <div class="slot-time"></div>
                <div class="slot-date"></div>
              </div>
            </div>
          </template>

          <!-- 复诊 -->
          <template v-else-if="scene === 'review'">
            <div class="app-header">
              <span class="app-title">复诊关怀</span>
            </div>
            <div class="reminder-card">
              <div class="reminder-icon"></div>
              <div class="reminder-content">
                <div class="line bold"></div>
                <div class="line small"></div>
              </div>
            </div>
            <div class="reminder-card alt">
              <div class="reminder-icon sage"></div>
              <div class="reminder-content">
                <div class="line bold short"></div>
                <div class="line small"></div>
              </div>
            </div>
            <div class="reminder-card">
              <div class="reminder-icon"></div>
              <div class="reminder-content">
                <div class="line bold short"></div>
                <div class="line small"></div>
              </div>
            </div>
          </template>
        </div>
      </div>
    </template>

    <template v-else>
      <!-- desktop:医生工作站(智慧青主色) -->
      <div class="desktop-shell">
        <div class="desktop-bar">
          <span class="bar-dot red"></span>
          <span class="bar-dot yellow"></span>
          <span class="bar-dot green"></span>
          <span class="bar-title">医生工作站 · AI 辅助</span>
        </div>
        <div class="desktop-screen">
          <aside class="ws-side">
            <div class="ws-side-item active"></div>
            <div class="ws-side-item"></div>
            <div class="ws-side-item"></div>
            <div class="ws-side-item"></div>
          </aside>
          <main class="ws-main">
            <div class="ws-row">
              <div class="ws-line title"></div>
              <span class="ws-badge">AI 生成</span>
            </div>
            <div class="ws-line"></div>
            <div class="ws-line"></div>
            <div class="ws-line short"></div>
            <div class="ws-divider"></div>
            <div class="ws-line bold"></div>
            <div class="ws-line"></div>
            <div class="ws-line"></div>
            <div class="ws-line short"></div>
            <div class="ws-block">
              <div class="ws-line bold short"></div>
              <div class="ws-line short"></div>
              <div class="ws-line short"></div>
            </div>
          </main>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
defineProps({
  type: { type: String, required: true }, // 'phone' | 'desktop'
  scene: { type: String, default: 'triage' } // 'triage' | 'register' | 'consult' | 'review'
})
</script>

<style scoped>
.mockup {
  display: flex;
  justify-content: center;
}

/* ============ Phone ============ */
.type-phone .phone-shell {
  width: 280px;
  height: 580px;
  background: var(--bg-cream);
  border: 1px solid var(--ink-line);
  border-radius: 36px;
  padding: 12px;
  position: relative;
  box-shadow: 0 24px 60px rgba(61, 46, 42, 0.12);
}
.phone-notch {
  position: absolute;
  top: 14px;
  left: 50%;
  transform: translateX(-50%);
  width: 100px;
  height: 18px;
  background: var(--ink);
  border-radius: 0 0 12px 12px;
}
.phone-screen {
  width: 100%;
  height: 100%;
  background: var(--bg-white);
  border-radius: 26px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 42px 14px 14px;
}

.status-bar {
  display: flex;
  justify-content: space-between;
  font-size: 10px;
  color: var(--ink-soft);
  margin-bottom: 12px;
  padding: 0 4px;
}
.status-icons {
  display: flex;
  gap: 3px;
  align-items: center;
}
.dot-s {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--ink-soft);
}
.dot-s:nth-child(2) { background: var(--coral); }
.dot-s:nth-child(3) { background: var(--smart-teal); }

.app-header {
  margin-bottom: 16px;
}
.app-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--ink);
}

/* 分诊场景 */
.chat-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}
.chat-bubble {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 10px;
  border-radius: 12px;
  max-width: 80%;
}
.chat-bubble.ai {
  background: var(--bg-cream-deep);
  align-self: flex-start;
  border-bottom-left-radius: 4px;
}
.chat-bubble.user {
  background: var(--coral);
  align-self: flex-end;
  border-bottom-right-radius: 4px;
}
.bubble-dot {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--smart-teal);
  margin-bottom: 2px;
}
.bubble-line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
  width: 100%;
}
.bubble-line.short { width: 60%; }
.chat-bubble.user .bubble-line { background: rgba(255, 255, 255, 0.4); }

.chat-card {
  background: var(--bg-cream);
  border: 1px dashed var(--coral);
  border-radius: 12px;
  padding: 10px;
  margin-top: auto;
}
.card-line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
  width: 70%;
  margin-bottom: 8px;
}
.card-tag {
  font-size: 12px;
  font-weight: 700;
  color: var(--coral);
}

/* 挂号场景 */
.doctor-card {
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--bg-cream);
  border-radius: 12px;
  padding: 10px;
  margin-bottom: 12px;
}
.doctor-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--coral-soft), var(--coral));
  flex-shrink: 0;
}
.doctor-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
}
.line.name { width: 60%; background: var(--ink); height: 8px; }
.line.small { width: 40%; }
.line.bold { background: var(--ink); height: 8px; }
.line.bold.short { width: 50%; }

.slot-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
}
.slot {
  background: var(--bg-cream);
  border-radius: 8px;
  padding: 8px 4px;
  text-align: center;
  border: 1px solid transparent;
}
.slot.active {
  background: var(--coral-tint);
  border-color: var(--coral);
}
.slot-time {
  height: 6px;
  background: var(--ink);
  border-radius: 3px;
  width: 60%;
  margin: 0 auto 4px;
}
.slot-date {
  height: 4px;
  background: var(--ink-faint);
  border-radius: 2px;
  width: 80%;
  margin: 0 auto;
}

/* 复诊场景 */
.reminder-card {
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--bg-cream);
  border-radius: 12px;
  padding: 10px;
  margin-bottom: 8px;
}
.reminder-card.alt { background: var(--coral-tint); }
.reminder-icon {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: var(--coral);
  flex-shrink: 0;
}
.reminder-icon.sage { background: var(--sage); }
.reminder-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

/* ============ Desktop ============ */
.type-desktop .desktop-shell {
  width: 100%;
  max-width: 720px;
  background: var(--bg-cream);
  border: 1px solid var(--ink-line);
  border-radius: 22px;
  overflow: hidden;
  box-shadow: 0 24px 60px rgba(61, 46, 42, 0.12);
}

.desktop-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 14px;
  background: var(--bg-cream-deep);
  border-bottom: 1px solid var(--ink-line);
}
.bar-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
.bar-dot.red { background: var(--coral); }
.bar-dot.yellow { background: var(--coral-soft); }
.bar-dot.green { background: var(--sage); }
.bar-title {
  margin-left: 12px;
  font-size: 12px;
  color: var(--ink-soft);
  font-weight: 500;
}

.desktop-screen {
  display: flex;
  height: 380px;
  background: var(--bg-white);
}
.ws-side {
  width: 56px;
  background: var(--bg-cream);
  border-right: 1px solid var(--ink-line);
  padding: 14px 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.ws-side-item {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--ink-faint);
  opacity: 0.4;
}
.ws-side-item.active {
  background: var(--smart-teal);
  opacity: 1;
}
.ws-main {
  flex: 1;
  padding: 18px 22px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ws-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
}
.ws-badge {
  font-size: 10px;
  font-weight: 700;
  color: var(--smart-teal);
  background: var(--smart-teal-tint);
  padding: 2px 8px;
  border-radius: 999px;
}
.ws-line {
  height: 6px;
  background: var(--ink-faint);
  border-radius: 3px;
  width: 100%;
}
.ws-line.title { height: 12px; background: var(--ink); width: 50%; }
.ws-line.short { width: 60%; }
.ws-line.bold { background: var(--ink); }
.ws-divider {
  height: 1px;
  background: var(--ink-line);
  margin: 6px 0;
}
.ws-block {
  margin-top: 4px;
  padding: 10px;
  background: var(--smart-teal-tint-soft);
  border-left: 2px solid var(--smart-teal);
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

/* 移动端 */
@media (max-width: 768px) {
  .type-phone .phone-shell {
    width: 240px;
    height: 500px;
  }
  .type-desktop .desktop-screen {
    height: 320px;
  }
}
</style>
