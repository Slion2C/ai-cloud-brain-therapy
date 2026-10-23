<template>
  <section id="training-preview" class="training-preview" aria-labelledby="training-title">
    <div class="wrap">
      <div class="training-heading">
        <span class="training-kicker">医学教学实训 · 独立流程</span>
        <h2 id="training-title">把真实病例变成可复核的学习过程</h2>
        <p>经过脱敏和患者授权的案例，只在登录后的教学空间内使用。临床诊疗与学生实训各自独立，教师可以追踪每一步依据。</p>
      </div>

      <div class="training-board" aria-label="医学教学实训流程">
        <div class="training-line" aria-hidden="true"></div>
        <article v-for="(step, index) in trainingStages" :key="step.id" class="training-step">
          <div class="training-step-number" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</div>
          <div class="training-step-card">
            <span class="training-step-label">{{ step.label }}</span>
            <p>{{ step.summary }}</p>
            <code v-if="stepRoute(step)">{{ stepRoute(step) }}</code>
          </div>
        </article>
      </div>

      <div class="training-footer">
        <span><strong>安全边界</strong> 仅使用合成或已授权脱敏内容，不展示患者身份信息。</span>
        <a href="#access" class="training-link" data-role="doctor" @click="openDoctorEntry">进入教学管理入口 <span aria-hidden="true">→</span></a>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { trainingStages, type TrainingFlowStep } from '@/data/careJourney'

function stepRoute(step: TrainingFlowStep) { return step.route }

function openDoctorEntry() {
  window.dispatchEvent(new CustomEvent('landing:open-role', { detail: 'doctor' }))
}
</script>

<style scoped>
.training-preview { position: relative; overflow: hidden; padding: 112px 0 120px; background: var(--neutral-fg); color: var(--on-dark-fg); }
.training-preview::before { content: ''; position: absolute; inset: 0; pointer-events: none; background: radial-gradient(circle at 12% 10%, rgba(105,234,217,.18), transparent 34%), radial-gradient(circle at 88% 82%, rgba(138,112,199,.16), transparent 30%); }
.training-preview .wrap { position: relative; z-index: 1; }
.training-heading { max-width: 660px; }
.training-kicker { display: inline-block; margin-bottom: 16px; color: #8fe9dc; font-size: .76rem; font-weight: 750; letter-spacing: .15em; }
.training-heading h2 { margin: 0 0 16px; color: var(--on-dark-fg); font-size: clamp(2rem, 4.2vw, 3.3rem); line-height: 1.12; letter-spacing: -.035em; }
.training-heading p { margin: 0; color: var(--on-dark-muted); font-size: 1rem; line-height: 1.75; }
.training-board { position: relative; display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 14px; margin-top: 64px; }
.training-line { position: absolute; top: 22px; right: 8%; left: 8%; height: 1px; background: linear-gradient(90deg, rgba(105,234,217,.65), rgba(138,112,199,.55), rgba(255,181,107,.65)); opacity: .72; }
.training-step { position: relative; z-index: 1; min-width: 0; }
.training-step-number { display: grid; place-items: center; width: 45px; height: 45px; margin-bottom: 16px; border: 1px solid rgba(143,233,220,.55); border-radius: 50%; background: #17383a; color: #9aeee2; font: 700 .72rem ui-monospace, SFMono-Regular, Consolas, monospace; box-shadow: 0 0 0 7px rgba(105,234,217,.08); }
.training-step-card { width: 100%; min-width: 0; min-height: 150px; padding: 17px 16px; border: 1px solid rgba(180,240,232,.15); border-radius: 14px; background: rgba(255,255,255,.06); box-shadow: 0 16px 34px rgba(0,0,0,.12); overflow: hidden; }
.training-step-label { display: block; color: var(--on-dark-fg); font-size: .88rem; font-weight: 750; line-height: 1.35; overflow-wrap: anywhere; word-break: break-word; }
.training-step-card p { margin: 10px 0 0; color: rgba(224,248,243,.68); font-size: .76rem; line-height: 1.6; overflow-wrap: anywhere; word-break: break-word; }
.training-step-card code { display: inline-block; max-width: 100%; margin-top: 12px; color: #8fe9dc; font: 600 .64rem ui-monospace, SFMono-Regular, Consolas, monospace; overflow-wrap: anywhere; word-break: break-all; }
.training-footer { display: flex; align-items: center; justify-content: space-between; gap: 24px; margin-top: 42px; color: rgba(224,248,243,.68); font-size: .78rem; line-height: 1.6; }
.training-footer strong { color: #f0fcf9; }
.training-link { flex: 0 0 auto; color: #9aeee2; font-size: .82rem; font-weight: 750; }
.training-link span { display: inline-block; margin-left: 6px; transition: transform .25s ease; }
.training-link:hover span { transform: translateX(4px); }
@media (max-width: 900px) { .training-preview { padding: 88px 0 94px; }.training-board { grid-template-columns: repeat(3, minmax(0, 1fr)); }.training-step:nth-child(4) { grid-column: 1 / 2; }.training-step:nth-child(5) { grid-column: 2 / 3; }.training-line { display: none; } }
/* Keep the teaching flow readable on tablets and portrait phones.  The
   three-column layout above is too narrow for Chinese copy and route strings
   once the navigation has entered its compact mode. */
@media (max-width: 820px) {
  .training-board { grid-template-columns: 1fr; gap: 12px; margin-top: 42px; }
  .training-step,
  .training-step:nth-child(4),
  .training-step:nth-child(5) { display: grid; grid-column: auto; grid-template-columns: 38px minmax(0, 1fr); gap: 12px; align-items: start; }
  .training-step-number { width: 38px; height: 38px; margin-bottom: 0; font-size: .65rem; }
  .training-step-card { min-height: 0; padding: 14px; }
  .training-footer { align-items: flex-start; flex-direction: column; gap: 16px; margin-top: 28px; }
  .training-link { width: 100%; padding: 12px 0; }
}
@media (max-width: 620px) { .training-preview { padding: 72px 0 78px; }.training-heading h2 { font-size: clamp(1.8rem, 8vw, 2.5rem); }.training-heading p { font-size: .9rem; }.training-board { grid-template-columns: 1fr; gap: 12px; margin-top: 42px; }.training-step { display: grid; grid-template-columns: 38px 1fr; gap: 12px; align-items: start; }.training-step-number { width: 38px; height: 38px; margin-bottom: 0; font-size: .65rem; }.training-step-card { min-height: 0; padding: 14px; }.training-footer { align-items: flex-start; flex-direction: column; gap: 16px; margin-top: 28px; }.training-link { width: 100%; padding: 12px 0; } }
</style>
