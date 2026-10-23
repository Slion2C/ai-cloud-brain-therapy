<template>
  <main class="policy-page">
    <article class="policy-card" aria-labelledby="policy-title">
      <header class="policy-header">
        <router-link class="back-link" to="/register">← 返回注册</router-link>
        <p class="eyebrow">PRIVACY · privacy-v1</p>
        <h1 id="policy-title">隐私与敏感个人信息处理说明</h1>
        <p class="updated">更新日期：2026-10-02</p>
      </header>

      <section>
        <h2>处理目的和范围</h2>
        <p>平台可能处理账号、联系方式、就诊预约、问诊记录、检查检验结果、处方和健康趋势，用于身份认证、预约就诊、医生辅助记录和经授权的内部教学实训。医疗健康信息属于敏感个人信息，注册前需要单独确认。</p>
      </section>
      <section>
        <h2>AI 辅助处理</h2>
        <p>部分功能会使用规则、知识库或第三方模型生成辅助内容。AI 输出会标明来源状态和人工复核要求，不能替代医生诊断、处方或检查报告。发送给外部模型前会进行去标识化和最小化处理；调用日志保存运行元数据，不保存患者原文、原始影像、提示词或完整模型响应。</p>
      </section>
      <section>
        <h2>真实脱敏教学案例</h2>
        <p>真实病例只能在患者明确同意后用于登录学生端的内部教学。文字、脱敏媒体和 AI 教学处理分别授权，患者可以在个人中心查看、拒绝或撤回授权。撤回后案例下架并清理派生数据，学生端不会返回患者身份或原始附件路径。</p>
      </section>
      <section>
        <h2>撤回与咨询</h2>
        <p>平台按业务必要期限保存最小化审计记录。患者可以在个人中心撤回教学授权。正式上线前应补充运营主体、保存期限、受托处理方、跨境传输、注销账号和投诉渠道的真实信息。</p>
      </section>
      <p class="notice">本平台当前定位为研究、教学和辅助决策用途，不替代医生诊断。医疗器械属性、生成式 AI 备案和个人信息保护影响评估仍需外部合规确认。</p>
    </article>
  </main>
</template>

<style scoped>
.policy-page { min-height: 100vh; padding: 32px 20px 56px; background: var(--bg); }
.policy-card { width: min(760px, 100%); margin: 0 auto; padding: 32px 36px; border: 1px solid var(--border); border-radius: var(--radius-xl); background: var(--surface); box-shadow: var(--shadow-md); color: var(--fg); }
.policy-header { padding-bottom: 22px; border-bottom: 1px solid var(--border); }
.back-link { color: var(--accent); text-decoration: none; font-size: 13px; }
.eyebrow { margin: 26px 0 8px; color: var(--accent); font-size: 11px; letter-spacing: .12em; font-weight: 700; }
h1 { margin: 0; font-size: clamp(24px, 4vw, 32px); line-height: 1.3; }
.updated { margin: 8px 0 0; color: var(--muted); font-size: 13px; }
section { margin-top: 24px; }
h2 { margin: 0 0 8px; font-size: 17px; }
p { margin: 0; line-height: 1.8; color: var(--muted); }
.notice { margin-top: 26px; padding: 12px 14px; border-radius: var(--radius); background: var(--accent-soft); color: var(--fg); font-size: 13px; }
@media (max-width: 560px) { .policy-page { padding: 16px 12px 32px; } .policy-card { padding: 24px 20px; } }
</style>
