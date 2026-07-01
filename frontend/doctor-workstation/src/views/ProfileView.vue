<template>
  <div class="profile-card" v-if="doctorInfo">
    <div class="card-hero">
      <span class="avatar" aria-hidden="true">{{ avatarChar }}</span>
      <div>
        <h1>{{ doctorInfo.name }}</h1>
        <p class="sub">{{ doctorInfo.title }} · {{ doctorInfo.departmentName }}</p>
      </div>
    </div>

    <dl class="card-body">
      <div class="row">
        <dt>工号</dt>
        <dd>{{ doctorInfo.username }}</dd>
      </div>
      <div class="row">
        <dt>电话</dt>
        <dd>{{ doctorInfo.phone || emptyVal }}</dd>
      </div>
      <div class="row">
        <dt>邮箱</dt>
        <dd>{{ doctorInfo.email || emptyVal }}</dd>
      </div>
    </dl>

    <div class="card-footer">
      <router-link to="/dashboard" class="back-link">返回工作台</router-link>
      <button class="logout-link" @click="handleLogout">退出</button>
    </div>
  </div>

  <div class="profile-card" v-else>
    <el-skeleton :rows="5" animated />
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { getDoctorInfo, clearDoctorSession } from '@/api/client'

const router = useRouter()
const doctorInfo = getDoctorInfo()
const avatarChar = computed(() => doctorInfo?.name?.[0] || '医')
const emptyVal = '—'

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确认退出当前账号？', '退出', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning',
      distinguishCancelAndClose: true,
    })
    clearDoctorSession()
    router.push('/login')
  } catch { /* 用户取消 */ }
}
</script>

<style scoped>
.profile-card {
  max-width: 460px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.card-hero {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 24px 24px 0;
}

.avatar {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  display: grid;
  place-items: center;
  font: 700 20px/1 var(--font-display);
  flex-shrink: 0;
}

.card-hero h1 {
  font: 600 18px/1.3 var(--font-display);
  margin: 0;
}

.sub {
  font: 400 13px/1.5 var(--font-body);
  color: var(--muted);
  margin: 1px 0 0;
}

/* ===== Body ===== */
.card-body {
  display: grid;
  margin: 0;
  padding: 16px 24px 0;
}

.row {
  display: grid;
  grid-template-columns: 44px 1fr;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px solid var(--border);
}

.row:last-child {
  border-bottom: 0;
}

.row dt {
  font: 500 13px/1.5 var(--font-body);
  color: var(--muted);
}

.row dd {
  font: 400 14px/1.5 var(--font-body);
  color: var(--fg);
  margin: 0;
}

/* ===== Footer ===== */
.card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 24px;
  border-top: 1px solid var(--border);
  margin-top: 16px;
}

.back-link {
  font: 400 12px/1 var(--font-body);
  color: var(--muted);
  text-decoration: none;
  transition: color 0.15s;
}

.back-link:hover {
  color: var(--accent);
}

.logout-link {
  border: 0;
  background: none;
  font: 400 12px/1 var(--font-body);
  color: var(--muted);
  cursor: pointer;
  padding: 2px 0;
  transition: color 0.15s;
}

.logout-link:hover {
  color: oklch(50% 0.14 30);
}
</style>
