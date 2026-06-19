<template>
  <section id="capabilities" class="capabilities" aria-labelledby="capabilities-title">
    <div class="wrap">
      <div class="cap-body">
        <div class="cap-lead reveal">
          <h2 id="capabilities-title" class="cap-eyebrow">三件事,支撑每一次诊疗</h2>
          <p class="cap-sub">AI 不是魔法,是一套在诊室里为你工作的系统。每一秒响应,每一次推荐,背后都有明确的逻辑。</p>
        </div>
        <div class="cap-items reveal">
          <div class="cap-item">
            <div class="cap-num">01</div>
            <div class="cap-content">
              <span class="cap-label">快</span>
              <span class="cap-title">1 分钟完成问诊</span>
              <p class="cap-desc">智能对话平均 1 分钟完成症状识别与科室推荐,不让你在"挂什么科"上犹豫。</p>
            </div>
          </div>
          <div class="cap-item">
            <div class="cap-num">02</div>
            <div class="cap-content">
              <span class="cap-label">准</span>
              <span class="cap-title">多维度交叉分析</span>
              <p class="cap-desc">结合症状、病史、检查结果综合判断,为医生提供可靠的鉴别诊断参考。</p>
            </div>
          </div>
          <div class="cap-item">
            <div class="cap-num">03</div>
            <div class="cap-content">
              <span class="cap-label">稳</span>
              <span class="cap-title">全天候安全守护</span>
              <p class="cap-desc">用药风险实时拦截、数据本地处理、24h 复诊提醒——每一步都守得住。</p>
            </div>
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
  padding: 100px 0;
  background: var(--smart-teal-tint-soft);
}

.cap-body {
  display: grid;
  grid-template-columns: 1.2fr 2fr;
  gap: 80px;
  align-items: start;
}

.cap-lead {
  position: sticky;
  top: 120px;
}

.cap-eyebrow {
  font-size: clamp(1.6rem, 3vw, 2.4rem);
  font-weight: 700;
  line-height: 1.2;
  color: var(--ink);
  margin-bottom: 18px;
  letter-spacing: -0.02em;
}

.cap-sub {
  font-size: 1rem;
  line-height: 1.65;
  color: var(--neutral-muted);
}

.cap-items {
  display: flex;
  flex-direction: column;
  gap: 36px;
}

.cap-item {
  display: flex;
  gap: 24px;
  align-items: flex-start;
}

.cap-num {
  font-size: 0.8rem;
  font-weight: 700;
  color: var(--smart-teal);
  letter-spacing: 0.08em;
  flex-shrink: 0;
  margin-top: 2px;
}

.cap-content {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.cap-label {
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.18em;
  text-transform: uppercase;
  color: var(--smart-teal);
}

.cap-title {
  font-size: 1.1rem;
  font-weight: 700;
  color: var(--ink);
  margin-bottom: 4px;
}

.cap-desc {
  font-size: 0.92rem;
  line-height: 1.6;
  color: var(--neutral-muted);
  margin: 0;
}

@media (max-width: 960px) {
  .cap-body {
    grid-template-columns: 1fr;
    gap: 48px;
  }
  .cap-lead {
    position: static;
  }
  .cap-items {
    gap: 28px;
  }
}
</style>
