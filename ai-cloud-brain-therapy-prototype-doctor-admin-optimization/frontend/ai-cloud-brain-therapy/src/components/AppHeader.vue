<template>
  <header class="topnav" role="banner">
    <div class="container topnav-inner">
      <router-link to="/" class="logo" aria-label="鏅烘収浜戣剳璇婄枟棣栭〉">
        <svg viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <circle cx="14" cy="14" r="12"/><path d="M14 8v12M8 14h12"/>
        </svg>
        鏅烘収浜戣剳璇婄枟
      </router-link>
      <nav aria-label="涓诲鑸?>
        <router-link
          v-for="item in navItems"
          :key="item.id"
          :to="item.to"
          :class="{ active: isActive(item.id) }"
        >{{ item.label }}</router-link>
      </nav>
      <div v-if="isLoggedIn" class="user-actions">
        <div class="notification-wrap">
          <button class="notification-btn" type="button" @click="toggleNotifications" aria-label="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7" width="18" height="18">
              <path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0" />
            </svg>
            <span v-if="unreadCount > 0" class="notification-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
          </button>
          <div v-if="notificationsOpen" class="notification-panel">
            <div class="notification-title">通知</div>
            <button
              v-for="message in notifications"
              :key="message.id"
              type="button"
              class="notification-item"
              :class="{ unread: message.status !== 'READ' }"
              @click="readNotification(message)"
            >
              <strong>{{ message.title }}</strong>
              <span>{{ message.content }}</span>
            </button>
            <div v-if="notifications.length === 0" class="notification-empty">暂无通知</div>
          </div>
        </div>
        <div class="user-badge" aria-label="褰撳墠鐢ㄦ埛" @click="$router.push('/profile')">
          <div class="avatar" aria-hidden="true">{{ currentUser?.avatar || '鎮? }}</div>
          <span>{{ currentUser?.name || '鎮ｈ€? }}</span>
          <button class="logout-btn" @click.stop="handleLogout">閫€鍑?/button>
        </div>
      </div>
      <div v-else class="auth-actions">
        <router-link to="/login" class="login-link">鐧诲綍</router-link>
      </div>
    </div>
  </header>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '@/composables/useAuth.js'
import { fetchNotifications, getPatientToken, markNotificationRead } from '@/api/client.js'
import { createNotificationSocket } from '@/api/notificationSocket.js'

const route = useRoute()
const router = useRouter()
const { isLoggedIn, currentUser, logout } = useAuth()
const notifications = ref([])
const unreadCount = ref(0)
const notificationsOpen = ref(false)
let notificationSocket = null

const navItems = [
  { id: 'home', label: '棣栭〉', to: '/' },
  { id: 'triage', label: '鏅鸿兘鍒嗚瘖', to: '/triage' },
  { id: 'registration', label: '鍦ㄧ嚎鎸傚彿', to: '/registration' },
  { id: 'records', label: '鎸傚彿璁板綍', to: '/records' },
  { id: 'profile', label: '涓汉涓績', to: '/profile' }
]

function isActive(id) {
  return route.meta?.navId === id
}

function toggleNotifications() {
  notificationsOpen.value = !notificationsOpen.value
}

async function loadNotifications() {
  if (!getPatientToken()) return
  try {
    const data = await fetchNotifications()
    notifications.value = data?.messages || []
    unreadCount.value = data?.unreadCount || 0
  } catch {
    // 通知失败不影响患者主流程
  }
}

function handleNotificationEvent(event) {
  if (!event || event.type === 'CONNECTED' || event.type === 'PONG' || event.type === 'ACK') return
  if (typeof event.unreadCount === 'number') unreadCount.value = event.unreadCount
  if (event.type === 'READ') {
    notifications.value = notifications.value.map(item => item.id === event.id ? { ...item, status: 'READ', readAt: event.readAt } : item)
    return
  }
  if (event.type === 'NOTIFICATION') {
    notifications.value = [event, ...notifications.value.filter(item => item.id !== event.id)].slice(0, 50)
  }
}

function connectNotifications() {
  if (!getPatientToken()) return
  notificationSocket?.disconnect()
  notificationSocket = createNotificationSocket({
    getToken: getPatientToken,
    onEvent: handleNotificationEvent,
    onError: () => {}
  })
  notificationSocket.connect()
}

async function readNotification(message) {
  if (!message?.id) return
  notificationSocket?.markRead(message.id)
  try {
    await markNotificationRead(message.id)
    await loadNotifications()
  } catch {
    // WebSocket 已读失败时保持页面可用
  }
}

function handleLogout() {
  notificationSocket?.disconnect()
  logout()
  router.push('/login')
}

onMounted(() => {
  if (isLoggedIn.value) {
    loadNotifications()
    connectNotifications()
  }
})

watch(isLoggedIn, value => {
  if (value) {
    loadNotifications()
    connectNotifications()
  } else {
    notificationSocket?.disconnect()
    notifications.value = []
    unreadCount.value = 0
  }
})

onBeforeUnmount(() => {
  notificationSocket?.disconnect()
})
</script>

<style scoped>
.user-actions { display: flex; align-items: center; gap: 10px; }
.notification-wrap { position: relative; }
.notification-btn { position: relative; display: inline-grid; place-items: center; width: 34px; height: 34px; border: 1px solid var(--border); border-radius: 999px; background: var(--surface); color: var(--fg); cursor: pointer; }
.notification-badge { position: absolute; top: -5px; right: -5px; min-width: 16px; height: 16px; padding: 0 4px; border-radius: 999px; background: var(--danger); color: #fff; font-size: 10px; line-height: 16px; text-align: center; }
.notification-panel { position: absolute; right: 0; top: 42px; z-index: 30; width: 300px; max-height: 360px; overflow: auto; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); box-shadow: 0 12px 30px rgba(0,0,0,.12); }
.notification-title { padding: 12px 14px; font-weight: 700; border-bottom: 1px solid var(--border); }
.notification-item { width: 100%; border: 0; border-bottom: 1px solid var(--border); background: transparent; padding: 10px 14px; text-align: left; display: grid; gap: 4px; cursor: pointer; }
.notification-item strong { font-size: 13px; color: var(--fg); }
.notification-item span { font-size: 12px; color: var(--muted); line-height: 1.5; }
.notification-item.unread { background: rgba(10, 132, 92, .08); }
.notification-empty { padding: 18px; color: var(--muted); text-align: center; font-size: 13px; }
.auth-actions { display: flex; align-items: center; }
.login-link { color: var(--accent); font-size: 14px; font-weight: 600; }
.logout-btn { border: 0; background: transparent; color: var(--muted); cursor: pointer; font-size: 12px; padding: 2px 4px; }
.logout-btn:hover { color: var(--danger); }
</style>

