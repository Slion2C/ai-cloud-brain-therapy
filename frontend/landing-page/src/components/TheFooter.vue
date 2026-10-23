<template>
  <footer id="privacy" class="footer" aria-label="页脚与隐私说明">
    <div class="wrap">
      <div class="footer-top">
        <div class="footer-brand">
          <div class="brand">
            <span class="mark" aria-hidden="true">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M12 2v8" />
                <path d="M5 10c0 4 3 7 7 7s7-3 7-7" />
                <path d="M12 17v5" />
              </svg>
            </span>
            <span class="brand-name">智慧云脑</span>
          </div>
          <p class="brand-tag">AI 辅助诊疗 · 全程陪伴</p>
          <p class="brand-disclaimer">
            教学与辅助决策原型 · AI 建议不能替代执业医师判断
          </p>
        </div>

        <div class="footer-cols">
          <div class="footer-col">
            <h4>产品</h4>
            <a href="#journey">旅程</a>
            <a href="#capabilities">能力</a>
          </div>
          <div class="footer-col">
            <h4>关于</h4>
            <a href="#cta">团队</a>
            <a href="#cta">教学说明</a>
            <a href="#cta">致谢</a>
          </div>
          <div class="footer-col">
            <h4>法务</h4>
            <a href="#privacy">数据隐私</a>
            <a href="#privacy">教学使用</a>
            <a href="#privacy">不构成医疗建议</a>
          </div>
        </div>
      </div>

      <div class="footer-bot">
        <span>© 2026 智慧云脑诊疗 · 教学原型项目</span>
        <span>登录仅保存进入对应应用所需的会话信息 · AI 建议不替代医生诊断</span>
      </div>
    </div>
  </footer>
</template>

<script setup>
// 纯展示组件
</script>

<style scoped>
.footer {
  background: var(--ink);
  color: var(--bg-cream);
  padding: 70px 0 36px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
}

.footer-top {
  display: flex;
  justify-content: space-between;
  gap: 50px;
  flex-wrap: wrap;
  margin-bottom: 56px;
}

.footer-brand {
  max-width: 320px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  font-size: 1.1rem;
  color: var(--bg-cream);
  margin-bottom: 16px;
}
.brand .mark {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: linear-gradient(135deg, var(--coral), var(--coral-soft));
  display: grid;
  place-items: center;
  color: var(--bg-white);
  transition: transform 0.4s var(--ease), box-shadow 0.4s var(--ease);
}
.brand:hover .mark {
  transform: scale(1.08);
  box-shadow: 0 0 24px oklch(54% 0.12 160 / 0.25);
}
.brand-tag {
  font-size: 0.95rem;
  color: var(--coral-soft);
  margin-bottom: 8px;
}
.brand-disclaimer {
  font-size: 0.82rem;
  color: var(--ink-on-dark-50);
  line-height: 1.5;
}

.footer-cols {
  display: flex;
  gap: 56px;
  flex-wrap: wrap;
}
.footer-col h4 {
  font-size: 0.78rem;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--coral-soft);
  margin-bottom: 16px;
  font-weight: 600;
}
.footer-col a {
  display: block;
  margin-bottom: 10px;
  font-size: 0.92rem;
  color: var(--ink-on-dark-75);
  transition: color 0.3s var(--ease);
}
.footer-col a:hover {
  color: var(--bg-cream);
}

.footer-bot {
  display: flex;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  padding-top: 26px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  font-size: 0.82rem;
  color: var(--ink-on-dark-50);
}

@media (max-width: 900px) {
  .footer-cols { gap: 40px; }
}
@media (max-width: 768px) {
  .footer { padding: 56px 0 30px; }
  .footer-top {
    flex-direction: column;
    gap: 36px;
  }
  .footer-cols {
    gap: 32px;
  }
  .footer-bot {
    flex-direction: column;
    gap: 8px;
  }
}
@media (max-width: 620px) {
  .footer { padding: 44px 0 24px; }
  .footer-top { gap: 28px; margin-bottom: 40px; }
  .footer-cols {
    gap: 24px;
    width: 100%;
  }
  .footer-col { flex: 1; min-width: 120px; }
  .footer-col a { font-size: 0.85rem; margin-bottom: 8px; }
  .footer-bot { font-size: 0.75rem; }
}
@media (max-width: 400px) {
  .footer { padding: 36px 0 20px; }
  .footer-cols { flex-direction: column; gap: 20px; }
  .footer-col { min-width: auto; }
  .footer-brand { max-width: 100%; }
}
</style>
