<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  modelValue: { type: String, default: '' },
  // 'date' 输出 YYYY-MM-DD；'datetime' 输出 YYYY-MM-DDTHH:mm
  type: { type: String, default: 'date' },
  min: { type: String, default: '' },
  inputId: { type: String, default: '' },
  inputClass: { type: String, default: '' },
  placeholder: { type: String, default: '' },
})

const emit = defineEmits(['update:modelValue'])

const WEEK_LABELS = ['日', '一', '二', '三', '四', '五', '六']
const HOURS = Array.from({ length: 24 }, (_, i) => i)
const MINUTES = Array.from({ length: 60 }, (_, i) => i)

const open = ref(false)
const triggerRef = ref(null)
const panelStyle = ref({})
const view = ref(currentView())
const hour = ref(0)
const minute = ref(0)
// 面板视图：day 日期网格、year 年份网格、month 月份网格
const mode = ref('day')
const yearStart = ref(0)

function pad(n) {
  return String(n).padStart(2, '0')
}

function currentView() {
  const now = new Date()
  return { year: now.getFullYear(), month: now.getMonth() }
}

// 解析外部值：日期取年月日，日期时间额外取时分
function parseValue(value) {
  if (!value) return null
  const match = String(value).match(/^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?/)
  if (!match) return null
  return {
    year: Number(match[1]),
    month: Number(match[2]) - 1,
    day: Number(match[3]),
    hour: match[4] === undefined ? null : Number(match[4]),
    minute: match[5] === undefined ? null : Number(match[5]),
  }
}

const parsed = computed(() => parseValue(props.modelValue))

const displayText = computed(() => {
  const value = parsed.value
  if (!value) return ''
  const date = `${value.year}-${pad(value.month + 1)}-${pad(value.day)}`
  if (props.type !== 'datetime') return date
  return `${date} ${pad(value.hour ?? 0)}:${pad(value.minute ?? 0)}`
})

const placeholderText = computed(
  () => props.placeholder || (props.type === 'datetime' ? '选择日期时间' : '选择日期'),
)

// 同步外部值到面板：月份定位到已选月份，时分取已选值
watch(
  parsed,
  (value) => {
    if (!value) return
    view.value = { year: value.year, month: value.month }
    if (value.hour !== null) hour.value = value.hour
    if (value.minute !== null) minute.value = value.minute
  },
  { immediate: true },
)

const minDate = computed(() => {
  const value = parseValue(props.min)
  if (!value) return null
  return new Date(value.year, value.month, value.day).getTime()
})

const cells = computed(() => {
  const first = new Date(view.value.year, view.value.month, 1)
  const days = new Date(view.value.year, view.value.month + 1, 0).getDate()
  const list = []
  for (let i = 0; i < first.getDay(); i++) list.push(null)
  for (let day = 1; day <= days; day++) list.push(day)
  return list
})

// 年份网格：按 12 年一页展示
const yearCells = computed(() =>
  Array.from({ length: 12 }, (_, i) => yearStart.value + i),
)

const headerText = computed(() => {
  if (mode.value === 'year') return `${yearStart.value}年 - ${yearStart.value + 11}年`
  if (mode.value === 'month') return `${view.value.year}年`
  return `${view.value.year}年${view.value.month + 1}月`
})

function onTitleClick() {
  if (mode.value === 'day') {
    yearStart.value = Math.floor(view.value.year / 12) * 12
    mode.value = 'year'
  } else if (mode.value === 'month') {
    yearStart.value = Math.floor(view.value.year / 12) * 12
    mode.value = 'year'
  }
}

function selectYear(year) {
  view.value = { year, month: view.value.month }
  mode.value = 'month'
}

function selectMonth(month) {
  view.value = { year: view.value.year, month }
  mode.value = 'day'
}

function shiftHeader(step) {
  if (mode.value === 'year') {
    yearStart.value += step * 12
    return
  }
  if (mode.value === 'month') {
    view.value = { year: view.value.year + step, month: view.value.month }
    return
  }
  shiftMonth(step)
}

function toggle() {
  if (open.value) {
    open.value = false
    return
  }
  const trigger = triggerRef.value
  if (trigger) {
    const rect = trigger.getBoundingClientRect()
    const panelWidth = 288
    const panelHeight = props.type === 'datetime' ? 436 : 392
    const left = Math.min(rect.left, window.innerWidth - panelWidth - 8)
    const openUp = rect.bottom + panelHeight + 8 > window.innerHeight && rect.top > panelHeight
    panelStyle.value = {
      left: `${Math.max(8, left)}px`,
      top: openUp ? `${rect.top - panelHeight - 6}px` : `${rect.bottom + 6}px`,
    }
  }
  if (!parsed.value) {
    view.value = currentView()
    const now = new Date()
    hour.value = now.getHours()
    minute.value = now.getMinutes()
  }
  mode.value = 'day'
  open.value = true
}

function formatDay(day) {
  const date = `${view.value.year}-${pad(view.value.month + 1)}-${pad(day)}`
  if (props.type !== 'datetime') return date
  return `${date}T${pad(hour.value)}:${pad(minute.value)}`
}

function isDisabled(day) {
  if (!minDate.value) return false
  return new Date(view.value.year, view.value.month, day).getTime() < minDate.value
}

function isSelected(day) {
  const value = parsed.value
  if (!value) return false
  return value.year === view.value.year && value.month === view.value.month && value.day === day
}

function selectDay(day) {
  if (day === null || isDisabled(day)) return
  emit('update:modelValue', formatDay(day))
}

// 点击「确认」关闭面板，日期在选中时已实时回填
function confirm() {
  mode.value = 'day'
  open.value = false
}

function onTimeChange() {
  const value = parsed.value
  if (value) {
    emit('update:modelValue', `${value.year}-${pad(value.month + 1)}-${pad(value.day)}T${pad(hour.value)}:${pad(minute.value)}`)
    return
  }
  const now = new Date()
  emit('update:modelValue', `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}T${pad(hour.value)}:${pad(minute.value)}`)
}

function shiftMonth(step) {
  const date = new Date(view.value.year, view.value.month + step, 1)
  view.value = { year: date.getFullYear(), month: date.getMonth() }
}

function selectToday() {
  const now = new Date()
  const date = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  emit('update:modelValue', props.type === 'datetime' ? `${date}T${pad(hour.value)}:${pad(minute.value)}` : date)
  view.value = currentView()
  mode.value = 'day'
  open.value = false
}

function clear() {
  emit('update:modelValue', '')
  mode.value = 'day'
  open.value = false
}

function onKeydown(e) {
  if (e.key === 'Escape' && open.value) {
    open.value = false
    e.stopPropagation()
  }
}

function onScrollClose() {
  if (open.value) open.value = false
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('scroll', onScrollClose, true)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('scroll', onScrollClose, true)
})
</script>

<template>
  <button
    :id="inputId || undefined"
    ref="triggerRef"
    type="button"
    class="dp-trigger"
    :class="inputClass"
    aria-haspopup="dialog"
    :aria-expanded="open"
    @click="toggle"
  >
    <span class="dp-trigger-text" :class="{ placeholder: !displayText }">
      {{ displayText || placeholderText }}
    </span>
    <svg class="dp-trigger-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <rect x="3" y="4" width="18" height="17" rx="2" />
      <path d="M8 2v4M16 2v4M3 9h18" />
    </svg>
  </button>

  <Teleport to="body">
    <div v-if="open" class="dp-backdrop" @mousedown="open = false"></div>
    <div v-if="open" class="dp-panel" :style="panelStyle" role="dialog" aria-label="日期选择">
      <div class="dp-header">
        <button type="button" class="dp-nav" aria-label="上一页" @click="shiftHeader(-1)">‹</button>
        <button type="button" class="dp-title" :class="{ clickable: mode !== 'year' }" @click="onTitleClick">
          {{ headerText }}
        </button>
        <button type="button" class="dp-nav" aria-label="下一页" @click="shiftHeader(1)">›</button>
      </div>

      <template v-if="mode === 'day'">
        <div class="dp-weekdays">
          <span v-for="label in WEEK_LABELS" :key="label">{{ label }}</span>
        </div>

        <div class="dp-grid">
          <span
            v-for="(day, index) in cells"
            :key="index"
            class="dp-cell"
            :class="{ empty: day === null, disabled: day !== null && isDisabled(day), selected: day !== null && isSelected(day) }"
            @click="selectDay(day)"
          >
            {{ day === null ? '' : day }}
          </span>
        </div>
      </template>

      <div v-else-if="mode === 'year'" class="dp-ym-grid">
        <span
          v-for="year in yearCells"
          :key="year"
          class="dp-ym-cell"
          :class="{ selected: year === view.year }"
          @click="selectYear(year)"
        >
          {{ year }}
        </span>
      </div>

      <div v-else class="dp-ym-grid">
        <span
          v-for="month in 12"
          :key="month"
          class="dp-ym-cell"
          :class="{ selected: month - 1 === view.month }"
          @click="selectMonth(month - 1)"
        >
          {{ month }}月
        </span>
      </div>

      <div v-if="type === 'datetime' && mode === 'day'" class="dp-time">
        <span class="dp-time-label">时间</span>
        <select v-model.number="hour" class="dp-time-select" aria-label="小时" @change="onTimeChange">
          <option v-for="h in HOURS" :key="h" :value="h">{{ pad(h) }}</option>
        </select>
        <span class="dp-time-sep">:</span>
        <select v-model.number="minute" class="dp-time-select" aria-label="分钟" @change="onTimeChange">
          <option v-for="m in MINUTES" :key="m" :value="m">{{ pad(m) }}</option>
        </select>
      </div>

      <div class="dp-footer">
        <div class="dp-footer-links">
          <button type="button" class="dp-link" @click="clear">清除</button>
          <button type="button" class="dp-link" @click="selectToday">今天</button>
        </div>
        <button type="button" class="dp-confirm" @click="confirm">确认</button>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.dp-trigger {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  box-sizing: border-box;
  padding: 8px 10px;
  font-family: inherit;
  font-size: 14px;
  color: var(--text-primary);
  text-align: left;
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.dp-trigger:focus {
  border-color: var(--accent);
  box-shadow: var(--ring-accent);
}

.dp-trigger-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dp-trigger-text.placeholder {
  color: var(--text-faint);
}

.dp-trigger-icon {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
  color: var(--text-muted);
}

.dp-backdrop {
  position: fixed;
  inset: 0;
  z-index: 2400;
}

.dp-panel {
  position: fixed;
  z-index: 2402;
  width: 288px;
  box-sizing: border-box;
  padding: 14px 16px 10px;
  background: var(--bg-card);
  border-radius: 16px;
  box-shadow: var(--shadow-pop);
  animation: dpFadeIn 0.12s ease-out;
  user-select: none;
}

@keyframes dpFadeIn {
  from { opacity: 0; transform: translateY(-4px); }
  to { opacity: 1; transform: translateY(0); }
}

.dp-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.dp-title {
  padding: 4px 10px;
  font-size: 15px;
  font-weight: 600;
  font-family: inherit;
  color: var(--text-primary);
  background: transparent;
  border: none;
  border-radius: 8px;
  cursor: default;
}

.dp-title.clickable {
  cursor: pointer;
}

.dp-title.clickable:hover {
  background: var(--bg-muted);
}

.dp-nav {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  font-size: 18px;
  line-height: 1;
  color: var(--text-muted);
  background: transparent;
  border: none;
  border-radius: 50%;
  cursor: pointer;
  transition: background 0.15s;
}

.dp-nav:hover {
  background: var(--bg-muted);
}

.dp-weekdays {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  margin-bottom: 2px;
}

.dp-weekdays span {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 32px;
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.dp-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  row-gap: 2px;
}

.dp-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 32px;
  font-size: 13px;
  color: var(--text-primary);
  border-radius: 50%;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}

.dp-cell:hover:not(.empty):not(.disabled) {
  background: var(--bg-muted);
}

.dp-cell.empty {
  cursor: default;
}

.dp-cell.disabled {
  color: var(--border-strong);
  cursor: not-allowed;
}

.dp-cell.selected {
  color: var(--sel-strong-text);
  background: var(--sel-strong-bg);
}

.dp-ym-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
  padding: 6px 0 4px;
}

.dp-ym-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 38px;
  font-size: 13px;
  color: var(--text-primary);
  border-radius: 999px;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}

.dp-ym-cell:hover {
  background: var(--bg-muted);
}

.dp-ym-cell.selected {
  color: var(--sel-strong-text);
  background: var(--sel-strong-bg);
}

.dp-time {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 2px 2px;
  margin-top: 4px;
  border-top: 1px solid var(--border-weak);
}

.dp-time-label {
  font-size: 13px;
  color: var(--text-muted);
}

.dp-time-select {
  height: 28px;
  padding: 0 6px;
  font-size: 13px;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: 8px;
  outline: none;
  cursor: pointer;
}

.dp-time-select:focus {
  border-color: var(--accent);
}

.dp-time-sep {
  font-size: 13px;
  color: var(--text-muted);
}

.dp-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 8px;
  margin-top: 4px;
  border-top: 1px solid var(--border-weak);
}

.dp-footer-links {
  display: flex;
  align-items: center;
  gap: 4px;
}

.dp-confirm {
  height: 30px;
  padding: 0 18px;
  font-size: 13px;
  font-family: inherit;
  color: var(--on-accent);
  background: var(--accent);
  border: none;
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s;
}

.dp-confirm:hover {
  background: var(--accent-strong);
}

.dp-link {
  padding: 4px 6px;
  font-size: 13px;
  font-family: inherit;
  color: var(--accent);
  background: transparent;
  border: none;
  border-radius: 6px;
  cursor: pointer;
}

.dp-link:hover {
  text-decoration: underline;
}
</style>
