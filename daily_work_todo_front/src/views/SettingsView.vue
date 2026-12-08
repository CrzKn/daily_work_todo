<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import TagManage from './TagManage.vue'
import StatusManage from './StatusManage.vue'
import PriorityManage from './PriorityManage.vue'
import DataManage from './DataManage.vue'
import ThemeSettings from '../components/ThemeSettings.vue'

const sections = [
  {
    id: 'tag',
    name: '标签管理',
    icon: 'M20.59 13.41 13.42 20.58a2 2 0 0 1-2.83 0L2 12V2h10l8.59 8.59a2 2 0 0 1 0 2.82ZM7 7h.01',
  },
  {
    id: 'status',
    name: '任务状态管理',
    icon: 'M22 11.08V12a10 10 0 1 1-5.93-9.14M22 4 12 14.01l-3-3',
  },
  {
    id: 'priority',
    name: '任务优先级管理',
    icon: 'M6 20V10M12 20V4M18 20v-6',
  },
  {
    id: 'data',
    name: '数据导入导出',
    icon: 'M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3',
  },
  {
    id: 'appearance',
    name: '外观设置',
    icon: 'M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79Z',
  },
]

const sectionComponents = {
  tag: TagManage,
  status: StatusManage,
  priority: PriorityManage,
  data: DataManage,
  appearance: ThemeSettings,
}

// 任务状态管理默认隐藏，输入密码后解锁；仅控制前端入口，不构成安全鉴权
const STATUS_MANAGER_PASSWORD = 'admin'
const STATUS_UNLOCK_KEY = 'dwt:statusManagerUnlocked'

function readStatusUnlocked() {
  try {
    return window.sessionStorage.getItem(STATUS_UNLOCK_KEY) === '1'
  } catch (e) {
    return false
  }
}

const statusUnlocked = ref(readStatusUnlocked())
const statusPassword = ref('')
const statusPasswordError = ref('')
const visibleSections = computed(() =>
  sections.filter((section) => section.id !== 'status' || statusUnlocked.value),
)

// 子页面记录在 hash 中（如 #/settings/status）；
// hash 丢失时回退到本标签页上次访问的子页面
const STORAGE_KEY = 'dwt:settingsSection'

function isSectionId(id) {
  // 未解锁时，即使 hash 指向状态管理也回落到默认子页面
  if (id === 'status' && !statusUnlocked.value) return false
  return sections.some((s) => s.id === id)
}

function sectionIdFromHash() {
  const id = window.location.hash.replace(/^#\/?/, '').split('/')[1]
  return isSectionId(id) ? id : sections[0].id
}

function initialSectionId() {
  const hashId = window.location.hash.replace(/^#\/?/, '').split('/')[1]
  if (isSectionId(hashId)) return hashId
  try {
    const saved = window.sessionStorage.getItem(STORAGE_KEY)
    if (saved && isSectionId(saved)) return saved
  } catch (e) {
    // 存储不可用时忽略，退回默认子页面
  }
  return sections[0].id
}

function rememberSection(id) {
  try {
    window.sessionStorage.setItem(STORAGE_KEY, id)
  } catch (e) {
    // 存储不可用时忽略
  }
}

const activeSection = ref(initialSectionId())
const activeComponent = computed(() => sectionComponents[activeSection.value] ?? null)

function selectSection(id) {
  if (id === 'status' && !statusUnlocked.value) return
  if (activeSection.value !== id) {
    activeSection.value = id
    rememberSection(id)
    window.location.hash = `#/settings/${id}`
  }
}

function unlockStatusManager() {
  if (statusPassword.value !== STATUS_MANAGER_PASSWORD) {
    statusPasswordError.value = '密码错误'
    return
  }
  statusUnlocked.value = true
  statusPassword.value = ''
  statusPasswordError.value = ''
  try {
    window.sessionStorage.setItem(STATUS_UNLOCK_KEY, '1')
  } catch (e) {
    // 存储不可用时仅本次会话生效
  }
  selectSection('status')
}

function lockStatusManager() {
  statusUnlocked.value = false
  try {
    window.sessionStorage.removeItem(STATUS_UNLOCK_KEY)
  } catch (e) {
    // 存储不可用时忽略
  }
  if (activeSection.value === 'status') selectSection('tag')
}

function syncFromHash() {
  activeSection.value = sectionIdFromHash()
  rememberSection(activeSection.value)
}

onMounted(() => {
  window.addEventListener('hashchange', syncFromHash)
  // 记录本次进入的子页面，供 hash 丢失时恢复
  rememberSection(activeSection.value)
  // 首次进入设置页时补齐子页面地址
  if (window.location.hash !== `#/settings/${activeSection.value}`) {
    window.history.replaceState(null, '', `#/settings/${activeSection.value}`)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('hashchange', syncFromHash)
})
</script>

<template>
  <div class="settings">
    <aside class="settings-nav">
      <div class="settings-nav-title">设置</div>
      <div
        v-for="section in visibleSections"
        :key="section.id"
        class="settings-nav-item"
        :class="{ active: activeSection === section.id }"
        @click="selectSection(section.id)"
      >
        <svg
          class="settings-nav-icon"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="1.8"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <path :d="section.icon" />
        </svg>
        <span>{{ section.name }}</span>
      </div>

      <div class="settings-unlock">
        <template v-if="!statusUnlocked">
          <input
            v-model="statusPassword"
            type="password"
            class="settings-unlock-input"
            placeholder="输入密码解锁状态管理"
            autocomplete="off"
            @keyup.enter="unlockStatusManager"
          />
          <button type="button" class="settings-unlock-btn" @click="unlockStatusManager">解锁</button>
          <div v-if="statusPasswordError" class="settings-unlock-error">{{ statusPasswordError }}</div>
        </template>
        <button v-else type="button" class="settings-lock-btn" @click="lockStatusManager">
          隐藏任务状态管理
        </button>
      </div>
    </aside>

    <main class="settings-content">
      <component :is="activeComponent" v-if="activeComponent" />
    </main>
  </div>
</template>

<style scoped>
.settings {
  display: flex;
  height: 100%;
  background: var(--bg-page);
}

.settings-nav {
  width: 200px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px 8px;
  background: var(--bg-card);
  border-right: 1px solid var(--border);
  box-sizing: border-box;
}

.settings-nav-title {
  padding: 4px 12px 12px;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.settings-nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-secondary);
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}

.settings-nav-item:hover {
  background: var(--bg-subtle);
}

.settings-nav-item.active {
  background: var(--bg-muted);
  color: var(--text-primary);
  font-weight: 600;
}

.settings-nav-icon {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
  color: var(--text-muted);
}

.settings-nav-item.active .settings-nav-icon {
  color: var(--text-primary);
}

.settings-unlock {
  margin-top: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.settings-unlock-input {
  width: 100%;
  box-sizing: border-box;
  padding: 7px 10px;
  font-size: 13px;
  color: var(--text-primary);
  background: var(--bg-page);
  border: 1px solid var(--border);
  border-radius: 6px;
  outline: none;
}

.settings-unlock-input:focus {
  border-color: var(--text-muted);
}

.settings-unlock-btn {
  padding: 7px 10px;
  font-size: 13px;
  color: var(--text-secondary);
  background: var(--bg-muted);
  border: 1px solid var(--border);
  border-radius: 6px;
  cursor: pointer;
}

.settings-unlock-btn:hover {
  color: var(--text-primary);
  background: var(--bg-subtle);
}

.settings-unlock-error {
  font-size: 12px;
  color: #ef4444;
}

.settings-lock-btn {
  padding: 7px 10px;
  font-size: 12px;
  color: var(--text-muted);
  background: transparent;
  border: 1px dashed var(--border);
  border-radius: 6px;
  cursor: pointer;
}

.settings-lock-btn:hover {
  color: var(--text-secondary);
  background: var(--bg-subtle);
}

.settings-content {
  flex: 1;
  min-width: 0;
  overflow: hidden;
}
</style>
