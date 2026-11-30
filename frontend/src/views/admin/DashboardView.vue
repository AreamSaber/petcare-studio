<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { useMessage } from 'naive-ui'
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  BarChart3,
  BellRing,
  CalendarCheck,
  CheckCircle2,
  ClipboardCheck,
  ExternalLink,
  LayoutDashboard,
  Phone,
  PieChart,
  RefreshCw,
  ShieldAlert,
  TrendingUp,
  User,
  Wallet
} from 'lucide-vue-next'
import { getAdminDashboardOverviewApi, recordCheckupFollowUpApi } from '@/api/admin'
import {
  APPOINTMENT_STATUS_LABELS,
  CHECKUP_COAT_LABELS,
  CHECKUP_COAT_TAG_TYPES,
  CHECKUP_EAR_LABELS,
  CHECKUP_EAR_TAG_TYPES,
  CHECKUP_MOOD_LABELS,
  CHECKUP_MOOD_TAG_TYPES,
  CHECKUP_SKIN_LABELS,
  CHECKUP_SKIN_TAG_TYPES,
  FOLLOW_UP_STATUS_LABELS,
  FOLLOW_UP_STATUS_TAG_TYPES,
  PET_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  getEnumLabel,
  getEnumTagType,
  type NaiveTagType
} from '@/types/enums'
import type {
  AbnormalCheckupBriefItem,
  DashboardOverview,
  GroomerWorkloadStat,
  TopServiceStat
} from '@/types/workspace'

const router = useRouter()
const message = useMessage()

// ==================== Dashboard Data ====================

const loading = ref<boolean>(true)
const overview = ref<DashboardOverview | null>(null)
const lastUpdatedAt = ref<string>('')

const hasTrendData = computed<boolean>(
  () => (overview.value?.dailyTrends?.length ?? 0) > 0
)

const statusChartItems = computed(() => {
  return (overview.value?.statusDistribution ?? []).filter((item) => Number(item.count) > 0)
})

const hasStatusData = computed<boolean>(() => statusChartItems.value.length > 0)

const sortedTopServices = computed<TopServiceStat[]>(() => {
  return [...(overview.value?.topServices ?? [])]
    .sort((a, b) => Number(b.bookingCount) - Number(a.bookingCount))
    .slice(0, 6)
})

const hasTopServicesData = computed<boolean>(() => sortedTopServices.value.length > 0)

const sortedGroomerWorkloads = computed<GroomerWorkloadStat[]>(() => {
  return [...(overview.value?.groomerWorkloads ?? [])].sort(
    (a, b) => Number(b.loadRate) - Number(a.loadRate)
  )
})

const hasWorkloadData = computed<boolean>(() => sortedGroomerWorkloads.value.length > 0)

const recentAbnormalList = computed<AbnormalCheckupBriefItem[]>(
  () => overview.value?.recentAbnormalCheckups ?? []
)

const pendingAbnormalTotalCount = computed<number>(
  () => overview.value?.pendingAbnormalCheckups ?? recentAbnormalList.value.length
)

function formatCurrency(val: number | null | undefined): string {
  const num = Number(val ?? 0)
  if (Number.isNaN(num)) return '0.00'
  return num.toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })
}

function escapeHtml(raw: string | null | undefined): string {
  if (!raw) return ''
  return raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function formatNowClock(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

interface AbnormalDimensionBadge {
  label: string
  type: NaiveTagType
}

function getAbnormalDimensions(item: AbnormalCheckupBriefItem): AbnormalDimensionBadge[] {
  const badges: AbnormalDimensionBadge[] = []
  if (item.suitableForGrooming === 0) {
    badges.push({ label: '不适宜洗护', type: 'error' })
  }
  if (item.skinStatus !== 'NORMAL') {
    badges.push({
      label: `皮肤·${getEnumLabel(CHECKUP_SKIN_LABELS, item.skinStatus)}`,
      type: getEnumTagType(CHECKUP_SKIN_TAG_TYPES, item.skinStatus)
    })
  }
  if (item.earStatus !== 'NORMAL') {
    badges.push({
      label: `耳道·${getEnumLabel(CHECKUP_EAR_LABELS, item.earStatus)}`,
      type: getEnumTagType(CHECKUP_EAR_TAG_TYPES, item.earStatus)
    })
  }
  if (item.coatStatus !== 'NORMAL') {
    badges.push({
      label: `毛发·${getEnumLabel(CHECKUP_COAT_LABELS, item.coatStatus)}`,
      type: getEnumTagType(CHECKUP_COAT_TAG_TYPES, item.coatStatus)
    })
  }
  if (item.moodStatus !== 'CALM') {
    badges.push({
      label: `情绪·${getEnumLabel(CHECKUP_MOOD_LABELS, item.moodStatus)}`,
      type: getEnumTagType(CHECKUP_MOOD_TAG_TYPES, item.moodStatus)
    })
  }
  return badges
}

// ==================== ECharts Lifecycle Management (All 4 Charts) ====================

const trendChartEl = ref<HTMLDivElement | null>(null)
const statusChartEl = ref<HTMLDivElement | null>(null)
const servicesChartEl = ref<HTMLDivElement | null>(null)
const workloadChartEl = ref<HTMLDivElement | null>(null)

let trendChartInstance: echarts.ECharts | null = null
let statusChartInstance: echarts.ECharts | null = null
let servicesChartInstance: echarts.ECharts | null = null
let workloadChartInstance: echarts.ECharts | null = null

let trendResizeObserver: ResizeObserver | null = null
let statusResizeObserver: ResizeObserver | null = null
let servicesResizeObserver: ResizeObserver | null = null
let workloadResizeObserver: ResizeObserver | null = null

let trendObservedEl: HTMLDivElement | null = null
let statusObservedEl: HTMLDivElement | null = null
let servicesObservedEl: HTMLDivElement | null = null
let workloadObservedEl: HTMLDivElement | null = null

const STATUS_COLOR_MAP: Record<string, string> = {
  COMPLETED: '#10B981',
  IN_SERVICE: '#2A9D8F',
  CONFIRMED: '#3B82F6',
  PENDING_PAY: '#F59E0B',
  CANCELLED: '#9CA3AF',
  NO_SHOW: '#E76F51'
}

const TOOLTIP_BASE_STYLE = {
  backgroundColor: '#FFFFFF',
  borderColor: '#EFECE6',
  borderWidth: 1,
  padding: [10, 14] as [number, number],
  textStyle: {
    color: '#1F2937',
    fontSize: 12,
    fontFamily: 'Inter, "PingFang SC", "Microsoft YaHei", sans-serif'
  },
  extraCssText: 'border-radius:12px;box-shadow:0 8px 24px rgba(31,41,55,0.08);'
}

function buildTrendOption(): echarts.EChartsOption {
  const list = overview.value?.dailyTrends ?? []
  const labels = list.map((d) => (d.date.length >= 10 ? d.date.slice(5) : d.date))
  const counts = list.map((d) => Number(d.appointmentCount ?? 0))
  const revenues = list.map((d) => Number(d.revenue ?? 0))

  return {
    grid: {
      top: 56,
      right: 58,
      bottom: 30,
      left: 44
    },
    legend: {
      top: 4,
      left: 'center',
      icon: 'roundRect',
      itemWidth: 12,
      itemHeight: 8,
      itemGap: 20,
      textStyle: {
        color: '#4B5563',
        fontSize: 12
      }
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: {
          color: 'rgba(42, 157, 143, 0.06)'
        }
      },
      ...TOOLTIP_BASE_STYLE,
      formatter: (params: unknown) => {
        const arr = Array.isArray(params) ? params : [params]
        const first = arr[0] as { dataIndex?: number } | undefined
        const idx = first?.dataIndex ?? 0
        const point = list[idx]
        if (!point) return ''
        return `
          <div style="min-width:168px;">
            <div style="font-weight:600;color:#1F2937;margin-bottom:6px;font-variant-numeric:tabular-nums;">
              ${escapeHtml(point.date)}
            </div>
            <div style="display:flex;align-items:center;justify-content:space-between;gap:14px;margin-bottom:4px;">
              <span style="display:inline-flex;align-items:center;gap:6px;color:#4B5563;">
                <span style="width:8px;height:8px;border-radius:2px;background:#2A9D8F;display:inline-block;"></span>
                预约单量
              </span>
              <strong style="color:#1F2937;font-variant-numeric:tabular-nums;">${Number(point.appointmentCount ?? 0)} 单</strong>
            </div>
            <div style="display:flex;align-items:center;justify-content:space-between;gap:14px;">
              <span style="display:inline-flex;align-items:center;gap:6px;color:#4B5563;">
                <span style="width:8px;height:8px;border-radius:999px;background:#F4A261;display:inline-block;"></span>
                实收营收
              </span>
              <strong style="color:#C26A27;font-variant-numeric:tabular-nums;">¥${formatCurrency(point.revenue)}</strong>
            </div>
          </div>
        `
      }
    },
    xAxis: {
      type: 'category',
      data: labels,
      axisLine: { lineStyle: { color: '#EFECE6' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#6B7280',
        fontSize: 11,
        margin: 10
      }
    },
    yAxis: [
      {
        type: 'value',
        name: '单量',
        minInterval: 1,
        nameTextStyle: {
          color: '#9CA3AF',
          fontSize: 11,
          padding: [0, 20, 0, 0]
        },
        splitLine: {
          lineStyle: { color: '#F3EFEA', type: 'dashed' }
        },
        axisLabel: {
          color: '#6B7280',
          fontSize: 11
        }
      },
      {
        type: 'value',
        name: '营收 (¥)',
        nameTextStyle: {
          color: '#9CA3AF',
          fontSize: 11,
          padding: [0, 0, 0, 16]
        },
        splitLine: { show: false },
        axisLabel: {
          color: '#6B7280',
          fontSize: 11,
          formatter: (val: number) => (val >= 1000 ? `¥${(val / 1000).toFixed(1)}k` : `¥${val}`)
        }
      }
    ],
    series: [
      {
        name: '预约单量',
        type: 'bar',
        yAxisIndex: 0,
        barMaxWidth: 22,
        itemStyle: {
          color: '#2A9D8F',
          borderRadius: [6, 6, 0, 0]
        },
        data: counts
      },
      {
        name: '实收营收',
        type: 'line',
        yAxisIndex: 1,
        smooth: 0.35,
        symbol: 'circle',
        symbolSize: 7,
        lineStyle: {
          color: '#F4A261',
          width: 3
        },
        itemStyle: {
          color: '#F4A261',
          borderColor: '#FFFFFF',
          borderWidth: 2
        },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(244, 162, 97, 0.22)' },
            { offset: 1, color: 'rgba(244, 162, 97, 0.01)' }
          ])
        },
        data: revenues
      }
    ]
  }
}

function buildStatusOption(): echarts.EChartsOption {
  const items = statusChartItems.value
  const totalOrders = items.reduce((sum, item) => sum + Number(item.count ?? 0), 0)

  const pieData = items.map((item) => {
    const key = String(item.status || '').toUpperCase()
    return {
      name: getEnumLabel(APPOINTMENT_STATUS_LABELS, key, key),
      value: Number(item.count ?? 0),
      itemStyle: {
        color: STATUS_COLOR_MAP[key] || '#64748B',
        borderColor: '#FFFFFF',
        borderWidth: 2,
        borderRadius: 6
      }
    }
  })

  return {
    tooltip: {
      trigger: 'item',
      ...TOOLTIP_BASE_STYLE,
      formatter: (params: unknown) => {
        const p = params as { name?: string; value?: number; percent?: number; color?: string }
        return `
          <div style="min-width:140px;">
            <div style="display:flex;align-items:center;gap:6px;margin-bottom:4px;font-weight:600;color:#1F2937;">
              <span style="width:8px;height:8px;border-radius:999px;background:${p.color || '#2A9D8F'};display:inline-block;"></span>
              ${escapeHtml(p.name)}
            </div>
            <div style="color:#4B5563;font-variant-numeric:tabular-nums;">
              订单数：<strong style="color:#1F2937;">${p.value ?? 0} 单</strong>（${p.percent ?? 0}%）
            </div>
          </div>
        `
      }
    },
    legend: {
      bottom: 0,
      left: 'center',
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      itemGap: 12,
      textStyle: {
        color: '#4B5563',
        fontSize: 11
      }
    },
    title: {
      text: String(totalOrders),
      subtext: '总预约单',
      left: 'center',
      top: '35%',
      textStyle: {
        fontSize: 26,
        fontWeight: 700,
        color: '#1F2937'
      },
      subtextStyle: {
        fontSize: 12,
        color: '#6B7280'
      },
      itemGap: 4
    },
    series: [
      {
        name: '预约状态分布',
        type: 'pie',
        radius: ['52%', '74%'],
        center: ['50%', '43%'],
        avoidLabelOverlap: true,
        label: { show: false },
        emphasis: {
          scale: true,
          scaleSize: 5
        },
        data: pieData
      }
    ]
  }
}

function buildTopServicesOption(): echarts.EChartsOption {
  const list = sortedTopServices.value
  const names = list.map((s) => s.serviceName)

  return {
    grid: {
      top: 16,
      right: 52,
      bottom: 24,
      left: 12,
      containLabel: true
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(42, 157, 143, 0.06)' }
      },
      ...TOOLTIP_BASE_STYLE,
      formatter: (params: unknown) => {
        const arr = Array.isArray(params) ? params : [params]
        const first = arr[0] as { dataIndex?: number } | undefined
        const idx = first?.dataIndex ?? 0
        const item = list[idx]
        if (!item) return ''
        const typeLabel = getEnumLabel(SERVICE_ITEM_TYPE_LABELS, item.itemType, String(item.itemType))
        return `
          <div style="min-width:180px;">
            <div style="font-weight:600;color:#1F2937;margin-bottom:2px;">
              ${escapeHtml(item.serviceName)}
            </div>
            <div style="font-size:11px;color:#6B7280;margin-bottom:6px;">
              项目类型：${escapeHtml(typeLabel)}
            </div>
            <div style="display:flex;justify-content:space-between;gap:14px;margin-bottom:3px;font-variant-numeric:tabular-nums;">
              <span style="color:#4B5563;">预约次数</span>
              <strong style="color:#2A9D8F;">${Number(item.bookingCount)} 次</strong>
            </div>
            <div style="display:flex;justify-content:space-between;gap:14px;font-variant-numeric:tabular-nums;">
              <span style="color:#4B5563;">累计营收</span>
              <strong style="color:#C26A27;">¥${formatCurrency(item.totalRevenue)}</strong>
            </div>
          </div>
        `
      }
    },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: {
        lineStyle: { color: '#F3EFEA', type: 'dashed' }
      },
      axisLabel: {
        color: '#6B7280',
        fontSize: 11
      }
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: names,
      axisLine: { lineStyle: { color: '#EFECE6' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#374151',
        fontSize: 12,
        width: 116,
        overflow: 'truncate'
      }
    },
    series: [
      {
        name: '预约次数',
        type: 'bar',
        barMaxWidth: 20,
        label: {
          show: true,
          position: 'right',
          color: '#374151',
          fontSize: 11,
          fontWeight: 600,
          formatter: '{c} 次'
        },
        data: list.map((item) => ({
          value: Number(item.bookingCount ?? 0),
          itemStyle: {
            color: item.itemType === 'ADDON' ? '#F4A261' : '#2A9D8F',
            borderRadius: [0, 6, 6, 0]
          }
        }))
      }
    ]
  }
}

function buildWorkloadOption(): echarts.EChartsOption {
  const list = sortedGroomerWorkloads.value
  const names = list.map((g) => g.groomerNickname || `洗护师 #${g.groomerId}`)
  const maxRate = Math.max(100, ...list.map((g) => Math.ceil(Number(g.loadRate ?? 0) / 10) * 10))

  return {
    grid: {
      top: 16,
      right: 58,
      bottom: 24,
      left: 12,
      containLabel: true
    },
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(42, 157, 143, 0.06)' }
      },
      ...TOOLTIP_BASE_STYLE,
      formatter: (params: unknown) => {
        const arr = Array.isArray(params) ? params : [params]
        const first = arr[0] as { dataIndex?: number } | undefined
        const idx = first?.dataIndex ?? 0
        const item = list[idx]
        if (!item) return ''
        const empSuffix = item.employeeNo ? ` (${escapeHtml(item.employeeNo)})` : ''
        return `
          <div style="min-width:196px;">
            <div style="font-weight:600;color:#1F2937;margin-bottom:6px;">
              ${escapeHtml(item.groomerNickname)}${empSuffix}
            </div>
            <div style="display:flex;justify-content:space-between;gap:14px;margin-bottom:3px;font-variant-numeric:tabular-nums;">
              <span style="color:#4B5563;">排班负荷率</span>
              <strong style="color:#1F2937;">${Number(item.loadRate ?? 0).toFixed(1)}%</strong>
            </div>
            <div style="display:flex;justify-content:space-between;gap:14px;margin-bottom:3px;font-variant-numeric:tabular-nums;">
              <span style="color:#4B5563;">已占 / 排班时长</span>
              <strong style="color:#2A9D8F;">${item.bookedMinutes} / ${item.scheduledMinutes} 分钟</strong>
            </div>
            <div style="display:flex;justify-content:space-between;gap:14px;font-variant-numeric:tabular-nums;">
              <span style="color:#4B5563;">关联预约单数</span>
              <strong style="color:#1F2937;">${item.orderCount} 单</strong>
            </div>
          </div>
        `
      }
    },
    xAxis: {
      type: 'value',
      min: 0,
      max: maxRate,
      splitLine: {
        lineStyle: { color: '#F3EFEA', type: 'dashed' }
      },
      axisLabel: {
        color: '#6B7280',
        fontSize: 11,
        formatter: '{value}%'
      }
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: names,
      axisLine: { lineStyle: { color: '#EFECE6' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#374151',
        fontSize: 12,
        width: 96,
        overflow: 'truncate'
      }
    },
    series: [
      {
        name: '负荷率',
        type: 'bar',
        barMaxWidth: 20,
        showBackground: true,
        backgroundStyle: {
          color: '#F5F2EC',
          borderRadius: [0, 6, 6, 0]
        },
        label: {
          show: true,
          position: 'right',
          color: '#374151',
          fontSize: 11,
          fontWeight: 600,
          formatter: (p: unknown) => {
            const val = Number((p as { value?: number })?.value ?? 0)
            return `${val.toFixed(1)}%`
          }
        },
        data: list.map((item) => {
          const rate = Number(item.loadRate ?? 0)
          const color = rate >= 85 ? '#E76F51' : rate >= 60 ? '#F4A261' : '#2A9D8F'
          return {
            value: rate,
            itemStyle: {
              color,
              borderRadius: [0, 6, 6, 0]
            }
          }
        })
      }
    ]
  }
}

function renderTrendChart(): void {
  const el = trendChartEl.value
  if (!el || !hasTrendData.value) {
    if (trendChartInstance) {
      trendChartInstance.dispose()
      trendChartInstance = null
    }
    return
  }
  if (el.clientWidth === 0 || el.clientHeight === 0) return
  if (!trendChartInstance) {
    trendChartInstance = echarts.init(el)
  }
  trendChartInstance.setOption(buildTrendOption(), true)
}

function renderStatusChart(): void {
  const el = statusChartEl.value
  if (!el || !hasStatusData.value) {
    if (statusChartInstance) {
      statusChartInstance.dispose()
      statusChartInstance = null
    }
    return
  }
  if (el.clientWidth === 0 || el.clientHeight === 0) return
  if (!statusChartInstance) {
    statusChartInstance = echarts.init(el)
  }
  statusChartInstance.setOption(buildStatusOption(), true)
}

function renderServicesChart(): void {
  const el = servicesChartEl.value
  if (!el || !hasTopServicesData.value) {
    if (servicesChartInstance) {
      servicesChartInstance.dispose()
      servicesChartInstance = null
    }
    return
  }
  if (el.clientWidth === 0 || el.clientHeight === 0) return
  if (!servicesChartInstance) {
    servicesChartInstance = echarts.init(el)
  }
  servicesChartInstance.setOption(buildTopServicesOption(), true)
}

function renderWorkloadChart(): void {
  const el = workloadChartEl.value
  if (!el || !hasWorkloadData.value) {
    if (workloadChartInstance) {
      workloadChartInstance.dispose()
      workloadChartInstance = null
    }
    return
  }
  if (el.clientWidth === 0 || el.clientHeight === 0) return
  if (!workloadChartInstance) {
    workloadChartInstance = echarts.init(el)
  }
  workloadChartInstance.setOption(buildWorkloadOption(), true)
}

function bindObserver(
  el: HTMLDivElement | null,
  currentObserved: HTMLDivElement | null,
  currentObserver: ResizeObserver | null,
  onResize: () => void
): { observer: ResizeObserver | null; observedEl: HTMLDivElement | null } {
  if (!el || typeof ResizeObserver === 'undefined') {
    currentObserver?.disconnect()
    return { observer: null, observedEl: null }
  }
  if (currentObserved === el && currentObserver) {
    return { observer: currentObserver, observedEl: currentObserved }
  }
  currentObserver?.disconnect()
  const observer = new ResizeObserver((entries) => {
    const entry = entries[0]
    if (!entry) return
    const { width, height } = entry.contentRect
    if (width > 0 && height > 0) {
      onResize()
    }
  })
  observer.observe(el)
  return { observer, observedEl: el }
}

function setupAllObservers(): void {
  const trendBound = bindObserver(
    trendChartEl.value,
    trendObservedEl,
    trendResizeObserver,
    () => {
      if (!trendChartInstance && hasTrendData.value) {
        renderTrendChart()
      } else {
        trendChartInstance?.resize()
      }
    }
  )
  trendResizeObserver = trendBound.observer
  trendObservedEl = trendBound.observedEl

  const statusBound = bindObserver(
    statusChartEl.value,
    statusObservedEl,
    statusResizeObserver,
    () => {
      if (!statusChartInstance && hasStatusData.value) {
        renderStatusChart()
      } else {
        statusChartInstance?.resize()
      }
    }
  )
  statusResizeObserver = statusBound.observer
  statusObservedEl = statusBound.observedEl

  const servicesBound = bindObserver(
    servicesChartEl.value,
    servicesObservedEl,
    servicesResizeObserver,
    () => {
      if (!servicesChartInstance && hasTopServicesData.value) {
        renderServicesChart()
      } else {
        servicesChartInstance?.resize()
      }
    }
  )
  servicesResizeObserver = servicesBound.observer
  servicesObservedEl = servicesBound.observedEl

  const workloadBound = bindObserver(
    workloadChartEl.value,
    workloadObservedEl,
    workloadResizeObserver,
    () => {
      if (!workloadChartInstance && hasWorkloadData.value) {
        renderWorkloadChart()
      } else {
        workloadChartInstance?.resize()
      }
    }
  )
  workloadResizeObserver = workloadBound.observer
  workloadObservedEl = workloadBound.observedEl
}

function renderAllCharts(): void {
  nextTick(() => {
    setupAllObservers()
    renderTrendChart()
    renderStatusChart()
    renderServicesChart()
    renderWorkloadChart()
  })
}

function disposeAllCharts(): void {
  trendResizeObserver?.disconnect()
  statusResizeObserver?.disconnect()
  servicesResizeObserver?.disconnect()
  workloadResizeObserver?.disconnect()

  trendResizeObserver = null
  statusResizeObserver = null
  servicesResizeObserver = null
  workloadResizeObserver = null

  trendObservedEl = null
  statusObservedEl = null
  servicesObservedEl = null
  workloadObservedEl = null

  trendChartInstance?.dispose()
  statusChartInstance?.dispose()
  servicesChartInstance?.dispose()
  workloadChartInstance?.dispose()

  trendChartInstance = null
  statusChartInstance = null
  servicesChartInstance = null
  workloadChartInstance = null
}

// ==================== API Fetching ====================

async function fetchOverview(): Promise<void> {
  loading.value = true
  try {
    overview.value = await getAdminDashboardOverviewApi()
    lastUpdatedAt.value = formatNowClock()
    renderAllCharts()
  } catch {
    // Error toast handled by Axios interceptor
  } finally {
    loading.value = false
  }
}

// ==================== Quick Follow-Up Modal ====================

const followUpModalOpen = ref<boolean>(false)
const activeFollowUpItem = ref<AbnormalCheckupBriefItem | null>(null)
const followUpNoteInput = ref<string>('')
const followUpSubmitting = ref<boolean>(false)

const FOLLOW_UP_QUICK_TEMPLATES: string[] = [
  '已电话回访宠物主告知初检异常详情，并发送居家观察与护理指引',
  '已提醒宠物主尽快带爱宠至宠物医院复查皮肤/耳道情况，后续持续跟踪',
  '已联系宠物主确认中止洗护及退款方案，宠物主表示理解与认可',
  '回访反馈爱宠居家状态稳定，症状已有明显缓解，登记完成归档'
]

function openFollowUpModal(item: AbnormalCheckupBriefItem): void {
  activeFollowUpItem.value = item
  followUpNoteInput.value = ''
  followUpModalOpen.value = true
}

function applyFollowUpTemplate(tpl: string): void {
  const cur = followUpNoteInput.value.trim()
  if (cur.includes(tpl)) return
  followUpNoteInput.value = cur ? `${cur}；${tpl}` : tpl
}

async function submitFollowUp(): Promise<void> {
  if (!activeFollowUpItem.value) return
  const note = followUpNoteInput.value.trim()
  if (!note) {
    message.warning('请填写回访跟进说明')
    return
  }

  followUpSubmitting.value = true
  try {
    await recordCheckupFollowUpApi(activeFollowUpItem.value.checkupId, {
      followUpNote: note
    })
    message.success('已登记健康异常回访跟进记录')
    followUpModalOpen.value = false
    activeFollowUpItem.value = null
    await fetchOverview()
  } catch {
    // Error toast handled by Axios interceptor
  } finally {
    followUpSubmitting.value = false
  }
}

function goRoute(path: string): void {
  router.push(path)
}

onMounted(() => {
  fetchOverview()
})

onBeforeUnmount(() => {
  disposeAllCharts()
})
</script>

<template>
  <div class="space-y-6">
    <!-- Top Header Banner -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
    >
      <div>
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <LayoutDashboard class="w-3.5 h-3.5" />
          <span>门店运营与宠物健康双维看板</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">经营健康看板</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          实时汇总今日预约营收、近 14 日履约趋势、服务热度、洗护师负荷率及待跟进健康异常预警。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-3 shrink-0">
        <span v-if="lastUpdatedAt" class="text-xs text-[#9CA3AF] tabular-nums">
          更新于 {{ lastUpdatedAt }}
        </span>
        <n-button secondary :loading="loading" @click="fetchOverview">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新看板数据
        </n-button>
      </div>
    </section>

    <!-- Row 1: 5 Clickable KPI Cards -->
    <section class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
      <!-- KPI 1: Today Appointments -->
      <button
        type="button"
        class="group text-left bg-white rounded-2xl border border-borderWarm hover:border-brand/50 shadow-soft p-5 transition-all cursor-pointer flex flex-col justify-between gap-3"
        @click="goRoute('/admin/appointments')"
      >
        <div class="flex items-center justify-between w-full">
          <span class="text-xs font-medium text-[#6B7280]">今日预约数</span>
          <div class="w-9 h-9 rounded-xl bg-[#EFF6FF] text-[#3B82F6] flex items-center justify-center shrink-0">
            <CalendarCheck class="w-[18px] h-[18px]" />
          </div>
        </div>
        <div>
          <div class="text-2xl sm:text-[26px] font-bold text-[#1F2937] tabular-nums leading-none">
            <n-skeleton v-if="loading && !overview" text width="56px" height="28px" />
            <template v-else>{{ overview?.todayAppointmentCount ?? 0 }}</template>
          </div>
          <div class="mt-2 flex items-center justify-between text-[11px] text-[#9CA3AF]">
            <span>预约调度管理</span>
            <ArrowUpRight class="w-3.5 h-3.5 group-hover:text-brand group-hover:translate-x-0.5 group-hover:-translate-y-0.5 transition-all" />
          </div>
        </div>
      </button>

      <!-- KPI 2: Today Completed -->
      <button
        type="button"
        class="group text-left bg-white rounded-2xl border border-borderWarm hover:border-brand/50 shadow-soft p-5 transition-all cursor-pointer flex flex-col justify-between gap-3"
        @click="goRoute('/admin/appointments')"
      >
        <div class="flex items-center justify-between w-full">
          <span class="text-xs font-medium text-[#6B7280]">今日已完成</span>
          <div class="w-9 h-9 rounded-xl bg-[#ECFDF5] text-[#10B981] flex items-center justify-center shrink-0">
            <CheckCircle2 class="w-[18px] h-[18px]" />
          </div>
        </div>
        <div>
          <div class="text-2xl sm:text-[26px] font-bold text-[#10B981] tabular-nums leading-none">
            <n-skeleton v-if="loading && !overview" text width="56px" height="28px" />
            <template v-else>{{ overview?.todayCompletedCount ?? 0 }}</template>
          </div>
          <div class="mt-2 flex items-center justify-between text-[11px] text-[#9CA3AF]">
            <span>查看今日履约明细</span>
            <ArrowUpRight class="w-3.5 h-3.5 group-hover:text-brand group-hover:translate-x-0.5 group-hover:-translate-y-0.5 transition-all" />
          </div>
        </div>
      </button>

      <!-- KPI 3: Today Revenue -->
      <button
        type="button"
        class="group text-left bg-white rounded-2xl border border-borderWarm hover:border-brand/50 shadow-soft p-5 transition-all cursor-pointer flex flex-col justify-between gap-3"
        @click="goRoute('/admin/appointments')"
      >
        <div class="flex items-center justify-between w-full">
          <span class="text-xs font-medium text-[#6B7280]">今日实收营收</span>
          <div class="w-9 h-9 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
            <Wallet class="w-[18px] h-[18px]" />
          </div>
        </div>
        <div>
          <div class="text-2xl sm:text-[26px] font-bold text-[#1F2937] tabular-nums leading-none truncate">
            <n-skeleton v-if="loading && !overview" text width="88px" height="28px" />
            <template v-else>¥{{ formatCurrency(overview?.todayRevenue) }}</template>
          </div>
          <div class="mt-2 flex items-center justify-between text-[11px] text-[#9CA3AF]">
            <span>已支付有效订单</span>
            <ArrowUpRight class="w-3.5 h-3.5 group-hover:text-brand group-hover:translate-x-0.5 group-hover:-translate-y-0.5 transition-all" />
          </div>
        </div>
      </button>

      <!-- KPI 4: Pending Abnormal Checkups (Danger #E76F51 highlight) -->
      <button
        type="button"
        class="group text-left rounded-2xl border shadow-soft p-5 transition-all cursor-pointer flex flex-col justify-between gap-3"
        :class="
          (overview?.pendingAbnormalCheckups ?? 0) > 0
            ? 'bg-[#FFF7F5] border-[#F5B7A8] hover:border-[#E76F51]'
            : 'bg-white border-borderWarm hover:border-[#E76F51]/50'
        "
        @click="goRoute('/admin/checkups')"
      >
        <div class="flex items-center justify-between w-full">
          <span class="text-xs font-semibold text-[#C94B2F]">待跟进健康异常</span>
          <div class="w-9 h-9 rounded-xl bg-[#FEF1EE] text-[#E76F51] flex items-center justify-center shrink-0">
            <ShieldAlert class="w-[18px] h-[18px]" />
          </div>
        </div>
        <div>
          <div class="text-2xl sm:text-[26px] font-bold text-[#E76F51] tabular-nums leading-none">
            <n-skeleton v-if="loading && !overview" text width="56px" height="28px" />
            <template v-else>{{ overview?.pendingAbnormalCheckups ?? 0 }}</template>
          </div>
          <div class="mt-2 flex items-center justify-between text-[11px] text-[#C94B2F]/80">
            <span>前往初检异常台账</span>
            <ArrowUpRight class="w-3.5 h-3.5 group-hover:translate-x-0.5 group-hover:-translate-y-0.5 transition-all" />
          </div>
        </div>
      </button>

      <!-- KPI 5: Overdue Vaccine/Deworming Pets (Warning #F59E0B highlight) -->
      <button
        type="button"
        class="group text-left rounded-2xl border shadow-soft p-5 transition-all cursor-pointer flex flex-col justify-between gap-3"
        :class="
          (overview?.overdueHealthPetsCount ?? 0) > 0
            ? 'bg-[#FFFDF4] border-[#FDE68A] hover:border-[#F59E0B]'
            : 'bg-white border-borderWarm hover:border-[#F59E0B]/50'
        "
        @click="goRoute('/admin/pets')"
      >
        <div class="flex items-center justify-between w-full">
          <span class="text-xs font-semibold text-[#B45309]">疫苗/驱虫逾期宠物</span>
          <div class="w-9 h-9 rounded-xl bg-[#FFFBEB] text-[#F59E0B] flex items-center justify-center shrink-0">
            <BellRing class="w-[18px] h-[18px]" />
          </div>
        </div>
        <div>
          <div class="text-2xl sm:text-[26px] font-bold text-[#F59E0B] tabular-nums leading-none">
            <n-skeleton v-if="loading && !overview" text width="56px" height="28px" />
            <template v-else>{{ overview?.overdueHealthPetsCount ?? 0 }}</template>
          </div>
          <div class="mt-2 flex items-center justify-between text-[11px] text-[#B45309]/80">
            <span>前往宠物档案查看</span>
            <ArrowUpRight class="w-3.5 h-3.5 group-hover:translate-x-0.5 group-hover:-translate-y-0.5 transition-all" />
          </div>
        </div>
      </button>
    </section>

    <!-- Row 2 (12-col: 8 + 4): 14-Day Dual-Axis Trend & Status Donut -->
    <section class="grid grid-cols-1 xl:grid-cols-12 gap-5">
      <!-- Chart 1: 14-Day Appointments & Revenue Dual-Axis -->
      <div class="xl:col-span-8 bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex flex-col">
        <div class="flex flex-wrap items-center justify-between gap-2 mb-3">
          <div class="flex items-center gap-2">
            <div class="w-8 h-8 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
              <TrendingUp class="w-4 h-4" />
            </div>
            <div>
              <h2 class="text-base font-bold text-[#1F2937] m-0 leading-tight">
                近 14 日预约单量与实收营收
              </h2>
              <p class="text-xs text-[#9CA3AF] m-0 mt-0.5">
                柱状图展示每日有效预约单量，折线图展示当日实收营收走势
              </p>
            </div>
          </div>
        </div>

        <div v-if="loading && !overview" class="h-[310px] flex items-center justify-center">
          <n-skeleton height="280px" width="100%" :sharp="false" class="rounded-xl" />
        </div>
        <div
          v-else-if="!hasTrendData"
          class="h-[310px] flex items-center justify-center rounded-xl bg-[#FAF9F6] border border-dashed border-borderWarm"
        >
          <n-empty description="暂无近 14 日经营趋势数据" />
        </div>
        <div v-else ref="trendChartEl" class="w-full h-[310px]" />
      </div>

      <!-- Chart 2: Appointment Status Distribution Donut -->
      <div class="xl:col-span-4 bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex flex-col">
        <div class="flex items-center gap-2 mb-3">
          <div class="w-8 h-8 rounded-xl bg-apricot-surface text-apricot flex items-center justify-center shrink-0">
            <PieChart class="w-4 h-4" />
          </div>
          <div>
            <h2 class="text-base font-bold text-[#1F2937] m-0 leading-tight">
              预约状态分布
            </h2>
            <p class="text-xs text-[#9CA3AF] m-0 mt-0.5">
              全量预约订单状态占比统计
            </p>
          </div>
        </div>

        <div v-if="loading && !overview" class="h-[310px] flex items-center justify-center">
          <n-skeleton height="280px" width="100%" :sharp="false" class="rounded-xl" />
        </div>
        <div
          v-else-if="!hasStatusData"
          class="h-[310px] flex items-center justify-center rounded-xl bg-[#FAF9F6] border border-dashed border-borderWarm"
        >
          <n-empty description="暂无预约状态分布数据" />
        </div>
        <div v-else ref="statusChartEl" class="w-full h-[310px]" />
      </div>
    </section>

    <!-- Row 3 (12-col: 6 + 6): Top 6 Services & Groomer Workload Ranking -->
    <section class="grid grid-cols-1 xl:grid-cols-12 gap-5">
      <!-- Chart 3: Top 6 Popular Grooming Services -->
      <div class="xl:col-span-6 bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex flex-col">
        <div class="flex items-center justify-between gap-3 mb-3 min-h-[44px]">
          <div class="flex items-center gap-2 min-w-0">
            <div class="w-8 h-8 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
              <BarChart3 class="w-4 h-4" />
            </div>
            <div class="min-w-0">
              <h2 class="text-base font-bold text-[#1F2937] m-0 leading-tight truncate">
                热门洗护项目 Top 6
              </h2>
              <p class="text-xs text-[#9CA3AF] m-0 mt-0.5 truncate">
                按预约热度排序，悬浮查看项目类型与累计营收
              </p>
            </div>
          </div>
          <div class="flex items-center gap-3 text-[11px] text-[#6B7280] shrink-0 whitespace-nowrap">
            <span class="inline-flex items-center gap-1">
              <span class="w-2.5 h-2.5 rounded-sm bg-brand inline-block" />
              主套餐
            </span>
            <span class="inline-flex items-center gap-1">
              <span class="w-2.5 h-2.5 rounded-sm bg-apricot inline-block" />
              加项护理
            </span>
          </div>
        </div>

        <div v-if="loading && !overview" class="h-[290px] flex items-center justify-center">
          <n-skeleton height="260px" width="100%" :sharp="false" class="rounded-xl" />
        </div>
        <div
          v-else-if="!hasTopServicesData"
          class="h-[290px] flex items-center justify-center rounded-xl bg-[#FAF9F6] border border-dashed border-borderWarm"
        >
          <n-empty description="暂无热门洗护项目统计数据" />
        </div>
        <div v-else ref="servicesChartEl" class="w-full h-[290px]" />
      </div>

      <!-- Chart 4: Groomer Workload Ranking -->
      <div class="xl:col-span-6 bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex flex-col">
        <div class="flex items-center justify-between gap-3 mb-3 min-h-[44px]">
          <div class="flex items-center gap-2 min-w-0">
            <div class="w-8 h-8 rounded-xl bg-[#EFF6FF] text-[#3B82F6] flex items-center justify-center shrink-0">
              <Activity class="w-4 h-4" />
            </div>
            <div class="min-w-0">
              <h2 class="text-base font-bold text-[#1F2937] m-0 leading-tight truncate">
                洗护师负荷率排行
              </h2>
              <p class="text-xs text-[#9CA3AF] m-0 mt-0.5 truncate">
                近期排班窗口内已占时长占比（已占 / 排班分钟）
              </p>
            </div>
          </div>
          <div class="flex items-center gap-2.5 text-[11px] text-[#6B7280] shrink-0 whitespace-nowrap">
            <span class="inline-flex items-center gap-1">
              <span class="w-2 h-2 rounded-full bg-brand inline-block" />
              正常
            </span>
            <span class="inline-flex items-center gap-1">
              <span class="w-2 h-2 rounded-full bg-apricot inline-block" />
              ≥60%
            </span>
            <span class="inline-flex items-center gap-1">
              <span class="w-2 h-2 rounded-full bg-[#E76F51] inline-block" />
              ≥85%
            </span>
          </div>
        </div>

        <div v-if="loading && !overview" class="h-[290px] flex items-center justify-center">
          <n-skeleton height="260px" width="100%" :sharp="false" class="rounded-xl" />
        </div>
        <div
          v-else-if="!hasWorkloadData"
          class="h-[290px] flex items-center justify-center rounded-xl bg-[#FAF9F6] border border-dashed border-borderWarm"
        >
          <n-empty description="暂无洗护师排班负荷数据" />
        </div>
        <div v-else ref="workloadChartEl" class="w-full h-[290px]" />
      </div>
    </section>

    <!-- Row 4: Recent Abnormal Checkups Quick Follow-Up Table -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden">
      <div
        class="px-5 py-4 border-b border-borderWarm flex flex-col sm:flex-row sm:items-center justify-between gap-3"
      >
        <div class="flex items-center gap-2.5">
          <div class="w-8 h-8 rounded-xl bg-[#FEF1EE] text-[#E76F51] flex items-center justify-center shrink-0">
            <AlertTriangle class="w-4 h-4" />
          </div>
          <div>
            <div class="flex flex-wrap items-center gap-2">
              <h2 class="text-base font-bold text-[#1F2937] m-0">近期初检健康异常待跟进</h2>
              <n-tag
                v-if="pendingAbnormalTotalCount > 0"
                size="tiny"
                round
                :bordered="false"
                type="error"
                class="tabular-nums"
              >
                {{
                  pendingAbnormalTotalCount > recentAbnormalList.length
                    ? `共 ${pendingAbnormalTotalCount} 条待办（仅展示最近 ${recentAbnormalList.length || 10} 条）`
                    : `${pendingAbnormalTotalCount} 条待办`
                }}
              </n-tag>
            </div>
            <p class="text-xs text-[#9CA3AF] m-0 mt-0.5">
              洗护师初检发现皮肤、耳道、毛发或情绪异常后自动汇入，支持一键登记电话回访结果
            </p>
          </div>
        </div>

        <n-button size="small" secondary type="primary" @click="goRoute('/admin/checkups')">
          <template #icon>
            <ExternalLink class="w-3.5 h-3.5" />
          </template>
          查看全部异常台账
        </n-button>
      </div>

      <div v-if="loading && !overview" class="p-5 space-y-3">
        <n-skeleton v-for="n in 3" :key="n" height="54px" :sharp="false" class="rounded-xl" />
      </div>

      <div v-else-if="recentAbnormalList.length === 0" class="py-12 px-4 text-center">
        <div class="w-12 h-12 rounded-2xl bg-[#ECFDF5] text-[#10B981] flex items-center justify-center mx-auto mb-3">
          <CheckCircle2 class="w-6 h-6" />
        </div>
        <div class="text-sm font-semibold text-[#1F2937]">当前无待跟进的健康异常记录</div>
        <div class="text-xs text-[#9CA3AF] mt-1">所有近期初检异常均已完成回访或暂无异常上报</div>
      </div>

      <template v-else>
        <!-- Desktop Table -->
        <div class="hidden lg:block overflow-x-auto">
          <table class="w-full border-collapse text-left">
            <thead>
              <tr class="bg-[#FAF9F6] border-b border-borderWarm text-xs font-semibold text-[#6B7280]">
                <th class="py-3 px-5 whitespace-nowrap">爱宠 / 订单号</th>
                <th class="py-3 px-4 whitespace-nowrap">宠物主联系</th>
                <th class="py-3 px-4 whitespace-nowrap">初检洗护师</th>
                <th class="py-3 px-4 whitespace-nowrap">异常维度</th>
                <th class="py-3 px-4">异常发现描述</th>
                <th class="py-3 px-4 whitespace-nowrap">登记时间</th>
                <th class="py-3 px-5 text-right whitespace-nowrap">跟进操作</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-borderWarm text-xs">
              <tr
                v-for="row in recentAbnormalList"
                :key="row.checkupId"
                class="hover:bg-[#FAF9F6]/70 transition-colors"
              >
                <td class="py-3.5 px-5 align-top whitespace-nowrap">
                  <div class="flex items-center gap-1.5">
                    <button
                      type="button"
                      class="font-semibold text-sm text-[#1F2937] hover:text-brand transition-colors cursor-pointer bg-transparent border-0 p-0"
                      @click="goRoute(`/pets/${row.petId}`)"
                    >
                      {{ row.petName || '未知爱宠' }}
                    </button>
                    <n-tag size="tiny" round :bordered="false" type="info">
                      {{ getEnumLabel(PET_SPECIES_LABELS, row.petSpecies) }}
                    </n-tag>
                  </div>
                  <button
                    type="button"
                    class="mt-1 text-[11px] text-[#6B7280] hover:text-brand tabular-nums cursor-pointer bg-transparent border-0 p-0"
                    @click="goRoute(`/appointments/${row.appointmentId}`)"
                  >
                    {{ row.orderNo || `#${row.appointmentId}` }}
                  </button>
                </td>

                <td class="py-3.5 px-4 align-top whitespace-nowrap">
                  <div class="font-medium text-[#374151]">{{ row.ownerNickname || '宠物主' }}</div>
                  <div class="text-[#6B7280] mt-0.5 tabular-nums">{{ row.ownerPhone || '-' }}</div>
                </td>

                <td class="py-3.5 px-4 align-top whitespace-nowrap text-[#374151] font-medium">
                  {{ row.groomerNickname || '-' }}
                </td>

                <td class="py-3.5 px-4 align-top max-w-[240px]">
                  <div class="flex flex-wrap gap-1">
                    <n-tag
                      v-for="(badge, idx) in getAbnormalDimensions(row)"
                      :key="`${row.checkupId}-dim-${idx}`"
                      size="tiny"
                      round
                      :bordered="false"
                      :type="badge.type"
                    >
                      {{ badge.label }}
                    </n-tag>
                  </div>
                </td>

                <td class="py-3.5 px-4 align-top max-w-[260px]">
                  <n-tooltip v-if="row.findings && row.findings.length > 36" trigger="hover" placement="top">
                    <template #trigger>
                      <div class="text-[#4B5563] leading-relaxed line-clamp-2 cursor-default">
                        {{ row.findings }}
                      </div>
                    </template>
                    <div class="max-w-[300px] text-xs leading-relaxed">{{ row.findings }}</div>
                  </n-tooltip>
                  <div v-else class="text-[#4B5563] leading-relaxed">
                    {{ row.findings || '未填写文字说明' }}
                  </div>
                </td>

                <td class="py-3.5 px-4 align-top whitespace-nowrap text-[#6B7280] tabular-nums">
                  {{ row.createdAt }}
                </td>

                <td class="py-3.5 px-5 align-top text-right whitespace-nowrap">
                  <n-button
                    v-if="row.followUpStatus === 'PENDING'"
                    size="small"
                    type="primary"
                    secondary
                    @click="openFollowUpModal(row)"
                  >
                    <template #icon>
                      <ClipboardCheck class="w-3.5 h-3.5" />
                    </template>
                    登记回访跟进
                  </n-button>
                  <n-tag
                    v-else
                    size="small"
                    round
                    :bordered="false"
                    :type="getEnumTagType(FOLLOW_UP_STATUS_TAG_TYPES, row.followUpStatus)"
                  >
                    {{ getEnumLabel(FOLLOW_UP_STATUS_LABELS, row.followUpStatus) }}
                  </n-tag>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <!-- Mobile / Tablet Card List -->
        <div class="lg:hidden divide-y divide-borderWarm">
          <article
            v-for="row in recentAbnormalList"
            :key="`m-${row.checkupId}`"
            class="p-4 space-y-2.5 text-xs"
          >
            <div class="flex items-start justify-between gap-2">
              <div>
                <div class="flex items-center gap-1.5">
                  <span class="text-sm font-bold text-[#1F2937]">{{ row.petName || '未知爱宠' }}</span>
                  <n-tag size="tiny" round :bordered="false" type="info">
                    {{ getEnumLabel(PET_SPECIES_LABELS, row.petSpecies) }}
                  </n-tag>
                </div>
                <div class="text-[11px] text-[#9CA3AF] mt-0.5 tabular-nums">
                  {{ row.orderNo || `#${row.appointmentId}` }} · {{ row.createdAt }}
                </div>
              </div>
              <n-button
                v-if="row.followUpStatus === 'PENDING'"
                size="tiny"
                type="primary"
                secondary
                @click="openFollowUpModal(row)"
              >
                登记回访跟进
              </n-button>
            </div>

            <div class="flex flex-wrap items-center gap-3 text-[#6B7280] tabular-nums">
              <span class="inline-flex items-center gap-1">
                <User class="w-3.5 h-3.5 text-[#9CA3AF]" />
                {{ row.ownerNickname || '宠物主' }}
              </span>
              <span v-if="row.ownerPhone" class="inline-flex items-center gap-1">
                <Phone class="w-3.5 h-3.5 text-[#9CA3AF]" />
                {{ row.ownerPhone }}
              </span>
              <span>洗护师：{{ row.groomerNickname || '-' }}</span>
            </div>

            <div class="flex flex-wrap gap-1">
              <n-tag
                v-for="(badge, idx) in getAbnormalDimensions(row)"
                :key="`m-${row.checkupId}-dim-${idx}`"
                size="tiny"
                round
                :bordered="false"
                :type="badge.type"
              >
                {{ badge.label }}
              </n-tag>
            </div>

            <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3 py-2 text-[#4B5563] leading-relaxed">
              {{ row.findings || '未填写异常描述' }}
            </div>
          </article>
        </div>
      </template>
    </section>

    <!-- Follow-Up Registration Modal -->
    <n-modal
      v-model:show="followUpModalOpen"
      preset="card"
      title="登记健康异常回访跟进"
      :style="{ width: '520px', maxWidth: '94vw' }"
      :mask-closable="!followUpSubmitting"
      :closable="!followUpSubmitting"
    >
      <div v-if="activeFollowUpItem" class="space-y-4">
        <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3.5 text-xs space-y-2">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div class="flex items-center gap-1.5">
              <span class="text-sm font-bold text-[#1F2937]">
                {{ activeFollowUpItem.petName || '爱宠' }}
              </span>
              <n-tag size="tiny" round :bordered="false" type="info">
                {{ getEnumLabel(PET_SPECIES_LABELS, activeFollowUpItem.petSpecies) }}
              </n-tag>
            </div>
            <span class="text-[#6B7280] tabular-nums">
              {{ activeFollowUpItem.orderNo || `#${activeFollowUpItem.appointmentId}` }}
            </span>
          </div>

          <div class="flex flex-wrap gap-x-4 gap-y-1 text-[#6B7280] tabular-nums">
            <span>宠物主：{{ activeFollowUpItem.ownerNickname || '-' }}（{{ activeFollowUpItem.ownerPhone || '-' }}）</span>
            <span>初检洗护师：{{ activeFollowUpItem.groomerNickname || '-' }}</span>
          </div>

          <div class="flex flex-wrap gap-1 pt-1">
            <n-tag
              v-for="(badge, idx) in getAbnormalDimensions(activeFollowUpItem)"
              :key="`modal-dim-${idx}`"
              size="tiny"
              round
              :bordered="false"
              :type="badge.type"
            >
              {{ badge.label }}
            </n-tag>
          </div>

          <div v-if="activeFollowUpItem.findings" class="text-[#4B5563] pt-1 border-t border-borderWarm leading-relaxed">
            <span class="font-semibold text-[#1F2937]">初检发现：</span>
            {{ activeFollowUpItem.findings }}
          </div>
        </div>

        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-2">
            快捷回访话术模板（点击填入）
          </label>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="(tpl, idx) in FOLLOW_UP_QUICK_TEMPLATES"
              :key="idx"
              type="button"
              class="px-2.5 py-1 rounded-lg bg-[#FAF9F6] hover:bg-brand-surface border border-borderWarm hover:border-brand/40 text-xs text-[#4B5563] hover:text-brand transition-colors cursor-pointer text-left"
              @click="applyFollowUpTemplate(tpl)"
            >
              + {{ tpl }}
            </button>
          </div>
        </div>

        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-2">
            回访跟进记录 <span class="text-[#E76F51]">*</span>
          </label>
          <n-input
            v-model:value="followUpNoteInput"
            type="textarea"
            :rows="4"
            :maxlength="500"
            show-count
            :disabled="followUpSubmitting"
            placeholder="请记录与宠物主电话/微信回访沟通结果、就诊建议及后续跟进结论..."
          />
        </div>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button :disabled="followUpSubmitting" @click="followUpModalOpen = false">
            取消
          </n-button>
          <n-button
            type="primary"
            :disabled="!followUpNoteInput.trim()"
            :loading="followUpSubmitting"
            @click="submitFollowUp"
          >
            确认登记跟进
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
