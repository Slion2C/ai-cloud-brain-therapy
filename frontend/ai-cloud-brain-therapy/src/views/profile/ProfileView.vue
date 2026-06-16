<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <!-- 加载 -->
      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载个人信息…</p>
      </div>

      <!-- 错误 -->
      <div v-else-if="error" class="state-container">
        <div class="error-state">
          <p>加载个人信息失败</p>
          <button class="btn btn-secondary btn-sm" @click="retry">重试</button>
        </div>
      </div>

      <template v-else>
        <div class="fade-in"><p class="eyebrow">个人中心</p></div>

        <!-- 用户头部 -->
        <div class="card fade-in">
          <div class="profile-header">
            <div class="profile-avatar">王</div>
            <div class="profile-info">
              <h2>王小明</h2>
              <p>就诊卡号：<span class="num">202405150023</span> · 建档日期：2024-05-15</p>
            </div>
            <button class="btn btn-ghost btn-sm" style="margin-left:auto;" @click="showEdit = !showEdit">编辑资料</button>
          </div>
          <transition name="fade">
            <div v-if="showEdit" style="margin-top:var(--gap-md);padding-top:var(--gap-md);border-top:1px solid var(--border);">
              <p style="font-size:13px;color:var(--muted);text-align:center;">编辑功能为 UI 展示</p>
            </div>
          </transition>
        </div>

        <!-- 基本信息 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">基本信息</h3>
          <div class="profile-meta">
            <div v-for="(item, i) in basicInfo" :key="i" class="pm-item">
              <div class="pm-label">{{ item.label }}</div>
              <div class="pm-value">{{ item.value }}</div>
            </div>
          </div>
        </div>

        <!-- 既往病史 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">既往病史</h3>
          <div style="margin-bottom:var(--gap-md)">
            <span v-for="(tag, i) in historyTags" :key="i" :class="['tag', tag.neutral ? 'tag-neutral' : '']">{{ tag.name }}</span>
          </div>
        </div>

        <!-- 最近就诊 -->
        <div class="card fade-in">
          <div class="row-between" style="margin-bottom:var(--gap-md)">
            <h3 class="h3">最近就诊记录</h3>
            <router-link to="/records" class="btn btn-ghost btn-sm">查看全部 →</router-link>
          </div>
          <div v-if="recentVisits.length">
            <div v-for="v in recentVisits" :key="v.id" class="visit-item">
              <div class="vi-date"><div class="day">{{ v.day }}</div><div class="month">{{ v.month }}</div></div>
              <div class="vi-info"><div class="vi-dept">{{ v.dept }}</div><div class="vi-doc">{{ v.doctor }}</div></div>
              <div class="vi-status"><span class="badge" :class="v.status === '待就诊' ? 'badge-accent' : 'badge-success'">{{ v.status }}</span></div>
            </div>
          </div>
          <div v-else class="empty-state" style="padding:20px;"><p style="font-size:13px;">暂无就诊记录</p></div>
        </div>

        <!-- 当前用药 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">当前用药</h3>
          <div v-for="med in currentMeds" :key="med.name" class="visit-item">
            <div class="vi-info" style="flex:1;">
              <div class="vi-dept">{{ med.name }}</div>
              <div class="vi-doc">{{ med.detail }}</div>
            </div>
            <div class="vi-status"><span class="badge" :class="med.type === '服用中' ? 'badge-warn' : 'badge-accent'">{{ med.type }}</span></div>
          </div>
        </div>

        <!-- 最近病历 -->
        <div class="card fade-in">
          <div class="row-between" style="margin-bottom:var(--gap-md)">
            <h3 class="h3">最近病历</h3>
            <router-link to="/records/medical" class="btn btn-ghost btn-sm">查看全部 →</router-link>
          </div>
          <div class="visit-item" style="cursor:pointer;" @click="$router.push('/records/medical')">
            <div class="vi-date"><div class="day">16</div><div class="month">06月</div></div>
            <div class="vi-info"><div class="vi-dept">呼吸内科</div><div class="vi-doc">主诉：咳嗽、发热 3 天</div></div>
            <div class="vi-status"><span class="badge badge-success">已确认</span></div>
          </div>
        </div>

        <!-- 最近处方 -->
        <div class="card fade-in">
          <div class="row-between" style="margin-bottom:var(--gap-md)">
            <h3 class="h3">最近处方</h3>
            <router-link to="/records/prescriptions" class="btn btn-ghost btn-sm">查看全部 →</router-link>
          </div>
          <div class="visit-item" style="cursor:pointer;" @click="$router.push('/records/prescriptions')">
            <div class="vi-date"><div class="day">16</div><div class="month">06月</div></div>
            <div class="vi-info"><div class="vi-dept">处方 #RX20260616001</div><div class="vi-doc">硝苯地平缓释片 · 阿莫西林 · 氨溴索</div></div>
            <div class="vi-status"><span class="badge badge-accent">待取药</span></div>
          </div>
        </div>

        <!-- 健康趋势 -->
        <div class="card fade-in">
          <div class="row-between" style="margin-bottom:var(--gap-md)">
            <h3 class="h3">健康变化趋势</h3>
            <router-link to="/profile/health-trends" class="btn btn-ghost btn-sm">查看详情 →</router-link>
          </div>
          <p style="font-size:14px;color:var(--muted);margin-bottom:var(--gap-md);">近 3 个月症状好转中，建议继续当前治疗方案。</p>
          <div class="health-chips">
            <div v-for="m in healthMetrics" :key="m.label" :class="['metric-chip', m.success ? 'chip-success' : '']">
              <div class="num" style="font-size:20px;font-weight:700;">{{ m.value }}</div>
              <span style="font-size:12px;color:var(--muted);">{{ m.label }}</span>
            </div>
          </div>
        </div>

        <div class="fade-in" style="text-align:center;padding:var(--gap-md) 0">
          <router-link to="/" class="btn btn-ghost">← 返回首页</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const error = ref(false)
const showEdit = ref(false)

const basicInfo = [
  { label: '性别', value: '男' },
  { label: '年龄', value: '32 岁' },
  { label: '联系电话', value: '138****5678' },
  { label: '身份证号', value: '3201**********1234' },
  { label: '血型', value: 'A 型' },
  { label: '过敏史', value: '青霉素过敏' },
]

const historyTags = [
  { name: '高血压（2023 年确诊）' },
  { name: '无糖尿病史', neutral: true },
  { name: '无心脏病史', neutral: true },
  { name: '无手术史', neutral: true },
]

const recentVisits = [
  { id: 1, dept: '呼吸内科', doctor: '李敏 副主任医师', day: '16', month: '06月', status: '待就诊' },
  { id: 2, dept: '消化内科', doctor: '陈建国 主任医师', day: '10', month: '06月', status: '已完成' },
  { id: 3, dept: '心血管内科', doctor: '赵强 主治医师', day: '03', month: '06月', status: '已完成' },
]

const currentMeds = [
  { name: '硝苯地平缓释片', detail: '30mg · 每日一次 · 口服', type: '服用中' },
  { name: '阿莫西林胶囊', detail: '0.5g · 每日三次 · 口服 · 剩余 2 天', type: '按需服用' },
]

const healthMetrics = [
  { value: '↓30%', label: '症状指数' },
  { value: '2', label: '本月就诊' },
  { value: '低', label: '风险等级', success: true },
]

function retry() {
  loading.value = true
  error.value = false
  setTimeout(() => { loading.value = false }, 800)
}

onMounted(() => {
  setTimeout(() => { loading.value = false }, 800)
})
</script>

<style scoped>
.state-container { text-align: center; padding: 40px 0; display: flex; flex-direction: column; align-items: center; }

.profile-header { display: flex; align-items: center; gap: var(--gap-lg); flex-wrap: wrap; }
.profile-avatar { width: 72px; height: 72px; border-radius: 50%; background: var(--fg-soft); color: var(--muted); display: grid; place-items: center; font-size: 28px; font-weight: 700; flex-shrink: 0; }
.profile-info h2 { font-size: 22px; margin-bottom: 4px; }
.profile-info p { font-size: 13px; color: var(--muted); }

.profile-meta { display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: var(--gap-md); }
.pm-item .pm-label { font-size: 12px; color: var(--muted); margin-bottom: 4px; }
.pm-item .pm-value { font-size: 15px; font-weight: 500; }

.tag { display: inline-flex; padding: 4px 12px; background: var(--accent-soft); color: var(--accent); border-radius: 999px; font-size: 12px; margin: 3px; }
.tag-neutral { background: var(--fg-soft); color: var(--muted); }

.visit-item { display: flex; align-items: center; gap: var(--gap-md); padding: 14px 0; border-bottom: 1px solid var(--border); }
.visit-item:last-child { border-bottom: 0; }
.vi-date { text-align: center; flex-shrink: 0; }
.vi-date .day { font-size: 20px; font-weight: 700; font-family: var(--font-mono); }
.vi-date .month { font-size: 11px; color: var(--muted); }
.vi-info { flex: 1; }
.vi-info .vi-dept { font-size: 14px; font-weight: 500; }
.vi-info .vi-doc { font-size: 13px; color: var(--muted); margin-top: 2px; }
.vi-status { flex-shrink: 0; }

.health-chips { display: flex; gap: var(--gap-md); text-align: center; }
.metric-chip { flex: 1; padding: 12px; background: var(--accent-bg); border-radius: var(--radius); }
.metric-chip.chip-success { background: var(--success-soft); }

.fade-enter-active, .fade-leave-active { transition: opacity 0.2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; }
</style>
