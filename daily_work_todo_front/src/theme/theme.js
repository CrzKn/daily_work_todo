import { ref } from 'vue'

const THEME_KEY = 'dwt:theme'

// 目前提供两套配色：纯白（浅色）与墨黑（深色）
export const THEMES = [
  { id: 'light', mode: 'light', name: '纯白' },
  { id: 'dark', mode: 'dark', name: '墨黑' },
]

function isThemeId(id) {
  return THEMES.some((t) => t.id === id)
}

function readStoredTheme() {
  try {
    const saved = window.localStorage.getItem(THEME_KEY)
    return isThemeId(saved) ? saved : 'light'
  } catch (e) {
    // 存储不可用时使用默认浅色
    return 'light'
  }
}

export const theme = ref(readStoredTheme())

function applyTheme(id) {
  document.documentElement.dataset.theme = id
}

// 应用启动时调用，把已保存的主题写入根节点，避免深色用户首帧闪白
export function initTheme() {
  applyTheme(theme.value)
}

export function setTheme(id) {
  if (!isThemeId(id)) return
  theme.value = id
  try {
    window.localStorage.setItem(THEME_KEY, id)
  } catch (e) {
    // 存储不可用时仅当前会话生效
  }
  applyTheme(id)
}

export function useTheme() {
  return { theme, setTheme, THEMES }
}
