<template>
  <footer class="pagefoot" role="contentinfo">
    <div class="container pagefoot-inner">
      <span class="pagefoot-copy">© 2026 智慧云脑诊疗 · 教学实训平台</span>
      <span class="pagefoot-note">AI 辅助诊断仅供参考，如有不适请及时就医</span>
    </div>
  </footer>
</template>

<style>
.pagefoot {
  background: oklch(95.5% 0.008 160);
  border-top: 1px solid var(--border);
  padding-block: var(--gap-lg);
}

.pagefoot-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--gap-md);
  flex-wrap: wrap;
}

.pagefoot-copy {
  font-size: 13px;
  color: var(--muted);
}

.pagefoot-note {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--muted);
}
</style>
