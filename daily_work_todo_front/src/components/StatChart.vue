<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

// 按需注册，避免整包引入；新增图表类型时在此补充
echarts.use([BarChart, LineChart, PieChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const props = defineProps({
  option: { type: Object, required: true },
  height: { type: String, default: '260px' },
})

const container = ref(null)
let chart = null
let observer = null

function resize() {
  if (chart) chart.resize()
}

onMounted(() => {
  chart = echarts.init(container.value)
  chart.setOption(props.option)
  observer = new ResizeObserver(resize)
  observer.observe(container.value)
})

// notMerge=true：切换时间范围后序列数量变化时避免残留旧数据
watch(
  () => props.option,
  (option) => {
    if (chart) chart.setOption(option, true)
  },
)

onBeforeUnmount(() => {
  if (observer) {
    observer.disconnect()
    observer = null
  }
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<template>
  <div ref="container" class="stat-chart" :style="{ height }"></div>
</template>

<style scoped>
.stat-chart {
  width: 100%;
}
</style>
