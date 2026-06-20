<template>
  <div>
    <div class="content-header fade-in">
      <h2>个人中心</h2>
      <p>医生信息与系统设置</p>
    </div>

    <div class="grid-2-1">
      <div class="profile-stack">
        <div class="section-card fade-in">
          <div class="section-title">基本信息</div>
          <div class="section-body">
            <div class="profile-header">
              <div class="profile-avatar">张</div>
              <div class="profile-info">
                <h3>张明远</h3>
                <p>主任医师 · 神经内科</p>
              </div>
            </div>
            <div class="detail-row"><span class="detail-label">工号</span><span class="detail-value">DOC2023001</span></div>
            <div class="detail-row"><span class="detail-label">科室</span><span class="detail-value">神经内科</span></div>
            <div class="detail-row"><span class="detail-label">职称</span><span class="detail-value">主任医师</span></div>
            <div class="detail-row"><span class="detail-label">从医年限</span><span class="detail-value">22 年</span></div>
            <div class="detail-row"><span class="detail-label">联系电话</span><span class="detail-value">139****1234</span></div>
            <div class="detail-row no-border"><span class="detail-label">电子邮箱</span><span class="detail-value">zhangmingyuan@hospital.com</span></div>
          </div>
        </div>
      </div>

      <div class="profile-stack">
        <div class="section-card fade-in">
          <div class="section-title">今日排班</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">时段</span><span class="detail-value">上午 08:00 - 12:00</span></div>
            <div class="detail-row no-border"><span class="detail-label">诊室</span><span class="detail-value">门诊楼 3 层 · 神经内科 305</span></div>
          </div>
        </div>
        <div class="section-card fade-in">
          <div class="section-title">系统</div>
          <div class="section-body" style="display:flex;flex-direction:column;gap:8px;">
            <router-link to="/login" class="btn btn-secondary w-full" style="justify-content:center;">退出登录</router-link>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
</script>

<style scoped>
.profile-stack { display: flex; flex-direction: column; gap: 20px; }
.profile-header { display: flex; align-items: center; gap: 16px; margin-bottom: 20px; }
.profile-avatar { width: 56px; height: 56px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 22px/1 var(--font-display); flex-shrink: 0; }
.profile-info h3 { font: 600 18px/1.3 var(--font-display); }
.profile-info p { font: 400 13px/1.4 var(--font-body); color: var(--muted); margin-top: 2px; }
.no-border { border-bottom: 0; }
</style>
