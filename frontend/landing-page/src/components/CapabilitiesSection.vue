<template>
  <section id="capabilities" class="capabilities" aria-labelledby="capabilities-title">
    <div class="wrap">
      <div class="cap-head reveal">
        <span class="cap-label">三件事,支撑每一次诊疗</span>
        <h2 id="capabilities-title" class="cap-title">
          AI 不是魔法,<br>是在诊室里为你工作的系统
        </h2>
      </div>

      <div class="cap-grid reveal">
        <div class="cap-card">
          <div class="cap-card-badge">快</div>
          <div class="cap-card-body">
            <span class="cap-card-heading">1 分钟完成问诊</span>
            <p class="cap-card-desc">智能对话平均 1 分钟完成症状识别与科室推荐,不让你在"挂什么科"上犹豫。</p>
          </div>
        </div>

        <div class="cap-card card-em">
          <div class="cap-card-badge">准</div>
          <div class="cap-card-body">
            <span class="cap-card-heading">多维度交叉分析</span>
            <p class="cap-card-desc">结合症状、病史、检查结果综合判断,为医生提供可靠的鉴别诊断参考。</p>
          </div>
        </div>

        <div class="cap-card">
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
  padding: 120px 0;
  background: var(--smart-teal-tint-soft);
}

.cap-head {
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
  display: grid;
  grid-template-columns: 1fr 1.5fr 1fr;
  gap: 16px;
  align-items: stretch;
}

.cap-card {
  background: var(--neutral-surface);
  border: 1px solid var(--neutral-border);
  border-radius: 14px;
  padding: 32px 28px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  transition: transform 0.4s var(--ease);
}
.cap-card:hover {
  transform: translateY(-4px);
}

.cap-card.card-em {
  background: var(--bg-dark);
  border-color: var(--bg-dark);
  color: var(--on-dark-fg);
}
.card-em .cap-card-heading {
  color: var(--on-dark-fg);
}
.card-em .cap-card-desc {
  color: var(--on-dark-muted);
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
}
.card-em .cap-card-badge {
  background: white;
  color: var(--bg-dark);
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

@media (max-width: 900px) {
  .cap-grid {
    grid-template-columns: 1fr;
  }
  .cap-title {
    font-size: clamp(2rem, 5vw, 3rem);
  }
}
</style>
