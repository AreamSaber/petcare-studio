<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import dayjs, { type Dayjs } from 'dayjs'
import {
  CalendarDays,
  CalendarRange,
  ChevronLeft,
  ChevronRight,
  Clock,
  Coffee,
  MessageSquareText,
  RefreshCw
} from 'lucide-vue-next'
import { listGroomerSchedulesApi } from '@/api/groomer'
import { getEnumLabel, getEnumTagType } from '@/types/enums'
import {
  SCHEDULE_STATUS_LABELS,
  SCHEDULE_STATUS_TAG_TYPES,
  type ScheduleItem
} from '@/types/workspace'

const WEEKDAY_NAMES = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']

function getWeekMonday(date: Dayjs): Dayjs {
  const dayOfWeek = date.day()
  const offset = dayOfWeek === 0 ? -6 : 1 - dayOfWeek
  return date.add(offset, 'day').startOf('day')
}

const todayStr = dayjs().format('YYYY-MM-DD')
const anchorMondayStr = ref<string>(getWeekMonday(dayjs()).format('YYYY-MM-DD'))
const anchorMonday = computed<Dayjs>(() => dayjs(anchorMondayStr.value))
const viewDays = ref<7 | 14>(7)
const loading = ref<boolean>(true)
const schedules = ref<ScheduleItem[]>([])

const startDateStr = computed<string>(() => anchorMonday.value.format('YYYY-MM-DD'))
const endDateStr = computed<string>(() =>
  anchorMonday.value.add(viewDays.value - 1, 'day').format('YYYY-MM-DD')
)

const rangeTitle = computed<string>(() => {
  const start = anchorMonday.value
  const end = anchorMonday.value.add(viewDays.value - 1, 'day')
  if (start.year() === end.year()) {
    return `${start.format('YYYY年MM月DD日')} - ${end.format('MM月DD日')}`
  }
  return `${start.format('YYYY年MM月DD日')} - ${end.format('YYYY年MM月DD日')}`
})

interface DayCardModel {
  dateStr: string
  displayDate: string
  weekdayLabel: string
  isToday: boolean
  isPast: boolean
  isWeekend: boolean
  schedule: ScheduleItem | null
}

const scheduleMap = computed<Record<string, ScheduleItem>>(() => {
  const map: Record<string, ScheduleItem> = {}
  for (const item of schedules.value) {
    if (item.workDate) {
      map[item.workDate] = item
    }
  }
  return map
})

const dayCards = computed<DayCardModel[]>(() => {
  const result: DayCardModel[] = []
  for (let i = 0; i < viewDays.value; i++) {
    const d = anchorMonday.value.add(i, 'day')
    const dateStr = d.format('YYYY-MM-DD')
    const dow = d.day()
    result.push({
      dateStr,
      displayDate: d.format('MM月DD日'),
      weekdayLabel: WEEKDAY_NAMES[dow] ?? '',
      isToday: dateStr === todayStr,
      isPast: dateStr < todayStr,
      isWeekend: dow === 0 || dow === 6,
      schedule: scheduleMap.value[dateStr] ?? null
    })
  }
  return result
})

const summaryStats = computed(() => {
  let workingDays = 0
  let restOrLeaveDays = 0
  let totalBooked = 0
  let totalCapacity = 0

  for (const card of dayCards.value) {
    const sch = card.schedule
    if (!sch) continue
    if (sch.status === 'WORKING') {
      workingDays += 1
      totalBooked += sch.activeOrderCount ?? 0
      totalCapacity += sch.maxOrders ?? 0
    } else {
      restOrLeaveDays += 1
    }
  }

  const loadPercent = totalCapacity > 0 ? Math.min(100, Math.round((totalBooked / totalCapacity) * 100)) : 0
  return {
    workingDays,
    restOrLeaveDays,
    totalBooked,
    totalCapacity,
    loadPercent
  }
})

function formatClock(timeStr: string | null | undefined): string {
  if (!timeStr) return '--:--'
  return timeStr.slice(0, 5)
}

function getLoadPercent(schedule: ScheduleItem): number {
  if (!schedule.maxOrders || schedule.maxOrders <= 0) return 0
  return Math.min(100, Math.round((schedule.activeOrderCount / schedule.maxOrders) * 100))
}

function getLoadColor(schedule: ScheduleItem): string {
  const pct = getLoadPercent(schedule)
  if (pct >= 100) return '#E76F51'
  if (pct >= 75) return '#F59E0B'
  return '#2A9D8F'
}

function getLoadTextClass(schedule: ScheduleItem): string {
  const pct = getLoadPercent(schedule)
  if (pct >= 100) return 'text-[#E76F51]'
  if (pct >= 75) return 'text-[#D97706]'
  return 'text-brand'
}

async function fetchSchedules(): Promise<void> {
  loading.value = true
  try {
    schedules.value = await listGroomerSchedulesApi({
      startDate: startDateStr.value,
      endDate: endDateStr.value
    })
  } catch {
    // Error toast handled by Axios interceptor
  } finally {
    loading.value = false
  }
}

function shiftWeeks(deltaWeeks: number): void {
  anchorMondayStr.value = anchorMonday.value.add(deltaWeeks * 7, 'day').format('YYYY-MM-DD')
  fetchSchedules()
}

function goCurrentWeek(): void {
  anchorMondayStr.value = getWeekMonday(dayjs()).format('YYYY-MM-DD')
  fetchSchedules()
}

function setViewDays(days: 7 | 14): void {
  if (viewDays.value === days) return
  viewDays.value = days
  fetchSchedules()
}

onMounted(() => {
  fetchSchedules()
})
</script>

<template>
  <div class="space-y-6">
    <!-- Header & Navigation Controls -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 space-y-4"
    >
      <div class="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
        <div>
          <div
            class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
          >
            <CalendarDays class="w-3.5 h-3.5" />
            <span>个人排班与接单负荷</span>
          </div>
          <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">我的排班日历</h1>
          <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
            查看班次起止时间、午休安排及每日预约单量饱和度；如需调班或请假请联系门店管理员。
          </p>
        </div>

        <div class="flex flex-wrap items-center gap-2 shrink-0">
          <!-- 7-day / 14-day view toggle -->
          <div class="inline-flex items-center rounded-xl bg-[#FAF9F6] border border-borderWarm p-1">
            <button
              type="button"
              class="px-3 py-1 rounded-lg text-xs font-medium transition-all cursor-pointer border-0"
              :class="
                viewDays === 7
                  ? 'bg-brand text-white shadow-sm'
                  : 'bg-transparent text-[#4B5563] hover:text-brand'
              "
              @click="setViewDays(7)"
            >
              7 天周视图
            </button>
            <button
              type="button"
              class="px-3 py-1 rounded-lg text-xs font-medium transition-all cursor-pointer border-0"
              :class="
                viewDays === 14
                  ? 'bg-brand text-white shadow-sm'
                  : 'bg-transparent text-[#4B5563] hover:text-brand'
              "
              @click="setViewDays(14)"
            >
              14 天双周视图
            </button>
          </div>

          <n-button secondary size="small" :loading="loading" @click="fetchSchedules">
            <template #icon>
              <RefreshCw class="w-3.5 h-3.5" />
            </template>
            刷新
          </n-button>
        </div>
      </div>

      <!-- Week Navigator + Period Summary -->
      <div
        class="pt-4 border-t border-borderWarm flex flex-col md:flex-row md:items-center justify-between gap-3"
      >
        <div class="flex flex-wrap items-center gap-2">
          <n-button size="small" secondary @click="shiftWeeks(-1)">
            <template #icon>
              <ChevronLeft class="w-4 h-4" />
            </template>
            上一周
          </n-button>
          <n-button size="small" type="primary" ghost @click="goCurrentWeek">
            本周
          </n-button>
          <n-button size="small" secondary icon-placement="right" @click="shiftWeeks(1)">
            <template #icon>
              <ChevronRight class="w-4 h-4" />
            </template>
            下一周
          </n-button>

          <div
            class="inline-flex items-center gap-1.5 ml-1 text-sm font-semibold text-[#1F2937] tabular-nums"
          >
            <CalendarRange class="w-4 h-4 text-brand shrink-0" />
            <span>{{ rangeTitle }}</span>
          </div>
        </div>

        <div class="flex flex-wrap items-center gap-3 text-xs text-[#6B7280] tabular-nums">
          <span>
            正常接单
            <strong class="text-brand font-bold">{{ summaryStats.workingDays }}</strong> 天
          </span>
          <span class="text-borderWarm">|</span>
          <span>
            休息/请假
            <strong class="text-[#374151] font-semibold">{{ summaryStats.restOrLeaveDays }}</strong> 天
          </span>
          <span class="text-borderWarm">|</span>
          <span>
            已接单负荷
            <strong class="text-[#1F2937] font-bold">
              {{ summaryStats.totalBooked }} / {{ summaryStats.totalCapacity }}
            </strong>
            ({{ summaryStats.loadPercent }}%)
          </span>
        </div>
      </div>
    </section>

    <!-- Loading Skeleton Grid -->
    <section v-if="loading && schedules.length === 0" class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-4">
      <div
        v-for="n in viewDays"
        :key="n"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 space-y-3"
      >
        <n-skeleton text width="60%" height="18px" />
        <n-skeleton text :repeat="2" />
        <n-skeleton text width="80%" />
      </div>
    </section>

    <!-- Schedule Day Cards Grid -->
    <section v-else class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 auto-rows-fr gap-4">
      <article
        v-for="card in dayCards"
        :key="card.dateStr"
        class="h-full rounded-2xl border p-5 flex flex-col gap-3 transition-all"
        :class="[
          card.isToday
            ? 'bg-white border-brand ring-2 ring-brand/15 shadow-soft'
            : card.schedule?.status === 'WORKING'
              ? 'bg-white border-borderWarm shadow-soft hover:border-brand/40'
              : 'bg-[#FCFBF8] border-borderWarm/90'
        ]"
      >
        <!-- Card Top: Date + Weekday + Status Tag -->
        <div class="flex-1 flex flex-col gap-3">
          <div class="flex items-start justify-between gap-2">
            <div>
              <div class="flex items-center gap-1.5">
                <span class="text-base font-bold text-[#1F2937] tabular-nums">
                  {{ card.displayDate }}
                </span>
                <span
                  class="text-xs font-medium px-2 py-0.5 rounded-md"
                  :class="
                    card.isWeekend
                      ? 'bg-apricot-surface text-[#C26A27]'
                      : 'bg-[#F3F4F6] text-[#4B5563]'
                  "
                >
                  {{ card.weekdayLabel }}
                </span>
                <span
                  v-if="card.isToday"
                  class="text-[11px] font-semibold px-2 py-0.5 rounded-full bg-brand text-white"
                >
                  今天
                </span>
              </div>
              <div class="text-[11px] text-[#9CA3AF] mt-1 tabular-nums">{{ card.dateStr }}</div>
            </div>

            <n-tag
              v-if="card.schedule"
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(SCHEDULE_STATUS_TAG_TYPES, card.schedule.status)"
            >
              {{ getEnumLabel(SCHEDULE_STATUS_LABELS, card.schedule.status) }}
            </n-tag>
            <n-tag v-else size="small" round :bordered="false" type="default">
              未排班
            </n-tag>
          </div>

          <!-- Schedule Detail Body -->
          <template v-if="card.schedule">
            <div
              v-if="card.schedule.status === 'WORKING'"
              class="space-y-2.5 pt-2 border-t border-borderWarm"
            >
              <!-- Shift Hours -->
              <div class="flex items-center justify-between text-xs">
                <span class="inline-flex items-center gap-1.5 text-[#6B7280]">
                  <Clock class="w-3.5 h-3.5 text-brand shrink-0" />
                  班次时段
                </span>
                <span class="font-semibold text-[#1F2937] tabular-nums">
                  {{ formatClock(card.schedule.startTime) }} - {{ formatClock(card.schedule.endTime) }}
                </span>
              </div>

              <!-- Break Hours -->
              <div class="flex items-center justify-between text-xs">
                <span class="inline-flex items-center gap-1.5 text-[#6B7280]">
                  <Coffee class="w-3.5 h-3.5 text-apricot shrink-0" />
                  休息时段
                </span>
                <span
                  v-if="card.schedule.breakStartTime && card.schedule.breakEndTime"
                  class="font-medium text-[#4B5563] tabular-nums"
                >
                  {{ formatClock(card.schedule.breakStartTime) }} - {{ formatClock(card.schedule.breakEndTime) }}
                </span>
                <span v-else class="text-[#9CA3AF]">无固定午休</span>
              </div>

              <!-- Booking Load Progress -->
              <div class="pt-1.5">
                <div class="flex items-center justify-between text-xs mb-1.5 tabular-nums">
                  <span class="text-[#6B7280]">预约单量负荷</span>
                  <span class="font-bold" :class="getLoadTextClass(card.schedule)">
                    {{ card.schedule.activeOrderCount }} / {{ card.schedule.maxOrders }} 单
                    ({{ getLoadPercent(card.schedule) }}%)
                  </span>
                </div>
                <n-progress
                  type="line"
                  :percentage="getLoadPercent(card.schedule)"
                  :color="getLoadColor(card.schedule)"
                  rail-color="#EFECE6"
                  :height="8"
                  :border-radius="999"
                  :show-indicator="false"
                />
              </div>
            </div>

            <!-- REST / LEAVE State -->
            <div
              v-else
              class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3.5 py-3 text-xs text-[#6B7280] leading-relaxed"
            >
              <div class="font-medium text-[#374151]">
                {{ card.schedule.status === 'LEAVE' ? '当日已登记请假，暂停对外开放预约。' : '当日为排班休息日，不对外开放接单。' }}
              </div>
              <div
                v-if="card.schedule.activeOrderCount > 0"
                class="mt-1 text-[#D97706] tabular-nums"
              >
                注意：当前仍有 {{ card.schedule.activeOrderCount }} 笔历史待处理预约，请联系管理员确认转派。
              </div>
            </div>

            <!-- Remark -->
            <div
              v-if="card.schedule.remark"
              class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3 py-2 text-xs text-[#4B5563] flex items-start gap-1.5 leading-relaxed"
            >
              <MessageSquareText class="w-3.5 h-3.5 text-[#9CA3AF] shrink-0 mt-0.5" />
              <span class="break-words">{{ card.schedule.remark }}</span>
            </div>
          </template>

          <!-- No Schedule Record -->
          <div
            v-else
            class="flex-1 min-h-[108px] rounded-xl border border-dashed border-borderWarm bg-[#FAF9F6]/80 px-3.5 py-5 flex items-center justify-center text-center text-xs text-[#9CA3AF]"
          >
            {{ card.isPast ? '当日无排班记录' : '管理员暂未生成当日排班' }}
          </div>
        </div>
      </article>
    </section>
  </div>
</template>
