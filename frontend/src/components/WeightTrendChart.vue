<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { Scale } from 'lucide-vue-next'
import type { WeightPoint } from '@/types/models'

const props = withDefaults(
  defineProps<{
    points: WeightPoint[]
    petName?: string
    height?: number
  }>(),
  {
    petName: '',
    height: 280
  }
)

const chartEl = ref<HTMLDivElement | null>(null)
let chartInstance: echarts.ECharts | null = null
let resizeObserver: ResizeObserver | null = null
let observedEl: HTMLDivElement | null = null

const sortedPoints = computed<WeightPoint[]>(() => {
  return [...(props.points ?? [])].sort((a, b) => {
    const cmp = a.date.localeCompare(b.date)
    return cmp !== 0 ? cmp : a.recordId - b.recordId
  })
})

function sourceLabel(source: string): string {
  const upper = (source || '').toUpperCase()
  if (upper === 'GROOMER') return '门店初检'
  if (upper === 'ADMIN') return '门店记录'
  return '主人记录'
}

function sourceBadgeStyle(source: string): string {
  const upper = (source || '').toUpperCase()
  if (upper === 'GROOMER') {
    return 'background:#FEF4EC;color:#D97706;border:1px solid #FDE68A;'
  }
  return 'background:#EBF7F5;color:#2A9D8F;border:1px solid #CBECE7;'
}

function buildChartOption(): echarts.EChartsOption {
  const list = sortedPoints.value
  const dates = list.map((p) => p.date)
  const weights = list.map((p) => Number(p.weightKg))
  const minVal = Math.min(...weights)
  const maxVal = Math.max(...weights)
  const spread = maxVal - minVal
  const padding = spread < 0.5 ? Math.max(0.5, maxVal * 0.12) : spread * 0.2
  const yMin = Math.max(0, Number((minVal - padding).toFixed(1)))
  const yMax = Number((maxVal + padding).toFixed(1))

  return {
    grid: {
      top: 28,
      right: 20,
      bottom: 32,
      left: 48
    },
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#FFFFFF',
      borderColor: '#EFECE6',
      borderWidth: 1,
      padding: [10, 14],
      textStyle: {
        color: '#1F2937',
        fontFamily: 'Inter, "PingFang SC", "Microsoft YaHei", sans-serif'
      },
      extraCssText: 'border-radius:12px;box-shadow:0 8px 24px rgba(31,41,55,0.08);',
      formatter: (params: unknown) => {
        const arr = Array.isArray(params) ? params : [params]
        const first = arr[0] as { dataIndex?: number } | undefined
        const idx = first?.dataIndex ?? 0
        const current = list[idx]
        if (!current) return ''

        const curWeight = Number(current.weightKg)
        let deltaHtml = '<span style="color:#9CA3AF;">首次记录</span>'
        if (idx > 0) {
          const prevWeight = Number(list[idx - 1].weightKg)
          const diff = Number((curWeight - prevWeight).toFixed(2))
          if (diff > 0) {
            deltaHtml = `<span style="color:#E76F51;font-weight:600;">较上次 +${diff.toFixed(2)} kg</span>`
          } else if (diff < 0) {
            deltaHtml = `<span style="color:#10B981;font-weight:600;">较上次 ${diff.toFixed(2)} kg</span>`
          } else {
            deltaHtml = '<span style="color:#6B7280;">较上次 持平</span>'
          }
        }

        const badge = `<span style="display:inline-block;padding:1px 7px;border-radius:9999px;font-size:11px;font-weight:500;${sourceBadgeStyle(current.source)}">${sourceLabel(current.source)}</span>`

        return `
          <div style="min-width:156px;">
            <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:6px;">
              <span style="font-size:12px;color:#6B7280;font-variant-numeric:tabular-nums;">${current.date}</span>
              ${badge}
            </div>
            <div style="font-size:18px;font-weight:700;color:#1F2937;font-variant-numeric:tabular-nums;margin-bottom:4px;">
              ${curWeight.toFixed(2)} <span style="font-size:12px;font-weight:500;color:#6B7280;">kg</span>
            </div>
            <div style="font-size:12px;font-variant-numeric:tabular-nums;">${deltaHtml}</div>
          </div>
        `
      }
    },
    xAxis: {
      type: 'category',
      boundaryGap: list.length <= 1,
      data: dates,
      axisLine: {
        lineStyle: { color: '#EFECE6' }
      },
      axisTick: { show: false },
      axisLabel: {
        color: '#6B7280',
        fontSize: 11,
        margin: 12
      }
    },
    yAxis: {
      type: 'value',
      min: yMin,
      max: yMax,
      name: 'kg',
      nameTextStyle: {
        color: '#9CA3AF',
        fontSize: 11,
        padding: [0, 24, 0, 0]
      },
      splitLine: {
        lineStyle: {
          color: '#F3EFEA',
          type: 'dashed'
        }
      },
      axisLabel: {
        color: '#6B7280',
        fontSize: 11
      }
    },
    series: [
      {
        name: props.petName ? `${props.petName}体重` : '体重趋势',
        type: 'line',
        smooth: 0.35,
        showSymbol: true,
        symbol: 'circle',
        symbolSize: 8,
        lineStyle: {
          color: '#2A9D8F',
          width: 3
        },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(42, 157, 143, 0.28)' },
            { offset: 1, color: 'rgba(42, 157, 143, 0.02)' }
          ])
        },
        data: list.map((p) => ({
          value: Number(p.weightKg),
          itemStyle: {
            color: (p.source || '').toUpperCase() === 'GROOMER' ? '#F4A261' : '#2A9D8F',
            borderColor: '#FFFFFF',
            borderWidth: 2
          }
        }))
      }
    ]
  }
}

function renderChart(): void {
  const el = chartEl.value
  if (!el || sortedPoints.value.length === 0) {
    if (chartInstance) {
      chartInstance.dispose()
      chartInstance = null
    }
    return
  }

  // Avoid ECharts "Can't get DOM width or height" inside hidden Naive UI tabs
  if (el.clientWidth === 0 || el.clientHeight === 0) {
    return
  }

  if (!chartInstance) {
    chartInstance = echarts.init(el)
  }
  chartInstance.setOption(buildChartOption(), true)
}

function setupObserver(): void {
  const el = chartEl.value
  if (!el || typeof ResizeObserver === 'undefined') {
    resizeObserver?.disconnect()
    resizeObserver = null
    observedEl = null
    return
  }
  if (observedEl === el && resizeObserver) {
    return
  }
  resizeObserver?.disconnect()
  resizeObserver = new ResizeObserver((entries) => {
    const entry = entries[0]
    if (!entry) return
    const { width, height } = entry.contentRect
    if (width > 0 && height > 0) {
      if (!chartInstance && sortedPoints.value.length > 0) {
        renderChart()
      } else if (chartInstance) {
        chartInstance.resize()
      }
    }
  })
  resizeObserver.observe(el)
  observedEl = el
}

onMounted(() => {
  nextTick(() => {
    setupObserver()
    renderChart()
  })
})

watch(
  () => [props.points, props.petName],
  () => {
    nextTick(() => {
      setupObserver()
      renderChart()
    })
  },
  { deep: true }
)

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
  observedEl = null
  if (chartInstance) {
    chartInstance.dispose()
    chartInstance = null
  }
})
</script>

<template>
  <div class="w-full">
    <div
      v-if="sortedPoints.length === 0"
      class="flex flex-col items-center justify-center rounded-2xl border border-dashed border-borderWarm bg-[#FAF9F6] py-10 px-4 text-center"
      :style="{ minHeight: `${Math.min(height, 220)}px` }"
    >
      <div class="w-11 h-11 rounded-full bg-brand-surface text-brand flex items-center justify-center mb-3">
        <Scale class="w-5 h-5" />
      </div>
      <div class="text-sm font-medium text-[#374151]">暂无体重趋势数据</div>
      <div class="text-xs text-[#9CA3AF] mt-1">
        新增体重健康记录或完成门店洗护初检后，将自动绘制成长体重曲线
      </div>
    </div>

    <div v-else>
      <div class="flex flex-wrap items-center justify-between gap-2 mb-2 text-xs text-[#6B7280]">
        <span v-if="petName" class="font-medium text-[#374151]">
          {{ petName }} 体重变化曲线（共 {{ sortedPoints.length }} 次记录）
        </span>
        <span v-else class="font-medium text-[#374151]">
          体重变化曲线（共 {{ sortedPoints.length }} 次记录）
        </span>
        <div class="flex items-center gap-3">
          <span class="inline-flex items-center gap-1.5">
            <span class="w-2.5 h-2.5 rounded-full bg-brand inline-block" />
            主人记录
          </span>
          <span class="inline-flex items-center gap-1.5">
            <span class="w-2.5 h-2.5 rounded-full bg-apricot inline-block" />
            门店初检
          </span>
        </div>
      </div>

      <div
        ref="chartEl"
        class="w-full"
        :style="{ height: `${height}px` }"
      />
    </div>
  </div>
</template>
