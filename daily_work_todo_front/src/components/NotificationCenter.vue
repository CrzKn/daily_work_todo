<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { notificationApi } from '../api/notification'

const TYPE_LABELS = {
  DEADLINE_SOON: '临近截止',
  OVERDUE: '已逾期',
  PERIODIC_SUCCESS: '周期生成',
  PERIODIC_FAIL: '生成失败',
}

const root = ref(null)
const open = ref(false)
const loading = ref(false)
const error = ref('')
const notifications = ref([])
const unread = ref(0)
let pollTimer = null

const badgeText = computed(() => (unread.value > 99 ? '99+' : String(unread.value)))

async function refreshUnreadCount() {
  try {
    unread.value = await notificationApi.unreadCount()
  } catch (e) {
    // 角标刷新失败不打断操作，保持上一次数值
  }
}

async function refreshList() {
  loading.value = true
  error.value = ''
  try {
    notifications.value = await notificationApi.list({ limit: 50 })
    unread.value = notifications.value.filter((item) => item.readStatus === 0).length
  } catch (e) {
    error.value = `通知加载失败：${e.message}`
  } finally {
    loading.value = false
  }
}

function toggle() {
  open.value = !open.value
  if (open.value) refreshList()
}

async function markRead(item) {
  if (item.readStatus !== 0) return
  try {
    await notificationApi.markRead(item.notificationId)
    item.readStatus = 1
    unread.value = Math.max(0, unread.value - 1)
  } catch (e) {
    error.value = `标记已读失败：${e.message}`
  }
}

async function markAllRead() {
  if (unread.value === 0) return
  try {
    await notificationApi.markAllRead()
    notifications.value.forEach((item) => {
      item.readStatus = 1
    })
    unread.value = 0
  } catch (e) {
    error.value = `全部已读失败：${e.message}`
  }
}

function typeLabel(type) {
  return TYPE_LABELS[type] ?? type
}

/** 通知类型映射为样式后缀，如 DEADLINE_SOON → deadline-soon */
function typeClass(type) {
  return (type ?? '').toLowerCase().replace(/_/g, '-')
}

function relativeTime(value) {
  if (!value) return ''
  const diff = Date.now() - new Date(value).getTime()
  if (diff < 60 * 1000) return '刚刚'
  if (diff < 60 * 60 * 1000) return `${Math.floor(diff / (60 * 1000))} 分钟前`
  if (diff < 24 * 60 * 60 * 1000) return `${Math.floor(diff / (60 * 60 * 1000))} 小时前`
  return `${Math.floor(diff / (24 * 60 * 60 * 1000))} 天前`
}

function onDocumentClick(event) {
  if (open.value && root.value && !root.value.contains(event.target)) {
    open.value = false
  }
}

onMounted(() => {
  refreshUnreadCount()
  // 每 60 秒刷新一次未读角标，保证定时扫描产生的通知能及时出现
  pollTimer = setInterval(refreshUnreadCount, 60 * 1000)
  document.addEventListener('click', onDocumentClick)
})

onBeforeUnmount(() => {
  if (pollTimer) clearInterval(pollTimer)
  document.removeEventListener('click', onDocumentClick)
})
</script>

<template>
  <div ref="root" class="notification-center">
    <button type="button" class="bell-btn" :class="{ active: open }" @click.stop="toggle">
      <svg
        class="bell-icon"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.8"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
        <path d="M13.73 21a2 2 0 0 1-3.46 0" />
      </svg>
      <span>通知</span>
      <span v-if="unread > 0" class="bell-badge">{{ badgeText }}</span>
    </button>

    <div v-if="open" class="notification-panel" @click.stop>
      <div class="panel-header">
        <span class="panel-title">通知中心</span>
        <button type="button" class="panel-link" :disabled="unread === 0" @click="markAllRead">
          全部已读
        </button>
      </div>

      <p v-if="error" class="panel-error">{{ error }}</p>

      <div class="panel-body">
        <p v-if="loading" class="panel-tip">加载中…</p>
        <p v-else-if="notifications.length === 0" class="panel-tip">暂无通知</p>
        <template v-else>
          <div
            v-for="item in notifications"
            :key="item.notificationId"
            class="notification-item"
            :class="{ unread: item.readStatus === 0 }"
            @click="markRead(item)"
          >
            <div class="item-head">
              <span class="item-dot" :class="typeClass(item.type)"></span>
              <span class="item-title">{{ item.title }}</span>
              <span class="item-time">{{ relativeTime(item.createdTime) }}</span>
            </div>
            <div class="item-content">{{ item.content }}</div>
            <div class="item-type">{{ typeLabel(item.type) }}</div>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<style scoped>
.notification-center {
  position: relative;
}

.bell-btn {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  font-size: 14px;
  font-family: inherit;
  color: var(--sidebar-text);
  background: none;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  text-align: left;
  transition: background 0.2s;
}

.bell-btn:hover {
  background: var(--sidebar-hover);
}

.bell-btn.active {
  background: var(--accent);
  color: var(--on-accent);
}

.bell-icon {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
}

.bell-badge {
  margin-left: auto;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 18px;
  text-align: center;
  color: #ffffff;
  background: var(--danger);
  border-radius: 9px;
  box-sizing: border-box;
}

.notification-panel {
  position: fixed;
  left: 232px;
  bottom: 16px;
  z-index: 60;
  width: 360px;
  max-height: 60vh;
  display: flex;
  flex-direction: column;
  background: var(--bg-card);
  border-radius: 8px;
  box-shadow: var(--shadow-pop);
  overflow: hidden;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border);
}

.panel-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.panel-link {
  padding: 0;
  font-size: 13px;
  font-family: inherit;
  color: var(--accent);
  background: transparent;
  border: none;
  cursor: pointer;
}

.panel-link:disabled {
  color: var(--text-faint);
  cursor: default;
}

.panel-link:not(:disabled):hover {
  text-decoration: underline;
}

.panel-error {
  margin: 0;
  padding: 8px 16px;
  font-size: 12px;
  color: var(--error-text-strong);
  background: var(--error-soft);
}

.panel-body {
  flex: 1;
  overflow-y: auto;
}

.panel-tip {
  margin: 0;
  padding: 32px 0;
  font-size: 13px;
  color: var(--text-faint);
  text-align: center;
}

.notification-item {
  position: relative;
  padding: 10px 16px;
  border-bottom: 1px solid var(--border-weak);
  cursor: pointer;
  transition: background 0.2s;
}

.notification-item:hover {
  background: var(--bg-subtle);
}

.notification-item.unread {
  background: var(--accent-soft);
}

.notification-item.unread:hover {
  background: var(--accent-soft-strong);
}

/* 未读左侧强调竖条 */
.notification-item.unread::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--accent);
}

.item-head {
  display: flex;
  align-items: center;
  gap: 6px;
}

.item-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: var(--text-faint);
}

.item-dot.deadline-soon {
  background: #f59e0b;
}

.item-dot.overdue,
.item-dot.periodic-fail {
  background: #ef4444;
}

.item-dot.periodic-success {
  background: #10b981;
}

.item-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-regular);
}

.notification-item.unread .item-title {
  font-weight: 700;
  color: var(--accent-text);
}

.item-time {
  margin-left: auto;
  font-size: 11px;
  color: var(--text-faint);
  flex-shrink: 0;
}

.item-content {
  margin-top: 4px;
  padding-left: 12px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-regular);
  word-break: break-all;
}

.item-type {
  margin-top: 4px;
  padding-left: 12px;
  font-size: 11px;
  color: var(--text-faint);
}
</style>
