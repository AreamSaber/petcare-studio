<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import {
  useMessage,
  type FormInst,
  type FormRules,
  type SelectOption
} from 'naive-ui'
import {
  AlertTriangle,
  ArrowRight,
  CalendarClock,
  CalendarPlus,
  ChevronLeft,
  ChevronRight,
  Clock,
  Coffee,
  Plus,
  RefreshCw,
  Users
} from 'lucide-vue-next'
import {
  batchGenerateSchedulesApi,
  listAdminGroomersApi,
  listAdminSchedulesApi,
  saveAdminScheduleApi,
  updateAdminScheduleApi
} from '@/api/admin'
import { ApiError, ERROR_CODES } from '@/types/api'
import {
  APPLICABLE_SPECIES_LABELS,
  getEnumLabel,
  getEnumTagType,
  type ScheduleStatus
} from '@/types/enums'
import {
  SCHEDULE_STATUS_LABELS,
  SCHEDULE_STATUS_TAG_TYPES,
  type AdminGroomer,
  type ScheduleBatchPayload,
  type ScheduleItem,
  type ScheduleSavePayload,
  type ScheduleUpdatePayload
} from '@/types/workspace'

const router = useRouter()
const message = useMessage()

// ==================== Week Range Helpers ====================

const WEEKDAY_LABELS = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

function getMondayOf(dateStr?: string): dayjs.Dayjs {
  const base = dateStr ? dayjs(dateStr) : dayjs()
  const offset = (base.day() + 6) % 7
  return base.subtract(offset, 'day').startOf('day')
}

const weekStart = ref<dayjs.Dayjs>(getMondayOf())
const todayStr = dayjs().format('YYYY-MM-DD')

interface WeekDayColumn {
  date: string
  weekday: string
  shortDate: string
  isToday: boolean
  isWeekend: boolean
}

const weekDays = computed<WeekDayColumn[]>(() =>
  Array.from({ length: 7 }, (_, idx) => {
    const d = weekStart.value.add(idx, 'day')
    const dateStr = d.format('YYYY-MM-DD')
    return {
      date: dateStr,
      weekday: WEEKDAY_LABELS[idx],
      shortDate: d.format('MM-DD'),
      isToday: dateStr === todayStr,
      isWeekend: idx >= 5
    }
  })
)

const startDateStr = computed<string>(() => weekDays.value[0].date)
const endDateStr = computed<string>(() => weekDays.value[6].date)

// ==================== Core Data State ====================

const loading = ref<boolean>(false)
const groomers = ref<AdminGroomer[]>([])
const schedules = ref<ScheduleItem[]>([])
const filterGroomerId = ref<number | null>(null)

const groomerOptions = computed<SelectOption[]>(() =>
  groomers.value.map((g) => ({
    label: `${g.nickname}（${g.employeeNo}${g.workStatus === 0 ? ' · 已停用' : ''}）`,
    value: g.id
  }))
)

const visibleGroomers = computed<AdminGroomer[]>(() => {
  if (filterGroomerId.value === null) return groomers.value
  return groomers.value.filter((g) => g.id === filterGroomerId.value)
})

const scheduleLookup = computed<Map<string, ScheduleItem>>(() => {
  const map = new Map<string, ScheduleItem>()
  for (const item of schedules.value) {
    map.set(`${item.groomerId}:${item.workDate}`, item)
  }
  return map
})

const weekSummary = computed(() => {
  let workingCells = 0
  let totalCapacity = 0
  let activeOrders = 0
  for (const item of schedules.value) {
    if (item.status === 'WORKING') {
      workingCells += 1
      totalCapacity += item.maxOrders
    }
    activeOrders += item.activeOrderCount || 0
  }
  return { workingCells, totalCapacity, activeOrders }
})

const statusOptions: SelectOption[] = [
  { label: SCHEDULE_STATUS_LABELS.WORKING, value: 'WORKING' },
  { label: SCHEDULE_STATUS_LABELS.REST, value: 'REST' },
  { label: SCHEDULE_STATUS_LABELS.LEAVE, value: 'LEAVE' }
]

async function fetchSchedulesOnly(): Promise<void> {
  loading.value = true
  try {
    schedules.value = await listAdminSchedulesApi({
      startDate: startDateStr.value,
      endDate: endDateStr.value,
      groomerId: filterGroomerId.value ?? undefined
    })
  } catch {
    // Handled by interceptor
  } finally {
    loading.value = false
  }
}

async function fetchAll(): Promise<void> {
  loading.value = true
  try {
    const [groomerList, scheduleList] = await Promise.all([
      listAdminGroomersApi(),
      listAdminSchedulesApi({
        startDate: startDateStr.value,
        endDate: endDateStr.value,
        groomerId: filterGroomerId.value ?? undefined
      })
    ])
    groomers.value = groomerList
    schedules.value = scheduleList
  } catch {
    // Handled by interceptor
  } finally {
    loading.value = false
  }
}

function goPrevWeek(): void {
  weekStart.value = weekStart.value.subtract(7, 'day')
  fetchSchedulesOnly()
}

function goCurrentWeek(): void {
  weekStart.value = getMondayOf()
  fetchSchedulesOnly()
}

function goNextWeek(): void {
  weekStart.value = weekStart.value.add(7, 'day')
  fetchSchedulesOnly()
}

function handleGroomerFilterChange(): void {
  fetchSchedulesOnly()
}

// ==================== Time & Cell Visual Helpers ====================

function normalizeTimeHHmm(timeStr: string | null | undefined): string | null {
  if (!timeStr) return null
  return timeStr.slice(0, 5)
}

function parseMinutes(hhmm: string | null | undefined): number | null {
  if (!hhmm || !/^\d{2}:\d{2}$/.test(hhmm)) return null
  const [h, m] = hhmm.split(':').map(Number)
  return h * 60 + m
}

function validateShiftTimes(
  startTime: string | null,
  endTime: string | null,
  hasBreak: boolean,
  breakStartTime: string | null,
  breakEndTime: string | null
): string | null {
  const s = parseMinutes(startTime)
  const e = parseMinutes(endTime)
  if (s === null || e === null) {
    return '请选择完整的上班与下班时间'
  }
  if (e <= s) {
    return '下班结束时间必须晚于上班开始时间'
  }
  if (hasBreak) {
    const bs = parseMinutes(breakStartTime)
    const be = parseMinutes(breakEndTime)
    if (bs === null || be === null) {
      return '开启午休时段后，请完整填写午休开始与结束时间'
    }
    if (!(s < bs && bs < be && be < e)) {
      return '午休时段必须满足：上班时间 < 午休开始 < 午休结束 < 下班时间'
    }
  }
  return null
}

function getScheduleCell(groomerId: number, dateStr: string): ScheduleItem | undefined {
  return scheduleLookup.value.get(`${groomerId}:${dateStr}`)
}

function getCapacityLevel(schedule: ScheduleItem): 'full' | 'high' | 'normal' {
  if (schedule.maxOrders <= 0) return 'normal'
  if (schedule.activeOrderCount >= schedule.maxOrders) return 'full'
  if (
    schedule.activeOrderCount > 0 &&
    (schedule.activeOrderCount / schedule.maxOrders >= 0.75 ||
      schedule.maxOrders - schedule.activeOrderCount <= 1)
  ) {
    return 'high'
  }
  return 'normal'
}

function getCapacityPercent(schedule: ScheduleItem): number {
  if (!schedule.maxOrders || schedule.maxOrders <= 0) return 0
  return Math.min(100, Math.round((schedule.activeOrderCount / schedule.maxOrders) * 100))
}

function cellCardClass(schedule: ScheduleItem): string {
  if (schedule.status === 'REST') {
    return 'bg-[#F9FAFB] border-[#E5E7EB] hover:border-[#D1D5DB]'
  }
  if (schedule.status === 'LEAVE') {
    return 'bg-[#FFFBEB]/80 border-[#FDE68A] hover:border-[#F59E0B]/70'
  }
  const level = getCapacityLevel(schedule)
  if (level === 'full') {
    return 'bg-[#FEF1EE]/75 border-[#F8C8BC] hover:border-[#E76F51]'
  }
  if (level === 'high') {
    return 'bg-apricot-surface/75 border-apricot/50 hover:border-apricot'
  }
  return 'bg-white border-borderWarm hover:border-brand/60 hover:bg-brand-surface/20'
}

function loadBadgeClass(schedule: ScheduleItem): string {
  const level = getCapacityLevel(schedule)
  if (level === 'full') {
    return 'bg-[#FEE2E2] text-[#C94B2F] font-semibold'
  }
  if (level === 'high') {
    return 'bg-[#FEF3C7] text-[#B45309] font-semibold'
  }
  return 'bg-brand-surface text-brand font-medium'
}

function getInitial(name: string | null | undefined): string {
  return (name || '洗').trim().slice(0, 1).toUpperCase()
}

// ==================== Single-Day Schedule Edit Modal ====================

const singleModalOpen = ref<boolean>(false)
const singleSaving = ref<boolean>(false)
const singleFormRef = ref<FormInst | null>(null)
const singleProtectionError = ref<string | null>(null)
const editingScheduleId = ref<number | null>(null)
const editingGroomer = ref<AdminGroomer | null>(null)
const editingActiveOrders = ref<number>(0)

const singleForm = reactive<{
  groomerId: number
  workDate: string
  startTime: string | null
  endTime: string | null
  hasBreak: boolean
  breakStartTime: string | null
  breakEndTime: string | null
  maxOrders: number | null
  status: ScheduleStatus
  remark: string
}>({
  groomerId: 0,
  workDate: '',
  startTime: '09:00',
  endTime: '18:00',
  hasBreak: true,
  breakStartTime: '12:00',
  breakEndTime: '13:00',
  maxOrders: 6,
  status: 'WORKING',
  remark: ''
})

const singleFormRules: FormRules = {
  status: [{ required: true, message: '请选择排班状态', trigger: ['change'] }],
  maxOrders: [
    {
      required: true,
      type: 'number',
      message: '请输入最大接单上限（1~30）',
      trigger: ['blur', 'change']
    }
  ],
  remark: [{ max: 255, message: '排班备注不能超过 255 个字符', trigger: ['blur', 'input'] }]
}

function openSingleScheduleModal(groomer: AdminGroomer, dateStr: string): void {
  const existing = getScheduleCell(groomer.id, dateStr)
  editingGroomer.value = groomer
  singleProtectionError.value = null

  singleForm.groomerId = groomer.id
  singleForm.workDate = dateStr

  if (existing) {
    editingScheduleId.value = existing.id
    editingActiveOrders.value = existing.activeOrderCount || 0
    singleForm.startTime = normalizeTimeHHmm(existing.startTime) ?? '09:00'
    singleForm.endTime = normalizeTimeHHmm(existing.endTime) ?? '18:00'
    const hasBreak = Boolean(existing.breakStartTime && existing.breakEndTime)
    singleForm.hasBreak = hasBreak
    singleForm.breakStartTime = normalizeTimeHHmm(existing.breakStartTime) ?? '12:00'
    singleForm.breakEndTime = normalizeTimeHHmm(existing.breakEndTime) ?? '13:00'
    singleForm.maxOrders = existing.maxOrders ?? 6
    singleForm.status = existing.status
    singleForm.remark = existing.remark ?? ''
  } else {
    editingScheduleId.value = null
    editingActiveOrders.value = 0
    singleForm.startTime = '09:00'
    singleForm.endTime = '18:00'
    singleForm.hasBreak = true
    singleForm.breakStartTime = '12:00'
    singleForm.breakEndTime = '13:00'
    singleForm.maxOrders = 6
    singleForm.status = 'WORKING'
    singleForm.remark = ''
  }

  singleModalOpen.value = true
}

function goReassignAppointments(groomerId?: number, dateStr?: string): void {
  singleModalOpen.value = false
  batchModalOpen.value = false
  const query: Record<string, string> = {}
  if (groomerId) query.groomerId = String(groomerId)
  if (dateStr) query.date = dateStr
  router.push({ path: '/admin/appointments', query })
}

async function handleSubmitSingleSchedule(): Promise<void> {
  singleProtectionError.value = null
  try {
    await singleFormRef.value?.validate()
  } catch {
    return
  }

  const timeErr = validateShiftTimes(
    singleForm.startTime,
    singleForm.endTime,
    singleForm.hasBreak,
    singleForm.breakStartTime,
    singleForm.breakEndTime
  )
  if (timeErr) {
    message.warning(timeErr)
    return
  }

  const breakStart = singleForm.hasBreak ? singleForm.breakStartTime : null
  const breakEnd = singleForm.hasBreak ? singleForm.breakEndTime : null
  const remark = singleForm.remark.trim() || null
  const maxOrders = singleForm.maxOrders ?? 6

  singleSaving.value = true
  try {
    if (editingScheduleId.value !== null) {
      const updatePayload: ScheduleUpdatePayload = {
        startTime: singleForm.startTime!,
        endTime: singleForm.endTime!,
        breakStartTime: breakStart,
        breakEndTime: breakEnd,
        maxOrders,
        status: singleForm.status,
        remark
      }
      await updateAdminScheduleApi(editingScheduleId.value, updatePayload, { silentError: true })
      message.success('排班信息已更新')
    } else {
      const savePayload: ScheduleSavePayload = {
        groomerId: singleForm.groomerId,
        workDate: singleForm.workDate,
        startTime: singleForm.startTime!,
        endTime: singleForm.endTime!,
        breakStartTime: breakStart,
        breakEndTime: breakEnd,
        maxOrders,
        status: singleForm.status,
        remark
      }
      await saveAdminScheduleApi(savePayload, { silentError: true })
      message.success('单日排班已保存')
    }

    singleModalOpen.value = false
    await fetchSchedulesOnly()
  } catch (err: unknown) {
    if (err instanceof ApiError && err.code === ERROR_CODES.SCHEDULE_HAS_ACTIVE_ORDERS) {
      singleProtectionError.value =
        err.message ||
        '该排班时段内已有进行中的有效预约订单，不可改为休息/请假、缩减班次或下调最大接单数，请先改派对应订单。'
    } else if (err instanceof Error) {
      message.error(err.message)
    } else {
      message.error('保存排班失败，请稍后重试')
    }
  } finally {
    singleSaving.value = false
  }
}

// ==================== Batch Generate Modal ====================

const batchModalOpen = ref<boolean>(false)
const batchSaving = ref<boolean>(false)
const batchFormRef = ref<FormInst | null>(null)
const batchProtectionError = ref<string | null>(null)

const batchForm = reactive<{
  groomerIds: number[]
  dateRange: [string, string] | null
  startTime: string | null
  endTime: string | null
  hasBreak: boolean
  breakStartTime: string | null
  breakEndTime: string | null
  maxOrders: number | null
  status: ScheduleStatus
  overwriteExisting: boolean
  remark: string
}>({
  groomerIds: [],
  dateRange: null,
  startTime: '09:00',
  endTime: '18:00',
  hasBreak: true,
  breakStartTime: '12:00',
  breakEndTime: '13:00',
  maxOrders: 6,
  status: 'WORKING',
  overwriteExisting: false,
  remark: ''
})

const batchSpanDays = computed<number>(() => {
  if (!batchForm.dateRange) return 0
  const [start, end] = batchForm.dateRange
  return dayjs(end).diff(dayjs(start), 'day') + 1
})

const batchFormRules: FormRules = {
  groomerIds: [
    {
      required: true,
      type: 'array',
      min: 1,
      message: '请至少选择一位洗护师',
      trigger: ['change']
    }
  ],
  maxOrders: [
    {
      required: true,
      type: 'number',
      message: '请输入最大接单上限（1~30）',
      trigger: ['blur', 'change']
    }
  ],
  remark: [{ max: 255, message: '排班备注不能超过 255 个字符', trigger: ['blur', 'input'] }]
}

function openBatchModal(): void {
  batchProtectionError.value = null
  batchForm.groomerIds = groomers.value.filter((g) => g.workStatus === 1).map((g) => g.id)
  batchForm.dateRange = [startDateStr.value, endDateStr.value]
  batchForm.startTime = '09:00'
  batchForm.endTime = '18:00'
  batchForm.hasBreak = true
  batchForm.breakStartTime = '12:00'
  batchForm.breakEndTime = '13:00'
  batchForm.maxOrders = 6
  batchForm.status = 'WORKING'
  batchForm.overwriteExisting = false
  batchForm.remark = ''
  batchModalOpen.value = true
}

function selectAllActiveGroomers(): void {
  batchForm.groomerIds = groomers.value.filter((g) => g.workStatus === 1).map((g) => g.id)
}

function handleBatchDateRangeUpdate(val: string | [string, string] | null): void {
  if (Array.isArray(val) && val.length === 2) {
    batchForm.dateRange = [val[0], val[1]]
  } else {
    batchForm.dateRange = null
  }
}

async function handleSubmitBatch(): Promise<void> {
  batchProtectionError.value = null
  try {
    await batchFormRef.value?.validate()
  } catch {
    return
  }

  if (!batchForm.dateRange) {
    message.warning('请选择批量排班的日期范围')
    return
  }

  const [startDate, endDate] = batchForm.dateRange
  const spanGap = dayjs(endDate).diff(dayjs(startDate), 'day')
  if (spanGap < 0) {
    message.warning('结束日期不能早于开始日期')
    return
  }
  if (batchSpanDays.value > 60) {
    message.warning('批量排班日期跨度不能超过 60 天（含首尾），请缩短日期范围')
    return
  }

  const timeErr = validateShiftTimes(
    batchForm.startTime,
    batchForm.endTime,
    batchForm.hasBreak,
    batchForm.breakStartTime,
    batchForm.breakEndTime
  )
  if (timeErr) {
    message.warning(timeErr)
    return
  }

  const payload: ScheduleBatchPayload = {
    groomerIds: [...batchForm.groomerIds],
    startDate,
    endDate,
    startTime: batchForm.startTime!,
    endTime: batchForm.endTime!,
    breakStartTime: batchForm.hasBreak ? batchForm.breakStartTime : null,
    breakEndTime: batchForm.hasBreak ? batchForm.breakEndTime : null,
    maxOrders: batchForm.maxOrders ?? 6,
    status: batchForm.status,
    overwriteExisting: batchForm.overwriteExisting,
    remark: batchForm.remark.trim() || null
  }

  batchSaving.value = true
  try {
    const res = await batchGenerateSchedulesApi(payload, { silentError: true })
    message.success(
      `批量排班完成：新增 ${res.createdCount} 条，更新 ${res.updatedCount} 条，跳过 ${res.skippedCount} 条`
    )
    batchModalOpen.value = false
    await fetchSchedulesOnly()
  } catch (err: unknown) {
    if (err instanceof ApiError && err.code === ERROR_CODES.SCHEDULE_HAS_ACTIVE_ORDERS) {
      batchProtectionError.value =
        err.message ||
        '所选日期范围内部分已有排班存在进行中的有效预约订单，开启覆盖修改会破坏现有订单时间窗口，请先改派订单或关闭「覆盖已有排班」。'
    } else if (err instanceof Error) {
      message.error(err.message)
    } else {
      message.error('批量生成排班失败，请稍后重试')
    }
  } finally {
    batchSaving.value = false
  }
}

onMounted(() => {
  fetchAll()
})
</script>

<template>
  <div class="space-y-5">
    <!-- Top Header & Week Summary -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col lg:flex-row lg:items-center justify-between gap-4"
    >
      <div>
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <CalendarClock class="w-3.5 h-3.5" />
          <span>洗护师周排班矩阵与接单库存</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">排班库存管理</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          点击任意单元格配置单日班次、午休窗口与接单上限；已有有效订单的排班受并发与防超卖保护。
        </p>
      </div>

      <div class="grid grid-cols-3 gap-2.5 shrink-0">
        <div class="px-3.5 py-2.5 rounded-xl bg-brand-surface/50 border border-brand/20">
          <div class="text-[11px] text-brand font-medium">本周出勤班次</div>
          <div class="text-lg font-bold text-brand tabular-nums mt-0.5">
            {{ weekSummary.workingCells }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-[#FAF9F6] border border-borderWarm">
          <div class="text-[11px] text-[#6B7280]">周总接单上限</div>
          <div class="text-lg font-bold text-[#1F2937] tabular-nums mt-0.5">
            {{ weekSummary.totalCapacity }}
          </div>
        </div>
        <div class="px-3.5 py-2.5 rounded-xl bg-apricot-surface/70 border border-apricot/30">
          <div class="text-[11px] text-[#C86E22] font-medium">当前占用单量</div>
          <div class="text-lg font-bold text-[#C86E22] tabular-nums mt-0.5">
            {{ weekSummary.activeOrders }}
          </div>
        </div>
      </div>
    </section>

    <!-- Toolbar & Weekly Calendar Matrix -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 space-y-4">
      <!-- Top Control Toolbar -->
      <div class="flex flex-wrap items-center justify-between gap-3">
        <!-- Week Switcher -->
        <div class="flex flex-wrap items-center gap-2">
          <div class="inline-flex items-center rounded-xl border border-borderWarm bg-[#FAF9F6] p-1 gap-1">
            <n-button size="small" quaternary @click="goPrevWeek">
              <template #icon>
                <ChevronLeft class="w-4 h-4" />
              </template>
              上一周
            </n-button>
            <n-button size="small" secondary type="primary" @click="goCurrentWeek">
              本周
            </n-button>
            <n-button size="small" quaternary icon-placement="right" @click="goNextWeek">
              <template #icon>
                <ChevronRight class="w-4 h-4" />
              </template>
              下一周
            </n-button>
          </div>

          <div
            class="px-3 py-1.5 rounded-xl bg-brand-surface/50 border border-brand/20 text-sm font-semibold text-brand tabular-nums"
          >
            {{ startDateStr }} ~ {{ endDateStr }}
          </div>
        </div>

        <!-- Groomer Filter + Primary CTA -->
        <div class="flex flex-wrap items-center gap-2.5">
          <n-select
            v-model:value="filterGroomerId"
            :options="groomerOptions"
            placeholder="筛选指定洗护师"
            clearable
            :style="{ width: '200px' }"
            @update:value="handleGroomerFilterChange"
          />

          <n-button secondary :loading="loading" @click="fetchAll">
            <template #icon>
              <RefreshCw class="w-4 h-4" />
            </template>
            刷新
          </n-button>

          <n-button type="primary" @click="openBatchModal">
            <template #icon>
              <CalendarPlus class="w-4 h-4" />
            </template>
            批量生成排班
          </n-button>
        </div>
      </div>

      <!-- Status Legend -->
      <div class="flex flex-wrap items-center gap-4 text-xs text-[#6B7280] pb-1">
        <span class="inline-flex items-center gap-1.5">
          <span class="w-2.5 h-2.5 rounded-full bg-[#10B981]" />
          正常接单
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="w-2.5 h-2.5 rounded-full bg-[#9CA3AF]" />
          休息日
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="w-2.5 h-2.5 rounded-full bg-[#F59E0B]" />
          请假
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="w-2.5 h-2.5 rounded-full bg-[#F4A261]" />
          接近满载（≥75%）
        </span>
        <span class="inline-flex items-center gap-1.5">
          <span class="w-2.5 h-2.5 rounded-full bg-[#E76F51]" />
          已约满
        </span>
      </div>

      <!-- Matrix Loading Skeleton -->
      <div v-if="loading && groomers.length === 0" class="space-y-3">
        <n-skeleton v-for="i in 4" :key="i" height="86px" :sharp="false" class="rounded-xl" />
      </div>

      <!-- Empty State when no groomers -->
      <div
        v-else-if="visibleGroomers.length === 0"
        class="py-12 text-center rounded-2xl bg-[#FAF9F6] border border-borderWarm"
      >
        <div
          class="w-12 h-12 rounded-2xl bg-brand-surface text-brand mx-auto flex items-center justify-center mb-3"
        >
          <Users class="w-6 h-6" />
        </div>
        <div class="text-sm font-semibold text-[#1F2937]">暂无匹配的洗护师</div>
        <p class="text-xs text-[#6B7280] mt-1 mb-4">
          请先在「洗护师管理」中创建洗护师档案，或清空筛选条件。
        </p>
        <n-button size="small" type="primary" secondary @click="router.push('/admin/groomers')">
          前往洗护师管理
        </n-button>
      </div>

      <!-- Weekly Calendar Matrix Table -->
      <n-spin v-else :show="loading">
        <div class="overflow-x-auto rounded-2xl border border-borderWarm">
          <table class="w-full border-collapse min-w-[980px] table-fixed">
            <thead>
              <tr class="bg-[#FAF9F6] border-b border-borderWarm">
                <th
                  class="w-[188px] text-left py-3 px-4 text-xs font-semibold text-[#4B5563] sticky left-0 z-10 bg-[#FAF9F6] border-r border-borderWarm"
                >
                  洗护师
                </th>
                <th
                  v-for="day in weekDays"
                  :key="day.date"
                  class="py-3 px-2.5 text-center border-r border-borderWarm last:border-r-0"
                  :class="day.isToday ? 'bg-brand-surface/55' : ''"
                >
                  <div class="flex items-center justify-center gap-1.5">
                    <span
                      class="text-xs font-bold"
                      :class="
                        day.isToday
                          ? 'text-brand'
                          : day.isWeekend
                            ? 'text-[#C86E22]'
                            : 'text-[#1F2937]'
                      "
                    >
                      {{ day.weekday }}
                    </span>
                    <span
                      v-if="day.isToday"
                      class="px-1.5 py-0.5 rounded-full text-[10px] font-semibold bg-brand text-white leading-none"
                    >
                      今天
                    </span>
                  </div>
                  <div class="text-[11px] text-[#6B7280] tabular-nums mt-0.5">
                    {{ day.shortDate }}
                  </div>
                </th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="groomer in visibleGroomers"
                :key="groomer.id"
                class="border-b border-borderWarm last:border-b-0"
              >
                <!-- Groomer Sticky Column -->
                <td
                  class="py-3 px-4 sticky left-0 z-10 bg-white border-r border-borderWarm align-middle"
                >
                  <div class="flex items-center gap-2.5">
                    <n-avatar
                      round
                      :size="36"
                      :src="groomer.avatarUrl || undefined"
                      class="bg-brand-surface text-brand font-bold text-xs shrink-0"
                    >
                      {{ getInitial(groomer.nickname) }}
                    </n-avatar>
                    <div class="min-w-0">
                      <div class="flex items-center gap-1">
                        <span class="text-sm font-semibold text-[#1F2937] truncate">
                          {{ groomer.nickname }}
                        </span>
                        <n-tag
                          v-if="groomer.workStatus === 0"
                          size="tiny"
                          :bordered="false"
                          round
                          type="default"
                        >
                          停用
                        </n-tag>
                      </div>
                      <div class="text-[11px] text-[#6B7280] tabular-nums truncate mt-0.5">
                        {{ groomer.employeeNo }} · {{ getEnumLabel(APPLICABLE_SPECIES_LABELS, groomer.specialtySpecies) }}
                      </div>
                    </div>
                  </div>
                </td>

                <!-- 7 Day Schedule Cells -->
                <td
                  v-for="day in weekDays"
                  :key="`${groomer.id}-${day.date}`"
                  class="p-2 border-r border-borderWarm last:border-r-0 align-top"
                  :class="day.isToday ? 'bg-brand-surface/15' : 'bg-[#FAF9F6]/30'"
                >
                  <template v-if="getScheduleCell(groomer.id, day.date)">
                    <button
                      v-for="cell in [getScheduleCell(groomer.id, day.date)!]"
                      :key="cell.id"
                      type="button"
                      class="w-full min-h-[112px] text-left p-2.5 rounded-xl border transition-all cursor-pointer flex flex-col justify-between gap-1.5"
                      :class="cellCardClass(cell)"
                      @click="openSingleScheduleModal(groomer, day.date)"
                    >
                      <div class="flex items-center justify-between gap-1">
                        <n-tag
                          size="tiny"
                          round
                          :bordered="false"
                          :type="getEnumTagType(SCHEDULE_STATUS_TAG_TYPES, cell.status)"
                        >
                          {{ getEnumLabel(SCHEDULE_STATUS_LABELS, cell.status) }}
                        </n-tag>
                        <span
                          class="px-1.5 py-0.5 rounded-full text-[11px] tabular-nums leading-none"
                          :class="loadBadgeClass(cell)"
                        >
                          {{ cell.activeOrderCount }}/{{ cell.maxOrders }}
                        </span>
                      </div>

                      <div
                        class="flex items-center gap-1 text-xs font-semibold text-[#1F2937] tabular-nums"
                      >
                        <Clock class="w-3 h-3 text-[#6B7280] shrink-0" />
                        <span>
                          {{ normalizeTimeHHmm(cell.startTime) }}–{{ normalizeTimeHHmm(cell.endTime) }}
                        </span>
                      </div>

                      <div
                        v-if="cell.breakStartTime && cell.breakEndTime"
                        class="flex items-center gap-1 text-[11px] text-[#6B7280] tabular-nums"
                      >
                        <Coffee class="w-3 h-3 text-[#9CA3AF] shrink-0" />
                        <span>
                          休 {{ normalizeTimeHHmm(cell.breakStartTime) }}–{{ normalizeTimeHHmm(cell.breakEndTime) }}
                        </span>
                      </div>

                      <!-- Load progress bar -->
                      <div
                        v-if="cell.status === 'WORKING'"
                        class="w-full h-1 rounded-full bg-black/5 overflow-hidden"
                      >
                        <div
                          class="h-full rounded-full transition-all"
                          :class="
                            getCapacityLevel(cell) === 'full'
                              ? 'bg-[#E76F51]'
                              : getCapacityLevel(cell) === 'high'
                                ? 'bg-[#F59E0B]'
                                : 'bg-brand'
                          "
                          :style="{ width: `${getCapacityPercent(cell)}%` }"
                        />
                      </div>

                      <div
                        v-if="cell.remark"
                        class="text-[11px] text-[#6B7280] truncate"
                        :title="cell.remark"
                      >
                        {{ cell.remark }}
                      </div>
                    </button>
                  </template>

                  <!-- Unscheduled Cell Placeholder -->
                  <button
                    v-else
                    type="button"
                    class="w-full min-h-[112px] rounded-xl border border-dashed border-[#D8D3CA] bg-white/60 hover:border-brand hover:bg-brand-surface/35 text-[#9CA3AF] hover:text-brand flex flex-col items-center justify-center gap-1 transition-all cursor-pointer"
                    @click="openSingleScheduleModal(groomer, day.date)"
                  >
                    <Plus class="w-4 h-4" />
                    <span class="text-xs font-medium">排班</span>
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </n-spin>
    </section>

    <!-- Single-Day Schedule Edit Modal -->
    <n-modal
      v-model:show="singleModalOpen"
      preset="card"
      :title="editingScheduleId !== null ? '编辑单日排班' : '新增单日排班'"
      class="max-w-[94vw] sm:max-w-[540px]"
      :bordered="false"
      :mask-closable="false"
    >
      <div
        v-if="editingGroomer"
        class="mb-4 p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm flex flex-wrap items-center justify-between gap-2 text-xs"
      >
        <div class="flex items-center gap-2">
          <span class="font-bold text-[#1F2937] text-sm">{{ editingGroomer.nickname }}</span>
          <span class="text-[#6B7280] tabular-nums">({{ editingGroomer.employeeNo }})</span>
          <span class="text-[#D1D5DB]">|</span>
          <span class="font-semibold text-brand tabular-nums">{{ singleForm.workDate }}</span>
        </div>
        <n-tag
          v-if="editingScheduleId !== null"
          size="small"
          round
          :bordered="false"
          :type="editingActiveOrders > 0 ? 'warning' : 'default'"
          class="tabular-nums"
        >
          当前有效预约：{{ editingActiveOrders }} 单
        </n-tag>
      </div>

      <!-- Explicit 40906 Protection Warning Alert -->
      <n-alert
        v-if="singleProtectionError"
        type="warning"
        title="排班变更受保护（存在有效预约订单）"
        class="mb-4 rounded-xl"
      >
        <template #icon>
          <AlertTriangle class="w-4 h-4" />
        </template>
        <div class="space-y-2.5">
          <p class="m-0 text-xs leading-relaxed">{{ singleProtectionError }}</p>
          <n-button
            size="small"
            type="warning"
            secondary
            @click="goReassignAppointments(singleForm.groomerId, singleForm.workDate)"
          >
            前往预约调度中心改派订单
            <template #icon>
              <ArrowRight class="w-3.5 h-3.5" />
            </template>
          </n-button>
        </div>
      </n-alert>

      <n-form
        ref="singleFormRef"
        :model="singleForm"
        :rules="singleFormRules"
        label-placement="top"
      >
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="排班状态" path="status">
            <n-select v-model:value="singleForm.status" :options="statusOptions" />
          </n-form-item>

          <n-form-item label="最大接单上限（1~30单）" path="maxOrders">
            <n-input-number
              v-model:value="singleForm.maxOrders"
              :min="1"
              :max="30"
              class="w-full tabular-nums"
            />
          </n-form-item>

          <n-form-item label="上班开始时间">
            <n-time-picker
              v-model:formatted-value="singleForm.startTime"
              format="HH:mm"
              value-format="HH:mm"
              :actions="['confirm']"
              placeholder="选择上班时间"
              class="w-full"
            />
          </n-form-item>

          <n-form-item label="下班结束时间">
            <n-time-picker
              v-model:formatted-value="singleForm.endTime"
              format="HH:mm"
              value-format="HH:mm"
              :actions="['confirm']"
              placeholder="选择下班时间"
              class="w-full"
            />
          </n-form-item>
        </div>

        <div class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm mb-4 space-y-3">
          <div class="flex items-center justify-between">
            <div>
              <div class="text-sm font-medium text-[#1F2937]">配置午休时段</div>
              <div class="text-xs text-[#6B7280]">
                开启后，午休窗口将自动从前台可预约时段中屏蔽
              </div>
            </div>
            <n-switch v-model:value="singleForm.hasBreak" />
          </div>

          <div v-if="singleForm.hasBreak" class="grid grid-cols-2 gap-3 pt-1">
            <div>
              <div class="text-xs text-[#4B5563] mb-1">午休开始</div>
              <n-time-picker
                v-model:formatted-value="singleForm.breakStartTime"
                format="HH:mm"
                value-format="HH:mm"
                :actions="['confirm']"
                placeholder="如 12:00"
                class="w-full"
              />
            </div>
            <div>
              <div class="text-xs text-[#4B5563] mb-1">午休结束</div>
              <n-time-picker
                v-model:formatted-value="singleForm.breakEndTime"
                format="HH:mm"
                value-format="HH:mm"
                :actions="['confirm']"
                placeholder="如 13:00"
                class="w-full"
              />
            </div>
          </div>
        </div>

        <n-form-item label="排班备注（可选）" path="remark">
          <n-input
            v-model:value="singleForm.remark"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-count
            placeholder="例如：下午承接大型犬专场 / 门店培训半天"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="singleModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="singleSaving" @click="handleSubmitSingleSchedule">
            保存排班
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Batch Generate Schedules Modal -->
    <n-modal
      v-model:show="batchModalOpen"
      preset="card"
      title="批量生成排班计划"
      class="max-w-[94vw] sm:max-w-[600px]"
      :bordered="false"
      :mask-closable="false"
    >
      <!-- Explicit 40906 Protection Warning Alert for Batch Overwrite -->
      <n-alert
        v-if="batchProtectionError"
        type="warning"
        title="批量覆盖排班受保护（命中已有有效订单）"
        class="mb-4 rounded-xl"
      >
        <template #icon>
          <AlertTriangle class="w-4 h-4" />
        </template>
        <div class="space-y-2.5">
          <p class="m-0 text-xs leading-relaxed">{{ batchProtectionError }}</p>
          <n-button size="small" type="warning" secondary @click="goReassignAppointments()">
            前往预约调度中心改派订单
            <template #icon>
              <ArrowRight class="w-3.5 h-3.5" />
            </template>
          </n-button>
        </div>
      </n-alert>

      <n-form
        ref="batchFormRef"
        :model="batchForm"
        :rules="batchFormRules"
        label-placement="top"
      >
        <n-form-item path="groomerIds">
          <template #label>
            <div class="flex items-center justify-between w-full gap-3">
              <span>选择洗护师（可多选）</span>
              <div class="flex items-center gap-2">
                <n-button text size="tiny" type="primary" @click="selectAllActiveGroomers">
                  全选在职洗护师
                </n-button>
                <n-button text size="tiny" @click="batchForm.groomerIds = []">清空</n-button>
              </div>
            </div>
          </template>
          <n-select
            v-model:value="batchForm.groomerIds"
            :options="groomerOptions"
            multiple
            placeholder="请选择要批量排班的洗护师"
            max-tag-count="responsive"
          />
        </n-form-item>

        <n-form-item>
          <template #label>
            <div class="flex items-center gap-2">
              <span>排班日期范围（单次最多 60 天）</span>
              <n-tag
                v-if="batchSpanDays > 0"
                size="tiny"
                round
                :bordered="false"
                :type="batchSpanDays > 60 ? 'error' : 'info'"
                class="tabular-nums"
              >
                共 {{ batchSpanDays }} 天
              </n-tag>
            </div>
          </template>
          <n-date-picker
            :formatted-value="batchForm.dateRange"
            type="daterange"
            format="yyyy-MM-dd"
            value-format="yyyy-MM-dd"
            clearable
            class="w-full"
            @update:formatted-value="handleBatchDateRangeUpdate"
          />
        </n-form-item>

        <div class="grid grid-cols-1 sm:grid-cols-2 gap-x-4">
          <n-form-item label="排班状态">
            <n-select v-model:value="batchForm.status" :options="statusOptions" />
          </n-form-item>

          <n-form-item label="每日最大接单上限（1~30单）" path="maxOrders">
            <n-input-number
              v-model:value="batchForm.maxOrders"
              :min="1"
              :max="30"
              class="w-full tabular-nums"
            />
          </n-form-item>

          <n-form-item label="上班开始时间">
            <n-time-picker
              v-model:formatted-value="batchForm.startTime"
              format="HH:mm"
              value-format="HH:mm"
              :actions="['confirm']"
              class="w-full"
            />
          </n-form-item>

          <n-form-item label="下班结束时间">
            <n-time-picker
              v-model:formatted-value="batchForm.endTime"
              format="HH:mm"
              value-format="HH:mm"
              :actions="['confirm']"
              class="w-full"
            />
          </n-form-item>
        </div>

        <div class="p-3.5 rounded-xl bg-[#FAF9F6] border border-borderWarm mb-4 space-y-3">
          <div class="flex items-center justify-between">
            <span class="text-sm font-medium text-[#1F2937]">统一设置午休时段</span>
            <n-switch v-model:value="batchForm.hasBreak" />
          </div>
          <div v-if="batchForm.hasBreak" class="grid grid-cols-2 gap-3">
            <div>
              <div class="text-xs text-[#4B5563] mb-1">午休开始</div>
              <n-time-picker
                v-model:formatted-value="batchForm.breakStartTime"
                format="HH:mm"
                value-format="HH:mm"
                :actions="['confirm']"
                class="w-full"
              />
            </div>
            <div>
              <div class="text-xs text-[#4B5563] mb-1">午休结束</div>
              <n-time-picker
                v-model:formatted-value="batchForm.breakEndTime"
                format="HH:mm"
                value-format="HH:mm"
                :actions="['confirm']"
                class="w-full"
              />
            </div>
          </div>
        </div>

        <div class="p-3.5 rounded-xl bg-apricot-surface/50 border border-apricot/30 mb-4 flex items-center justify-between gap-3">
          <div>
            <div class="text-sm font-medium text-[#1F2937]">覆盖已有排班</div>
            <div class="text-xs text-[#6B7280] mt-0.5">
              关闭时自动跳过已有排班日期；开启后将更新无冲突的已有排班。
            </div>
          </div>
          <n-switch v-model:value="batchForm.overwriteExisting" />
        </div>

        <n-form-item label="批量备注（可选）" path="remark">
          <n-input
            v-model:value="batchForm.remark"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-count
            placeholder="例如：本月标准早晚班排班计划"
          />
        </n-form-item>
      </n-form>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="batchModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="batchSaving" @click="handleSubmitBatch">
            确认批量生成
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
