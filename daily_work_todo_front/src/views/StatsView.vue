<script setup>
import { computed, onMounted, ref } from 'vue'
import StatChart from '../components/StatChart.vue'
import DatePicker from '../components/DatePicker.vue'
import { statsApi } from '../api/stats'
import { theme } from '../theme/theme'
import { dateStr, shiftDate, todayParts } from '../utils/time'

const PRESETS = [
  { id: '7d', name: '近 7 天' },
  { id: '30d', name: '近 30 天' },
  { id: 'month', name: '本月' },
  { id: 'custom', name: '自定义' },
]

const PIE_COLORS = [
  '#3b82f6', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6',
  '#06b6d4', '#ec4899', '#84cc16', '#f97316', '#64748b', '#9ca3af',
]

// ECharts 为 Canvas 渲染，不继承 CSS 变量，图表文字与线条颜色需随主题重算
const chartTheme = computed(() => {
  const dark = theme.value === 'dark'
  return {
    textRegular: dark ? '#9ca3af' : '#6b7280',
    textStrong: dark ? '#d1d5db' : '#4b5563',
    line: dark ? '#374151' : '#e5e7eb',
    pieBorder: dark ? '#1f2937' : '#ffffff',
  }
})

const preset = ref('7d')
const customStart = ref('')
const customEnd = ref('')
const overview = ref(null)
const loading = ref(false)
const error = ref('')

// 统计区间按业务时区的「今天」倒推，避免与后端统计口径出现 ±1 天偏差
function presetRange(id) {
  const today = todayParts()
  const end = dateStr(today)
  if (id === 'month') {
    return { start: dateStr({ ...today, day: 1 }), end }
  }
  const days = id === '30d' ? 29 : 6
  return { start: dateStr(shiftDate(today, -days)), end }
}

const range = computed(() =>
  preset.value === 'custom'
    ? { start: customStart.value, end: customEnd.value }
    : presetRange(preset.value),
)

/** 区间内既无新增也无完成时，图表区展示空态 */
const hasData = computed(() => {
  if (!overview.value) return false
  return overview.value.total > 0 || overview.value.completed > 0
})

// 请求代号：快速切换区间时只允许最新请求回写 KPI 与图表，避免数据与所选区间错位
let loadSeq = 0

async function load() {
  const seq = ++loadSeq
  const { start, end } = range.value
  loading.value = true
  error.value = ''
  if (!start || !end) {
    loading.value = false
    error.value = '请选择完整的起止日期'
    return
  }
  if (start > end) {
    loading.value = false
    error.value = '开始日期不能晚于结束日期'
    return
  }
  try {
    const result = await statsApi.overview({ startDate: start, endDate: end })
    if (seq !== loadSeq) return
    overview.value = result
  } catch (e) {
    if (seq !== loadSeq) return
    overview.value = null
    error.value = `统计加载失败：${e.message}`
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function selectPreset(id) {
  if (id === 'custom' && preset.value !== 'custom') {
    // 进入自定义模式时以当前区间作为初始值
    const current = range.value
    customStart.value = current.start
    customEnd.value = current.end
  }
  preset.value = id
  load()
}

function percentText(value) {
  return value === null || value === undefined ? '--' : `${value}%`
}

const trendOption = computed(() => {
  const trend = overview.value?.dailyTrend ?? []
  const colors = chartTheme.value
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['新增', '完成（本期创建）', '完成（仅按归档）'], top: 0, textStyle: { color: colors.textStrong } },
    grid: { left: 48, right: 24, top: 44, bottom: 32 },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: trend.map((item) => item.date),
      axisLabel: { color: colors.textRegular, formatter: (value) => value.slice(5) },
      axisLine: { lineStyle: { color: colors.line } },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { color: colors.textRegular },
      splitLine: { lineStyle: { color: colors.line } },
    },
    series: [
      {
        name: '新增',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: trend.map((item) => item.created),
        itemStyle: { color: '#3b82f6' },
        areaStyle: { color: 'rgba(59, 130, 246, 0.12)' },
      },
      {
        name: '完成（本期创建）',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: trend.map((item) => item.completed),
        itemStyle: { color: '#10b981' },
        areaStyle: { color: 'rgba(16, 185, 129, 0.12)' },
      },
      {
        name: '完成（仅按归档）',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: trend.map((item) => item.completedByArchive),
        itemStyle: { color: '#f59e0b' },
        areaStyle: { color: 'rgba(245, 158, 11, 0.12)' },
        lineStyle: { type: 'dashed' },
      },
    ],
  }
})

const statusOption = computed(() => {
  // 反转后让排序最前的状态显示在图表顶部
  const items = [...(overview.value?.statusDistribution ?? [])].reverse()
  const colors = chartTheme.value
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 96, right: 48, top: 16, bottom: 24 },
    xAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { color: colors.textRegular },
      splitLine: { lineStyle: { color: colors.line } },
    },
    yAxis: {
      type: 'category',
      data: items.map((item) => item.name),
      axisLabel: { color: colors.textStrong },
      axisLine: { lineStyle: { color: colors.line } },
    },
    series: [
      {
        type: 'bar',
        barMaxWidth: 18,
        data: items.map((item) => item.value),
        itemStyle: { color: '#3b82f6', borderRadius: [0, 4, 4, 0] },
        label: { show: true, position: 'right', color: colors.textStrong },
      },
    ],
  }
})

const statusHeight = computed(() => {
  const count = overview.value?.statusDistribution?.length ?? 0
  return `${Math.max(180, count * 34 + 32)}px`
})

const tagOption = computed(() => ({
  toolbox: undefined,
  tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
  legend: {
    type: 'scroll',
    orient: 'vertical',
    right: 8,
    top: 'center',
    textStyle: { color: chartTheme.value.textStrong },
  },
  color: PIE_COLORS,
  series: [
    {
      type: 'pie',
      radius: ['45%', '70%'],
      center: ['32%', '50%'],
      avoidLabelOverlap: true,
      itemStyle: { borderColor: chartTheme.value.pieBorder, borderWidth: 2 },
      label: { show: false },
      data: (overview.value?.tagDistribution ?? []).map((item) => ({
        name: item.name,
        value: item.value,
      })),
    },
  ],
}))

const periodic = computed(() => overview.value?.periodic ?? null)
const periodicWidth = computed(() => `${periodic.value?.successRate ?? 0}%`)

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-header">
      <h1 class="page-title">统计</h1>
      <span class="range-text">{{ range.start || '--' }} 至 {{ range.end || '--' }}</span>
      <span v-if="loading" class="page-message">加载中…</span>
    </div>

    <div class="panel filter-panel">
      <div class="preset-group">
        <button
          v-for="item in PRESETS"
          :key="item.id"
          type="button"
          class="preset-btn"
          :class="{ active: preset === item.id }"
          @click="selectPreset(item.id)"
        >
          {{ item.name }}
        </button>
      </div>
      <div v-if="preset === 'custom'" class="custom-range">
        <DatePicker v-model="customStart" input-class="date-input" placeholder="开始日期" @update:model-value="load" />
        <span class="range-separator">至</span>
        <DatePicker v-model="customEnd" input-class="date-input" placeholder="结束日期" @update:model-value="load" />
      </div>
    </div>

    <p v-if="error" class="error-text">{{ error }}</p>

    <div class="kpi-grid">
      <div class="panel kpi-card">
        <div class="kpi-label">任务总量</div>
        <div class="kpi-value">{{ overview?.total ?? 0 }}</div>
      </div>
      <div class="panel kpi-card">
        <div class="kpi-label">已完成</div>
        <div class="kpi-value">{{ overview?.completed ?? 0 }}</div>
      </div>
      <div class="panel kpi-card">
        <div class="kpi-label">完成率</div>
        <div class="kpi-value">{{ percentText(overview?.completionRate) }}</div>
      </div>
      <div class="panel kpi-card">
        <div class="kpi-label">逾期任务</div>
        <div class="kpi-value warn">{{ overview?.overdue ?? 0 }}</div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-title">每日新增 / 完成趋势 <span class="title-hint">（绿色=本期创建且完成，橙色=仅按归档时间统计）</span></div>
      <StatChart v-if="hasData" :option="trendOption" height="280px" />
      <p v-else class="empty-text">该时间范围暂无数据</p>
    </div>

    <div class="two-column">
      <div class="panel">
        <div class="panel-title">各状态任务数</div>
        <StatChart v-if="hasData" :option="statusOption" :height="statusHeight" />
        <p v-else class="empty-text">该时间范围暂无数据</p>
      </div>

      <div class="panel">
        <div class="panel-title">标签分布（前 10）</div>
        <StatChart
          v-if="overview && overview.tagDistribution.length"
          :option="tagOption"
          height="280px"
        />
        <p v-else class="empty-text">该时间范围暂无数据</p>
      </div>
    </div>

    <div class="panel">
      <div class="panel-title">
        周期规则最近生成成功率
        <span class="title-hint">（按每条启用规则最近一次生成结果统计，不受上方时间范围影响）</span>
      </div>
      <div class="periodic-row">
        <div class="periodic-rate">{{ percentText(periodic?.successRate) }}</div>
        <div class="periodic-detail">
          <div class="progress-track">
            <div class="progress-bar" :style="{ width: periodicWidth }"></div>
          </div>
          <div class="periodic-text">
            成功 {{ periodic?.success ?? 0 }} / 共 {{ periodic?.total ?? 0 }} 条已生成过的启用规则
            <span v-if="periodic?.pending" class="periodic-hint">
              （另有 {{ periodic.pending }} 条启用规则尚未到生成时点，未计入）
            </span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  height: 100%;
  box-sizing: border-box;
  overflow-y: auto;
}

.page-header {
  display: flex;
  align-items: baseline;
  gap: 12px;
}

.page-title {
  margin: 0;
  font-size: 20px;
  color: var(--text-primary);
}

.range-text {
  font-size: 13px;
  color: var(--text-muted);
}

.page-message {
  font-size: 13px;
  color: var(--accent);
}

.panel {
  background: var(--bg-card);
  border-radius: 8px;
  padding: 20px;
  box-shadow: var(--shadow-panel);
}

.filter-panel {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
}

.preset-group {
  display: flex;
  gap: 8px;
}

.preset-btn {
  padding: 7px 14px;
  font-size: 13px;
  font-family: inherit;
  color: var(--text-regular);
  background: var(--bg-subtle);
  border: 1px solid var(--border);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
}

.preset-btn:hover {
  border-color: var(--accent-border-strong);
  color: var(--accent-text);
}

.preset-btn.active {
  color: var(--on-accent);
  background: var(--accent);
  border-color: var(--accent);
}

.custom-range {
  display: flex;
  align-items: center;
  gap: 8px;
}

.date-input {
  padding: 6px 10px;
  font-size: 14px;
  font-family: inherit;
  color: var(--text-primary);
  background: var(--bg-card);
  border: 1px solid var(--border-strong);
  border-radius: 6px;
  outline: none;
}

.date-input:focus {
  border-color: var(--accent);
}

.range-separator {
  font-size: 13px;
  color: var(--text-muted);
}

.error-text {
  margin: 0;
  padding: 12px 16px;
  font-size: 13px;
  color: var(--error-text-strong);
  background: var(--error-soft);
  border: 1px solid var(--error-soft-border);
  border-radius: 8px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.kpi-label {
  font-size: 13px;
  color: var(--text-muted);
}

.kpi-value {
  font-size: 28px;
  font-weight: 600;
  color: var(--text-primary);
}

.kpi-value.warn {
  color: var(--error-text);
}

.panel-title {
  margin-bottom: 12px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.title-hint {
  font-weight: 400;
  font-size: 12px;
  color: var(--text-faint);
}

.two-column {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.empty-text {
  margin: 0;
  padding: 48px 0;
  font-size: 13px;
  color: var(--text-faint);
  text-align: center;
}

.periodic-row {
  display: flex;
  align-items: center;
  gap: 20px;
}

.periodic-rate {
  font-size: 28px;
  font-weight: 600;
  color: var(--text-primary);
  min-width: 96px;
}

.periodic-detail {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.progress-track {
  height: 10px;
  background: var(--bg-muted);
  border-radius: 999px;
  overflow: hidden;
}

.progress-bar {
  height: 100%;
  background: #10b981;
  border-radius: 999px;
  transition: width 0.3s;
}

.periodic-text {
  font-size: 13px;
  color: var(--text-muted);
}

.periodic-hint {
  color: var(--text-faint);
}

@media (max-width: 1100px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .two-column {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
