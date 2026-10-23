<template>
  <section id="capabilities" class="capabilities" aria-labelledby="capabilities-title">
    <div class="wrap">
      <div class="cap-head">
        <span class="cap-label reveal">三件事,支撑每一次诊疗</span>
        <h2 id="capabilities-title" class="cap-title reveal" style="transition-delay:0.15s">
          AI 不是魔法,<br>是在诊室里为你工作的系统
        </h2>
      </div>

      <div class="cap-grid">
        <div class="cap-card reveal" style="transition-delay:0.3s">
          <div class="cap-card-badge">快</div>
          <div class="cap-card-body">
            <span class="cap-card-heading">1 分钟完成问诊</span>
            <p class="cap-card-desc">智能对话平均 1 分钟完成症状识别与科室推荐,不让你在"挂什么科"上犹豫。</p>
          </div>
        </div>

        <div class="cap-card card-em reveal" style="transition-delay:0.45s">
          <div class="cap-card-badge">准</div>
          <div class="cap-card-body">
            <span class="cap-card-heading">多维度交叉分析</span>
            <p class="cap-card-desc">结合症状、病史、检查结果综合判断,为医生提供可靠的鉴别诊断参考。</p>
          </div>
        </div>

        <div class="cap-card reveal" style="transition-delay:0.6s">
          <div class="cap-card-badge">稳</div>
          <div class="cap-card-body">
            <span class="cap-card-heading">全天候安全守护</span>
            <p class="cap-card-desc">用药风险实时拦截、数据本地处理、24h 复诊提醒——每一步都守得住。</p>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
// 纯展示组件
</script>

<style scoped>
.capabilities {
  position: relative;
  isolation: isolate;
  padding: 120px 0;
  background: var(--smart-teal-tint-soft);
  overflow: hidden;
}
.capabilities::before,
.capabilities::after {
  content: '';
  position: absolute;
  z-index: -1;
  width: min(48vw, 680px);
  aspect-ratio: 1;
  border-radius: 50%;
  pointer-events: none;
  filter: blur(2px);
}
.capabilities::before {
  top: -38%;
  right: -12%;
  background: radial-gradient(circle, oklch(76% 0.09 160 / 0.28), transparent 67%);
}
.capabilities::after {
  bottom: -46%;
  left: -16%;
  background: radial-gradient(circle, oklch(82% 0.06 95 / 0.42), transparent 67%);
}

.cap-head {
  position: relative;
  z-index: 1;
  margin-bottom: 60px;
}

.cap-label {
  display: block;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.18em;
  color: var(--smart-teal);
  margin-bottom: 16px;
}

.cap-title {
  font-size: clamp(2.4rem, 5vw, 4rem);
  font-weight: 800;
  line-height: 1.08;
  letter-spacing: -0.03em;
  color: var(--ink);
  max-width: 14ch;
}

.cap-grid {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1fr 1.5fr 1fr;
  gap: 16px;
  align-items: stretch;
}

.cap-card {
  position: relative;
  overflow: hidden;
  background: var(--neutral-surface);
  border: 1px solid var(--neutral-border);
  border-radius: 14px;
  padding: 32px 28px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  transition: transform 0.5s var(--ease), box-shadow 0.5s var(--ease);
}
.cap-card::after {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  opacity: 0.42;
  background:
    radial-gradient(circle at 92% 8%, oklch(70% 0.11 160 / 0.17), transparent 30%),
    linear-gradient(135deg, transparent 0 62%, oklch(100% 0 0 / 0.28) 63%, transparent 64%);
}
.cap-card > * { position: relative; z-index: 1; }
.cap-card:hover {
  transform: translateY(-6px);
  box-shadow: 0 12px 32px rgba(0,0,0,0.06);
}

/* 卡片入场动画覆盖全局 .reveal —— 更明显的位置偏移 */
.cap-card.reveal {
  transform: translateY(50px);
  opacity: 0;
  transition: transform 0.8s var(--ease), opacity 0.8s var(--ease);
}
.cap-card.reveal.in {
  transform: translateY(0);
  opacity: 1;
}

/* 中间卡 hover 增强 */
.cap-card.card-em:hover {
  box-shadow: 0 12px 40px oklch(54% 0.12 160 / 0.3);
}

.cap-card.card-em {
  background: var(--smart-teal);
  border-color: var(--smart-teal);
  color: white;
}
.card-em .cap-card-heading {
  color: white;
}
.card-em .cap-card-desc {
  color: rgba(255, 255, 255, 0.8);
}

.cap-card-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  border-radius: 12px;
  font-size: 1rem;
  font-weight: 800;
  color: white;
  background: var(--smart-teal);
  flex-shrink: 0;
  transition: transform 0.4s var(--ease), border-radius 0.4s var(--ease);
}
.cap-card:hover .cap-card-badge {
  transform: scale(1.08);
  border-radius: 14px;
}
.card-em .cap-card-badge {
  background: rgba(255, 255, 255, 0.2);
  color: white;
}

.cap-card-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.cap-card-heading {
  font-size: 1.15rem;
  font-weight: 700;
  color: var(--ink);
  line-height: 1.3;
}

.cap-card-desc {
  font-size: 0.92rem;
  line-height: 1.6;
  color: var(--neutral-muted);
  margin: 0;
}

@media (max-width: 1024px) {
  .cap-grid {
    grid-template-columns: 1fr 1fr;
  }
  .cap-card:last-child {
    grid-column: 1 / -1;
  }
}
@media (max-width: 820px) {
  .cap-grid {
    grid-template-columns: 1fr;
  }
  .cap-card:last-child {
    grid-column: auto;
  }
}
@media (max-width: 620px) {
  .capabilities {
    padding: 80px 0;
  }
  .cap-head {
    margin-bottom: 40px;
  }
  .cap-title {
    font-size: clamp(1.7rem, 6vw, 2.4rem);
    max-width: 12ch;
  }
  .cap-grid {
    gap: 12px;
  }
  .cap-card {
    padding: 24px 22px;
    gap: 14px;
  }
  .cap-card-badge {
    width: 38px;
    height: 38px;
    font-size: 0.9rem;
    border-radius: 10px;
  }
  .cap-card-heading {
    font-size: 1.05rem;
  }
  .cap-card-desc {
    font-size: 0.85rem;
  }
}
@media (max-width: 400px) {
  .capabilities {
    padding: 60px 0;
  }
  .cap-card {
    padding: 20px 18px;
  }
  .cap-card-badge {
    width: 34px;
    height: 34px;
    font-size: 0.82rem;
    border-radius: 8px;
  }
}
</style>
