<template>
  <header class="topnav" role="banner">
    <div class="container topnav-inner">
      <!-- 汉堡按钮：≤640px 显示 -->
      <button
        class="nav-toggle"
        type="button"
        :aria-label="drawerOpen ? '关闭导航菜单' : '打开导航菜单'"
        :aria-expanded="drawerOpen"
        aria-controls="patient-mobile-nav"
        @click="drawerOpen = !drawerOpen"
      >
        <svg v-if="!drawerOpen" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <path d="M3 6h14M3 10h14M3 14h14" stroke-linecap="round" />
        </svg>
        <svg v-else viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <path d="M5 5l10 10M15 5L5 15" stroke-linecap="round" />
        </svg>
      </button>

      <!-- logo（不变） -->
      <router-link to="/" class="logo" aria-label="智慧云脑诊疗首页">
        <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <circle cx="14" cy="14" r="12" />
          <path d="M14 8v12M8 14h12" />
        </svg>
        智慧云脑诊疗
      </router-link>

      <!-- 桌面端 nav：>640px 显示 -->
      <nav class="desktop-sidebar" aria-label="主导航">
        <router-link
          v-for="item in navItems"
          :key="item.id"
          :to="item.to"
          :class="{ active: isActive(item.id) }"
        ><span class="portal-nav-icon" v-html="item.icon" aria-hidden="true"></span>{{ item.label }}</router-link>
      </nav>
      <div class="portal-location">患者服务 <span>/</span> <strong>{{ route.meta.title || '就诊首页' }}</strong></div>

      <!-- 桌面端用户区：>640px 显示 -->
      <div v-if="isLoggedIn" class="user-actions">
        <div class="notification-wrap">
          <button class="notification-btn" type="button" @click="toggleNotifications" aria-label="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7" width="18" height="18" aria-hidden="true">
              <path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0" />
            </svg>
            <span v-if="unreadCount > 0" class="notification-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
          </button>
          <div v-if="notificationsOpen" class="notification-panel">
            <div class="notification-title">通知 <span v-if="unreadCount > 0" class="notification-title-count">{{ unreadCount }} 条未读</span></div>
            <div
              v-for="message in unreadNotifications"
              :key="message.id"
              class="notification-item"
              :class="{ 'notification-critical': message.priority === 'CRITICAL' }"
              role="button"
              tabindex="0"
              @click="openNotification(message)"
              @keydown.enter.prevent="openNotification(message)"
              @keydown.space.prevent="openNotification(message)"
            >
              <div class="notification-item-body">
                <strong><span v-if="message.priority === 'CRITICAL'" class="critical-tag">危急值</span>{{ message.title }}</strong>
                <span>{{ message.content }}</span>
              </div>
              <button
                type="button"
                class="notification-mark-read"
                :aria-label="`标记「${message.title}」为已读`"
                title="标记已读"
                @click.stop="markAsReadOnly(message)"
                @keydown.enter.stop
                @keydown.space.stop
              >
                <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="2" width="16" height="16" aria-hidden="true">
                  <path d="M4 10l4 4 8-8" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </button>
              <button
                v-if="message.requiresAck && message.status !== 'ACKED'"
                type="button"
                class="notification-ack"
                aria-label="确认已知晓危急通知"
                title="确认已知晓"
                @click.stop="acknowledge(message)"
              >确认</button>
            </div>
            <div v-if="unreadNotifications.length === 0" class="notification-empty">暂无未读通知</div>
          </div>
        </div>
        <div class="user-badge" aria-label="当前用户" @click="goToProfile">
          <div class="avatar" aria-hidden="true">{{ currentUser?.name?.[0] || '我' }}</div>
          <span>{{ currentUser?.name || '用户' }}</span>
          <button class="logout-btn" @click.stop="handleLogout">退出</button>
        </div>
      </div>
      <div v-else class="auth-actions">
        <router-link to="/login" class="login-link">登录</router-link>
      </div>
    </div>

    <!-- 移动端抽屉 -->
    <el-drawer
      v-model="drawerOpen"
      direction="rtl"
      size="100%"
      :with-header="false"
      :close-on-click-modal="true"
      destroy-on-close
      aria-label="导航菜单"
      append-to-body
    >
      <div id="patient-mobile-nav" class="mobile-nav">
        <!-- 区段 ① 头部品牌 -->
        <div class="mobile-nav-head">
          <router-link to="/" class="mobile-nav-brand" @click="closeDrawer">
            <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <circle cx="14" cy="14" r="12" />
              <path d="M14 8v12M8 14h12" />
            </svg>
            智慧云脑诊疗
          </router-link>
          <button class="mobile-nav-close" type="button" aria-label="关闭导航菜单" @click="closeDrawer">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <path d="M5 5l10 10M15 5L5 15" stroke-linecap="round" />
            </svg>
          </button>
        </div>

        <!-- 区段 ② 主导航 -->
        <nav class="mobile-nav-list" aria-label="移动端主导航">
          <router-link
            v-for="item in navItems"
            :key="item.id"
            :to="item.to"
            class="mobile-nav-item"
            :class="{ active: isActive(item.id) }"
            @click="closeDrawer"
          >
            <span class="mobile-nav-icon" v-html="item.icon" aria-hidden="true"></span>
            <span>{{ item.label }}</span>
          </router-link>
        </nav>

        <!-- 区段 ③ 用户区 -->
        <div class="mobile-nav-foot">
          <template v-if="isLoggedIn">
            <button class="mobile-nav-user" type="button" @click="goProfile">
              <div class="avatar" aria-hidden="true">{{ currentUser?.name?.[0] || '我' }}</div>
              <span>{{ currentUser?.name || '用户' }}</span>
            </button>
            <button class="mobile-nav-logout" type="button" @click="handleLogout">退出登录</button>
          </template>
          <router-link v-else to="/login" class="mobile-nav-login" @click="closeDrawer">
            登录
          </router-link>
        </div>
      </div>
    </el-drawer>
  </header>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { storeToRefs } from 'pinia'
import { useAuth } from '@/composables/useAuth'
import { useAppStore } from '@/stores/useAppStore'
import type { NotificationItem } from '@/types'
import { createNotificationSocket } from '@/api/notificationSocket'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const { isLoggedIn, currentUser, unreadCount } = storeToRefs(appStore)
const { logout, getPatientToken, fetchNotifications, markNotificationRead, acknowledgeNotification } = useAuth()
const notifications = ref<NotificationItem[]>([])
const notificationsOpen = ref(false)
/** 面板仅展示未读通知（后端原生格式：readAt 为空 + status 不是已读状态 = 未读） */
const unreadNotifications = computed(() => notifications.value.filter(n =>
  !n.readAt && !['READ', 'COMPLETED', 'ACKED'].includes(n.status || '')
))
let notificationSocket: { disconnect: () => void; connect: () => void; markRead: (id: string) => void } | null = null

/** 根据 messageType 映射跳转路由 */
const notificationRouteMap: Record<string, string> = {
  EXAM_RESULT_COMPLETED: '/records/test-results',
  LAB_RESULT_COMPLETED: '/records/test-results',
  REGISTRATION_REMINDER: '/records',
  REGISTRATION_CONFIRMED: '/records',
  PRESCRIPTION_CREATED: '/records/prescriptions',
  PRESCRIPTION_DISPENSED: '/records/prescriptions',
  MEDICAL_RECORD_CREATED: '/records/medical',
  TRAINING_CONSENT_REQUEST: '/profile/training-consents',
  TRAINING_CONSENT: '/profile/training-consents',
}

// 移动端抽屉状态
const drawerOpen = ref(false)

// navItems 增加 icon 字段（内联 SVG 字符串，stroke="currentColor" 跟随 .mobile-nav-item 颜色）
const navItems = [
  {
    id: 'home',
    label: '就诊首页',
    to: '/',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M3 10l7-6 7 6v7a1 1 0 0 1-1 1h-4v-5H8v5H4a1 1 0 0 1-1-1v-7z" stroke-linejoin="round" stroke-linecap="round" /></svg>',
  },
  {
    id: 'triage',
    label: '智能分诊',
    to: '/triage',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M10 3v3M10 14v3M3 10h3M14 10h3M5.5 5.5l2 2M12.5 12.5l2 2M5.5 14.5l2-2M12.5 7.5l2-2" stroke-linecap="round" /></svg>',
  },
  {
    id: 'companion',
    label: '健康副驾',
    to: '/profile/companion',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M10 17s-6-3.8-6-8.8A3.2 3.2 0 0 1 10 6a3.2 3.2 0 0 1 6 2.2C16 13.2 10 17 10 17Z" stroke-linejoin="round" /><path d="M7.2 10.5h5.6M10 7.7v5.6" stroke-linecap="round" /></svg>',
  },
  {
    id: 'registration',
    label: '预约挂号',
    to: '/registration',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><rect x="3" y="5" width="14" height="12" rx="1.5" /><path d="M3 9h14M7 3v4M13 3v4" stroke-linecap="round" /></svg>',
  },
  {
    id: 'records',
    label: '诊疗记录',
    to: '/records',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M5 3h7l3 3v11a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z" stroke-linejoin="round" /><path d="M7 8h6M7 11h6M7 14h4" stroke-linecap="round" /></svg>',
  },
  {
    id: 'health', label: '健康管理', to: '/profile/health-trends',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M2 10h4l2-5 4 10 2-5h4" stroke-linecap="round" stroke-linejoin="round"/></svg>',
  },
  {
    id: 'profile',
    label: '个人资料',
    to: '/profile',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="10" cy="7" r="3" /><path d="M3.5 17c0-3.5 3-5.5 6.5-5.5s6.5 2 6.5 5.5" stroke-linecap="round" /></svg>',
  },
]

function isActive(id: string) {
  return route.meta?.navId === id
}

// 抽屉控制
function closeDrawer() {
  drawerOpen.value = false
}
function goProfile() {
  closeDrawer()
  router.push('/profile')
}
function goToProfile() {
  router.push('/profile')
}

// 路由变化自动关闭抽屉
watch(
  () => route.path,
  () => {
    drawerOpen.value = false
  }
)

// 通知
function toggleNotifications() {
  notificationsOpen.value = !notificationsOpen.value
  // 每次打开面板时从 REST API 重新加载，确保列表与小红点一致
  if (notificationsOpen.value) {
    loadNotifications()
  }
}

async function loadNotifications() {
  if (!getPatientToken()) return
  try {
    const data = await fetchNotifications()
    // 后端字段名为 messages（非 items），兼容两种格式
    const list = data?.messages || data?.items || []
    notifications.value = list
    appStore.setUnreadCount(data?.unreadCount || 0)
  } catch {
    /* 通知失败不影响患者主流程 */
  }
}

function handleNotificationEvent(event: { type?: string; unreadCount?: number; id?: number; readAt?: string; title?: string; content?: string; priority?: string; targetPath?: string; targetType?: string; targetId?: string | number; requiresAck?: boolean; expiresAt?: string }) {
  if (!event || event.type === 'CONNECTED' || event.type === 'PONG' || event.type === 'ACK') return
  if (typeof event.unreadCount === 'number') appStore.setUnreadCount(event.unreadCount)
  if (event.type === 'READ') {
    notifications.value = notifications.value.map((item) =>
      item.id === event.id ? { ...item, readAt: event.readAt || new Date().toISOString(), status: 'READ' } : item
    )
    return
  }
  if (event.type === 'NOTIFICATION') {
    const isNew = !notifications.value.some((item) => item.id === event.id)
    if (!isNew) return
    const newItem: NotificationItem = {
      id: event.id ?? Date.now(),
      eventId: (event as any).eventId || '',
      messageType: (event as any).messageType || '',
      title: event.title ?? '',
      content: event.content ?? '',
      status: (event as any).status || '',
      readAt: event.readAt || null,
      deliveryStatus: (event as any).deliveryStatus || 'DELIVERED',
      createdAt: (event as any).createdAt || new Date().toISOString(),
      priority: event.priority || 'NORMAL',
      targetPath: event.targetPath || null,
      targetType: event.targetType || null,
      targetId: event.targetId || null,
      requiresAck: Boolean(event.requiresAck),
      expiresAt: event.expiresAt || null,
    }
    notifications.value = [newItem, ...notifications.value.filter((item) => item.id !== newItem.id)].slice(0, 50)
    return
  }
  // 降级：WebSocket 事件未携带通知数据，但小红点显示有未读
  // 主动从 REST API 重新加载通知列表
  if (unreadCount.value > 0 && notifications.value.length === 0) {
    loadNotifications()
  }
}

function connectNotifications() {
  if (!getPatientToken()) return
  notificationSocket?.disconnect()
  notificationSocket = createNotificationSocket({
    getToken: getPatientToken,
    onEvent: handleNotificationEvent,
    onError: () => {},
  })
  notificationSocket?.connect()
}

async function markAsReadCore(message: { id: number }) {
  if (!message?.id) return
  // 乐观 UI：立即从未读列表移除
  notifications.value = notifications.value.map((n) =>
    n.id === message.id ? { ...n, readAt: new Date().toISOString(), status: 'READ' } : n
  )
  if (unreadCount.value > 0) appStore.setUnreadCount(unreadCount.value - 1)
  notificationSocket?.markRead(String(message.id))
  try {
    await markNotificationRead(message.id)
  } catch {
    /* 服务端失败下次 loadNotifications 会同步回真实状态 */
  }
}

/** 点卡片：标已读 + 关面板 + 跳转 */
async function openNotification(message: { id: number; messageType?: string; targetPath?: string | null }) {
  await markAsReadCore(message)
  notificationsOpen.value = false
  const path = message.targetPath || notificationRouteMap[message.messageType || ''] || ''
  if (path) router.push(path)
}

/** 点右侧对勾：仅标已读，不跳转，不关面板 */
async function markAsReadOnly(message: { id: number }) {
  await markAsReadCore(message)
}

async function acknowledge(message: NotificationItem) {
  try {
    await acknowledgeNotification(message.id)
    notifications.value = notifications.value.map(item => item.id === message.id ? { ...item, status: 'ACKED', readAt: item.readAt || new Date().toISOString() } : item)
    if (!message.readAt) appStore.setUnreadCount(Math.max(0, unreadCount.value - 1))
  } catch {
    /* 后端失败时保留未确认状态，避免给患者虚假的成功反馈 */
  }
}

function handleLogout() {
  notificationSocket?.disconnect()
  for (const key of ['latestRegistrationId', 'latestTriageId', 'latestTriageResult', 'triageDept', 'triageDoctor', 'triageBookingId']) sessionStorage.removeItem(key)
  logout()
  router.push('/login')
}

onMounted(() => {
  if (isLoggedIn.value) {
    loadNotifications()
    connectNotifications()
  }
})

watch(isLoggedIn, (value) => {
  if (value) {
    loadNotifications()
    connectNotifications()
  } else {
    notificationSocket?.disconnect()
    notifications.value = []
    appStore.setUnreadCount(0)
  }
})

onBeforeUnmount(() => {
  notificationSocket?.disconnect()
})
</script>

<style scoped>
.user-actions { display: flex; align-items: center; gap: 10px; }
.user-badge { display: flex; align-items: center; gap: 6px; cursor: pointer; }
.notification-wrap { position: relative; }
.notification-btn { position: relative; display: inline-grid; place-items: center; width: 34px; height: 34px; border: 1px solid var(--border); border-radius: 999px; background: var(--surface); color: var(--fg); cursor: pointer; }
.notification-badge { position: absolute; top: -5px; right: -5px; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 999px; background: var(--danger); color: #fff; font-size: 10px; line-height: 16px; text-align: center; }
.notification-panel { position: absolute; right: 0; top: 42px; z-index: 30; width: 300px; max-height: 360px; overflow: auto; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); box-shadow: 0 12px 30px rgba(0,0,0,.12); }
.notification-title { padding: 12px 14px; font-weight: 700; border-bottom: 1px solid var(--border); display: flex; align-items: center; gap: 6px; }
.notification-title-count { font-weight: 400; font-size: 12px; color: var(--muted); }
.notification-item { width: 100%; border-bottom: 1px solid var(--border); background: transparent; padding: 10px 14px; text-align: left; display: flex; align-items: center; gap: 10px; cursor: pointer; }
.notification-item:hover { background: rgba(10, 132, 92, .04); }
.notification-critical { border-left: 3px solid var(--danger); background: rgba(190, 46, 46, .06); }
.critical-tag { display: inline-block; margin-right: 5px; padding: 2px 5px; border-radius: 3px; background: var(--danger); color: #fff; font-size: 10px; font-weight: 700; }
.notification-item:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; }
.notification-item-body { flex: 1 1 auto; min-width: 0; display: grid; gap: 4px; }
.notification-item-body strong { font-size: 13px; color: var(--fg); }
.notification-item-body span { font-size: 12px; color: var(--muted); line-height: 1.5; overflow: hidden; text-overflow: ellipsis; display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; }
.notification-mark-read { flex: 0 0 auto; display: inline-grid; place-items: center; width: 26px; height: 26px; border: 1px solid var(--border); border-radius: 999px; background: var(--surface); color: var(--muted); cursor: pointer; padding: 0; }
.notification-mark-read:hover { color: var(--accent); border-color: var(--accent); background: rgba(10, 132, 92, .08); }
.notification-ack { flex: 0 0 auto; border: 1px solid var(--danger); border-radius: 4px; background: transparent; color: var(--danger); cursor: pointer; padding: 4px 6px; font-size: 11px; }
.notification-ack:hover { background: var(--danger); color: #fff; }
.notification-mark-read:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.notification-empty { padding: 18px; color: var(--muted); text-align: center; font-size: 13px; }
.auth-actions { display: flex; align-items: center; }
.login-link { color: var(--accent); font-size: 14px; font-weight: 600; }
.logout-btn { border: 0; background: transparent; color: var(--muted); cursor: pointer; font-size: 12px; padding: 2px 4px; }
.logout-btn:hover { color: var(--danger); }

</style>
