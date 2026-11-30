<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useDialog, useMessage } from 'naive-ui'
import {
  AlertTriangle,
  ArrowRight,
  CalendarClock,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  ExternalLink,
  FileHeart,
  KeyRound,
  PawPrint,
  Phone,
  RefreshCw,
  Scissors,
  ShieldAlert,
  Sparkles,
  Star,
  Stethoscope,
  User,
  UserX,
  Wind
} from 'lucide-vue-next'
import AppointmentStepper from '@/components/AppointmentStepper.vue'
import CheckupDrawer from '@/components/CheckupDrawer.vue'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
import {
  advanceStageApi,
  checkInAppointmentApi,
  getGroomerDashboardApi,
  markNoShowApi,
  startCheckupApi
} from '@/api/groomer'
import { getHealthTimelineApi } from '@/api/health'
import { getPetDetailApi } from '@/api/pet'
import {
  APPOINTMENT_STATUS_LABELS,
  APPOINTMENT_STATUS_TAG_TYPES,
  CHECKUP_COAT_LABELS,
  CHECKUP_EAR_LABELS,
  CHECKUP_MOOD_LABELS,
  CHECKUP_SKIN_LABELS,
  COAT_TYPE_LABELS,
  HEALTH_RECORD_TYPE_LABELS,
  HEALTH_RECORD_TYPE_TAG_TYPES,
  PET_GENDER_LABELS,
  PET_SIZE_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  SERVICE_STAGE_LABELS,
  SERVICE_STAGE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { HealthRecord, Pet } from '@/types/models'
import type { GroomerDashboard, GroomerQueueItem, GroomingCheckupEntity } from '@/types/workspace'

const router = useRouter()
const message = useMessage()
const dialog = useDialog()

// ==================== Dashboard State ====================

const loading = ref<boolean>(true)
const dashboard = ref<GroomerDashboard | null>(null)
const queueFilter = ref<'ALL' | 'CONFIRMED' | 'IN_SERVICE' | 'COMPLETED'>('ALL')
const actionLoadingId = ref<number | null>(null)

const sortedQueue = computed<GroomerQueueItem[]>(() => {
  const list = dashboard.value?.todayQueue ?? []
  return [...list].sort((a, b) => {
    const cmp = (a.startTime || '').localeCompare(b.startTime || '')
    return cmp !== 0 ? cmp : a.id - b.id
  })
})

const filteredQueue = computed<GroomerQueueItem[]>(() => {
  if (queueFilter.value === 'ALL') {
    return sortedQueue.value
  }
  return sortedQueue.value.filter((item) => item.status === queueFilter.value)
})

const filterOptions = computed<Array<{ key: 'ALL' | 'CONFIRMED' | 'IN_SERVICE' | 'COMPLETED'; label: string; count: number }>>(() => {
  const all = sortedQueue.value
  return [
    { key: 'ALL', label: '今日全部', count: all.length },
    {
      key: 'CONFIRMED',
      label: '待到店',
      count: all.filter((item) => item.status === 'CONFIRMED').length
    },
    {
      key: 'IN_SERVICE',
      label: '服务中',
      count: all.filter((item) => item.status === 'IN_SERVICE').length
    },
    {
      key: 'COMPLETED',
      label: '已完成',
      count: all.filter((item) => item.status === 'COMPLETED').length
    }
  ]
})

async function fetchDashboard(): Promise<void> {
  loading.value = true
  try {
    dashboard.value = await getGroomerDashboardApi()
  } catch {
    // Error toast handled by Axios interceptor
  } finally {
    loading.value = false
  }
}

function formatTimeRange(startTime?: string | null, endTime?: string | null): string {
  const s = startTime ? startTime.slice(0, 5) : '--:--'
  const e = endTime ? endTime.slice(0, 5) : '--:--'
  return `${s} - ${e}`
}

function formatRating(val: number | null | undefined): string {
  if (val === null || val === undefined || Number.isNaN(Number(val))) {
    return '0.00'
  }
  return Number(val).toFixed(2)
}

function hasHighSeverityAlert(item: GroomerQueueItem): boolean {
  return (item.alertTags ?? []).some((tag) => (tag.severity || '').toUpperCase() === 'HIGH')
}

function getAbnormalSummaryLabels(item: GroomerQueueItem): string[] {
  const checkup = item.checkup
  if (!checkup) return []
  const labels: string[] = []
  if (checkup.skinStatus !== 'NORMAL') {
    labels.push(`皮肤：${getEnumLabel(CHECKUP_SKIN_LABELS, checkup.skinStatus)}`)
  }
  if (checkup.earStatus !== 'NORMAL') {
    labels.push(`耳道：${getEnumLabel(CHECKUP_EAR_LABELS, checkup.earStatus)}`)
  }
  if (checkup.coatStatus !== 'NORMAL') {
    labels.push(`毛发：${getEnumLabel(CHECKUP_COAT_LABELS, checkup.coatStatus)}`)
  }
  if (checkup.moodStatus !== 'CALM') {
    labels.push(`情绪：${getEnumLabel(CHECKUP_MOOD_LABELS, checkup.moodStatus)}`)
  }
  return labels
}

// ==================== Check-in Modal ====================

const checkInModalOpen = ref<boolean>(false)
const activeCheckInOrder = ref<GroomerQueueItem | null>(null)
const verifyCodeInput = ref<string>('')
const checkInSubmitting = ref<boolean>(false)

function openCheckInModal(item: GroomerQueueItem): void {
  activeCheckInOrder.value = item
  verifyCodeInput.value = ''
  checkInModalOpen.value = true
}

function handleVerifyCodeInput(val: string): void {
  verifyCodeInput.value = val.replace(/\D/g, '').slice(0, 6)
}

async function submitCheckIn(): Promise<void> {
  if (!activeCheckInOrder.value) return
  const code = verifyCodeInput.value.trim()
  if (code.length !== 6) {
    message.warning('请输入完整的 6 位到店核销码')
    return
  }

  checkInSubmitting.value = true
  try {
    await checkInAppointmentApi(activeCheckInOrder.value.id, { verifyCode: code })
    message.success('核销到店成功，请准备开始洗护前健康初检')
    checkInModalOpen.value = false
    activeCheckInOrder.value = null
    await fetchDashboard()
  } catch {
    // Handled by Axios interceptor
  } finally {
    checkInSubmitting.value = false
  }
}

// ==================== Mark No-Show ====================

function confirmMarkNoShow(item: GroomerQueueItem): void {
  dialog.warning({
    title: '确认标记为爽约（未到店）？',
    content: `订单 ${item.orderNo}（${item.petName || '爱宠'}）标记爽约后将释放对应排班库存并结束本单履约，该操作不可撤销。`,
    positiveText: '确认标记爽约',
    negativeText: '再等等看',
    onPositiveClick: async () => {
      actionLoadingId.value = item.id
      try {
        await markNoShowApi(item.id)
        message.warning('已标记该预约单为未到店爽约')
        await fetchDashboard()
      } catch {
        // Handled by Axios interceptor
      } finally {
        actionLoadingId.value = null
      }
    }
  })
}

// ==================== Checkup Flow ====================

const checkupDrawerOpen = ref<boolean>(false)
const activeCheckupOrder = ref<GroomerQueueItem | null>(null)
const activeCheckupInitial = ref<GroomingCheckupEntity | null>(null)

async function handleStartCheckup(item: GroomerQueueItem): Promise<void> {
  actionLoadingId.value = item.id
  try {
    const updated = await startCheckupApi(item.id)
    activeCheckupOrder.value = updated
    activeCheckupInitial.value = null
    checkupDrawerOpen.value = true
    await fetchDashboard()
  } catch {
    // Handled by Axios interceptor
  } finally {
    actionLoadingId.value = null
  }
}

function openContinueCheckup(item: GroomerQueueItem): void {
  activeCheckupOrder.value = item
  activeCheckupInitial.value = null
  checkupDrawerOpen.value = true
}

function openReviseCheckup(item: GroomerQueueItem): void {
  activeCheckupOrder.value = item
  activeCheckupInitial.value = item.checkup
  checkupDrawerOpen.value = true
}

function handleCheckupSubmitted(): void {
  activeCheckupInitial.value = null
  fetchDashboard()
}

// ==================== Stage Advance & Care Advice Modal ====================

const careAdviceModalOpen = ref<boolean>(false)
const activeCareAdviceOrder = ref<GroomerQueueItem | null>(null)
const careAdviceInput = ref<string>('')
const careAdviceSubmitting = ref<boolean>(false)

const CARE_ADVICE_CHIPS: string[] = [
  '回家后注意保暖，24 小时内避免吹冷风或再次沾水',
  '建议每 2-3 天顺毛梳理一次，预防耳后及腋下打结',
  '耳道已温和清洁护理，日常请保持干燥、避免进水',
  '本次初检有轻微皮肤敏感，建议近 3-5 天留意避免抓挠',
  '毛发已做深层柔顺护毛，建议 3-4 周后定期复洗保养'
]

async function handleAdvanceToGrooming(item: GroomerQueueItem): Promise<void> {
  actionLoadingId.value = item.id
  try {
    await advanceStageApi(item.id, { targetStage: 'GROOMING' })
    message.success(`${item.petName || '爱宠'} 洗浴完成，已进入吹干造型阶段`)
    await fetchDashboard()
  } catch {
    // Handled by Axios interceptor
  } finally {
    actionLoadingId.value = null
  }
}

function openCareAdviceModal(item: GroomerQueueItem): void {
  activeCareAdviceOrder.value = item
  careAdviceInput.value = item.checkup?.careAdvice || ''
  careAdviceModalOpen.value = true
}

function appendCareAdviceChip(chip: string): void {
  const current = careAdviceInput.value.trim()
  if (current.includes(chip)) return
  careAdviceInput.value = current ? `${current}；${chip}` : chip
}

async function submitReadyPickup(): Promise<void> {
  if (!activeCareAdviceOrder.value) return
  careAdviceSubmitting.value = true
  try {
    await advanceStageApi(activeCareAdviceOrder.value.id, {
      targetStage: 'READY_PICKUP',
      careAdvice: careAdviceInput.value.trim() || null
    })
    message.success('已保存护理建议并通知宠物主到店接回')
    careAdviceModalOpen.value = false
    activeCareAdviceOrder.value = null
    await fetchDashboard()
  } catch {
    // Handled by Axios interceptor
  } finally {
    careAdviceSubmitting.value = false
  }
}

function confirmFinishHandover(item: GroomerQueueItem): void {
  dialog.success({
    title: '确认已完成宠物交接？',
    content: `请确认宠物主已接回 ${item.petName || '爱宠'} 并当面交代洗护后护理事项。确认后订单状态将变更为「已完成」。`,
    positiveText: '确认交接完成',
    negativeText: '暂未交接',
    onPositiveClick: async () => {
      actionLoadingId.value = item.id
      try {
        await advanceStageApi(item.id, { targetStage: 'FINISHED' })
        message.success(`订单 ${item.orderNo} 已顺利完成交接`)
        await fetchDashboard()
      } catch {
        // Handled by Axios interceptor
      } finally {
        actionLoadingId.value = null
      }
    }
  })
}

// ==================== Readonly Pet Health Summary Drawer ====================

const viewportWidth = ref<number>(typeof window !== 'undefined' ? window.innerWidth : 1280)

function handleResize(): void {
  viewportWidth.value = window.innerWidth
}

const petDrawerWidth = computed<number>(() =>
  Math.min(540, Math.max(320, Math.round(viewportWidth.value * 0.92)))
)

const petDrawerOpen = ref<boolean>(false)
const petDrawerLoading = ref<boolean>(false)
const activePetId = ref<number | null>(null)
const activePetDetail = ref<Pet | null>(null)
const activePetTimeline = ref<HealthRecord[]>([])

async function openPetHealthDrawer(petId: number): Promise<void> {
  activePetId.value = petId
  petDrawerOpen.value = true
  petDrawerLoading.value = true
  activePetDetail.value = null
  activePetTimeline.value = []

  try {
    const [detail, timelinePage] = await Promise.all([
      getPetDetailApi(petId),
      getHealthTimelineApi(petId, { page: 1, size: 10 })
    ])
    if (activePetId.value === petId) {
      activePetDetail.value = detail
      activePetTimeline.value = timelinePage.records ?? []
    }
  } catch {
    // Handled by Axios interceptor
  } finally {
    if (activePetId.value === petId) {
      petDrawerLoading.value = false
    }
  }
}

function goAppointmentDetail(id: number): void {
  router.push(`/appointments/${id}`)
}

function goFullPetProfile(petId: number): void {
  petDrawerOpen.value = false
  router.push(`/pets/${petId}`)
}

onMounted(() => {
  window.addEventListener('resize', handleResize)
  fetchDashboard()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
})
</script>

<template>
  <div class="space-y-6">
    <!-- Top Header Strip -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
    >
      <div>
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <Scissors class="w-3.5 h-3.5" />
          <span>洗护师一线执行中心</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">今日洗护工作台</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          按预约时段有序接待：核销到店 → 禁忌核对与健康初检 → 洗浴吹干造型 → 护理建议与交接完成。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-button secondary :loading="loading" @click="fetchDashboard">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新今日队列
        </n-button>
        <n-button type="primary" ghost @click="router.push('/groomer/schedules')">
          <template #icon>
            <CalendarClock class="w-4 h-4" />
          </template>
          查看我的排班
        </n-button>
      </div>
    </section>

    <!-- Top 4 KPI Cards -->
    <section class="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
      <!-- KPI 1: Today Pending -->
      <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex items-center justify-between gap-4">
        <div class="min-w-0">
          <div class="text-xs font-medium text-[#6B7280]">今日待到店</div>
          <div class="mt-2 text-3xl font-bold text-[#1F2937] tabular-nums leading-none">
            <n-skeleton v-if="loading && !dashboard" text width="48px" height="30px" />
            <template v-else>{{ dashboard?.todayPendingCount ?? 0 }}</template>
          </div>
          <div class="mt-2 text-xs text-[#9CA3AF]">已确认预约，等待核销码到店</div>
        </div>
        <div class="w-12 h-12 rounded-2xl bg-[#EFF6FF] text-[#3B82F6] flex items-center justify-center shrink-0">
          <KeyRound class="w-6 h-6" />
        </div>
      </div>

      <!-- KPI 2: In Service -->
      <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex items-center justify-between gap-4">
        <div class="min-w-0">
          <div class="text-xs font-medium text-[#6B7280]">服务进行中</div>
          <div class="mt-2 text-3xl font-bold text-brand tabular-nums leading-none">
            <n-skeleton v-if="loading && !dashboard" text width="48px" height="30px" />
            <template v-else>{{ dashboard?.todayInServiceCount ?? 0 }}</template>
          </div>
          <div class="mt-2 text-xs text-[#9CA3AF]">初检、洗浴、造型与待接回</div>
        </div>
        <div class="w-12 h-12 rounded-2xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
          <Stethoscope class="w-6 h-6" />
        </div>
      </div>

      <!-- KPI 3: Completed Today -->
      <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex items-center justify-between gap-4">
        <div class="min-w-0">
          <div class="text-xs font-medium text-[#6B7280]">今日已完成</div>
          <div class="mt-2 text-3xl font-bold text-[#10B981] tabular-nums leading-none">
            <n-skeleton v-if="loading && !dashboard" text width="48px" height="30px" />
            <template v-else>{{ dashboard?.todayCompletedCount ?? 0 }}</template>
          </div>
          <div class="mt-2 text-xs text-[#9CA3AF]">已交付宠物主并归档记录</div>
        </div>
        <div class="w-12 h-12 rounded-2xl bg-[#ECFDF5] text-[#10B981] flex items-center justify-center shrink-0">
          <CheckCircle2 class="w-6 h-6" />
        </div>
      </div>

      <!-- KPI 4: Avg Rating & Cumulative Orders -->
      <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 flex items-center justify-between gap-4">
        <div class="min-w-0">
          <div class="text-xs font-medium text-[#6B7280]">我的综合评分</div>
          <div class="mt-2 flex items-baseline gap-1.5">
            <n-skeleton v-if="loading && !dashboard" text width="64px" height="30px" />
            <template v-else>
              <span class="text-3xl font-bold text-[#1F2937] tabular-nums leading-none">
                {{ formatRating(dashboard?.avgRating) }}
              </span>
              <span class="text-xs font-medium text-[#9CA3AF]">/ 5.0</span>
            </template>
          </div>
          <div class="mt-2 text-xs text-[#6B7280] tabular-nums">
            累计完成
            <span class="font-semibold text-[#1F2937]">{{ dashboard?.totalCompletedOrders ?? 0 }}</span>
            单洗护履约
          </div>
        </div>
        <div class="w-12 h-12 rounded-2xl bg-apricot-surface text-apricot flex items-center justify-center shrink-0">
          <Star class="w-6 h-6 fill-current" />
        </div>
      </div>
    </section>

    <!-- Today's Service Queue -->
    <section class="space-y-4">
      <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div class="flex items-center gap-2">
          <h2 class="text-lg font-bold text-[#1F2937] m-0">今日待洗护队列</h2>
          <span class="text-xs text-[#6B7280] bg-white border border-borderWarm px-2.5 py-0.5 rounded-full tabular-nums">
            按开始时间升序 · 共 {{ sortedQueue.length }} 单
          </span>
        </div>

        <div class="flex flex-wrap items-center gap-1.5">
          <button
            v-for="tab in filterOptions"
            :key="tab.key"
            type="button"
            class="px-3 py-1.5 rounded-xl text-xs font-medium border transition-all cursor-pointer tabular-nums"
            :class="
              queueFilter === tab.key
                ? 'bg-brand text-white border-brand shadow-sm'
                : 'bg-white text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
            "
            @click="queueFilter = tab.key"
          >
            {{ tab.label }} ({{ tab.count }})
          </button>
        </div>
      </div>

      <!-- Loading Skeletons -->
      <div v-if="loading && !dashboard" class="space-y-4">
        <div
          v-for="n in 3"
          :key="n"
          class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 space-y-3"
        >
          <n-skeleton text width="35%" height="20px" />
          <n-skeleton text :repeat="2" />
          <n-skeleton text width="50%" />
        </div>
      </div>

      <!-- Empty State -->
      <div
        v-else-if="filteredQueue.length === 0"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft py-14 px-6 text-center"
      >
        <div class="w-14 h-14 rounded-2xl bg-brand-surface text-brand flex items-center justify-center mx-auto mb-3">
          <PawPrint class="w-7 h-7" />
        </div>
        <div class="text-base font-semibold text-[#1F2937]">
          {{ queueFilter === 'ALL' ? '今日暂无待处理的洗护队列' : '当前筛选状态下暂无订单' }}
        </div>
        <p class="text-xs text-[#6B7280] mt-1.5 mb-4">
          {{
            queueFilter === 'ALL'
              ? '可以查看未来几日的排班负荷，或翻阅历史服务记录复盘客户护理建议。'
              : '切换其他状态筛选，或点击刷新同步最新到店预约。'
          }}
        </p>
        <n-button v-if="queueFilter !== 'ALL'" secondary size="small" @click="queueFilter = 'ALL'">
          查看今日全部队列
        </n-button>
      </div>

      <!-- Queue Task Cards -->
      <div v-else class="space-y-4">
        <article
          v-for="item in filteredQueue"
          :key="item.id"
          class="bg-white rounded-2xl border shadow-soft overflow-hidden transition-all"
          :class="
            hasHighSeverityAlert(item)
              ? 'border-[#F5B7A8] ring-1 ring-[#E76F51]/15'
              : item.status === 'IN_SERVICE'
                ? 'border-brand/40'
                : 'border-borderWarm'
          "
        >
          <!-- Card Header: Time Window + Order No + Status/Stage + Pending Cancel Warning -->
          <div
            class="px-5 py-3.5 border-b border-borderWarm flex flex-wrap items-center justify-between gap-3"
            :class="hasHighSeverityAlert(item) ? 'bg-[#FFF9F7]' : 'bg-[#FAF9F6]/70'"
          >
            <div class="flex flex-wrap items-center gap-2.5">
              <div
                class="inline-flex items-center gap-1.5 px-3 py-1 rounded-xl bg-white border border-borderWarm text-sm font-bold text-[#1F2937] tabular-nums"
              >
                <Clock class="w-4 h-4 text-brand shrink-0" />
                <span>{{ formatTimeRange(item.startTime, item.endTime) }}</span>
                <span class="text-xs font-normal text-[#6B7280] ml-0.5">
                  ({{ item.totalDurationMinutes }} 分钟)
                </span>
              </div>

              <span class="text-xs text-[#6B7280] tabular-nums">
                单号：{{ item.orderNo }}
              </span>

              <n-tag
                size="small"
                round
                :bordered="false"
                :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, item.status)"
              >
                {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, item.status) }}
              </n-tag>

              <n-tag
                v-if="item.serviceStage && item.serviceStage !== 'NONE'"
                size="small"
                round
                :type="getEnumTagType(SERVICE_STAGE_TAG_TYPES, item.serviceStage)"
              >
                {{ getEnumLabel(SERVICE_STAGE_LABELS, item.serviceStage) }}
              </n-tag>

              <span
                v-if="item.cancelRequestStatus === 'PENDING'"
                class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-xs font-semibold border"
                :class="
                  item.status === 'IN_SERVICE'
                    ? 'bg-[#FEF1EE] border-[#F5B7A8] text-[#C94B2F]'
                    : 'bg-[#FFFBEB] border-[#FDE68A] text-[#B45309]'
                "
              >
                <AlertTriangle class="w-3.5 h-3.5 shrink-0" />
                {{ item.status === 'IN_SERVICE' ? '初检中止待审' : '客户临期退单待审' }}
              </span>
              <span
                v-else-if="item.status === 'IN_SERVICE' && item.cancelRequestStatus === 'REJECTED'"
                class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-[#FFFBEB] border border-[#F59E0B] text-[#B45309] text-xs font-semibold"
              >
                <AlertTriangle class="w-3.5 h-3.5 shrink-0" />
                初检中止已驳回
              </span>
            </div>

            <button
              type="button"
              class="inline-flex items-center gap-1 text-xs font-medium text-[#6B7280] hover:text-brand transition-colors cursor-pointer bg-transparent border-0 p-0"
              @click="goAppointmentDetail(item.id)"
            >
              <span>订单详情</span>
              <ExternalLink class="w-3.5 h-3.5" />
            </button>
          </div>

          <!-- Card Body -->
          <div class="p-5 space-y-4">
            <div class="flex flex-col lg:flex-row lg:items-stretch justify-between gap-5">
              <!-- Left: Clickable Pet Info + Alert Badges + Owner + Items + Remark -->
              <div class="flex-1 min-w-0 space-y-3.5">
                <!-- Pet Identity Strip (Clickable to open Readonly Pet Health Summary Drawer) -->
                <div class="flex flex-wrap items-center gap-4">
                  <button
                    type="button"
                    :disabled="Boolean(item.petDeleted)"
                    :class="[
                      'group flex items-center gap-3 text-left bg-[#FAF9F6] border border-borderWarm rounded-2xl px-3.5 py-2.5 transition-all max-w-full',
                      item.petDeleted
                        ? 'opacity-80 cursor-default'
                        : 'hover:bg-brand-surface/50 hover:border-brand/40 cursor-pointer'
                    ]"
                    :title="item.petDeleted ? '该宠物档案已被宠物主删除' : '点击查看爱宠健康档案与历史记录'"
                    @click="!item.petDeleted && openPetHealthDrawer(item.petId)"
                  >
                    <n-avatar
                      round
                      :size="48"
                      :src="item.petAvatarUrl || undefined"
                      class="bg-brand-surface text-brand font-bold shrink-0 border border-borderWarm"
                    >
                      {{ (item.petName || '宠').slice(0, 1) }}
                    </n-avatar>
                    <div class="min-w-0">
                      <div class="flex flex-wrap items-center gap-1.5">
                        <span
                          :class="[
                            'text-base font-bold transition-colors',
                            item.petDeleted ? 'text-[#6B7280]' : 'text-[#1F2937] group-hover:text-brand'
                          ]"
                        >
                          {{ item.petName || '已删除宠物' }}
                        </span>
                        <n-tag v-if="item.petSpecies" size="tiny" round :bordered="false" type="info">
                          {{ getEnumLabel(PET_SPECIES_LABELS, item.petSpecies) }}
                        </n-tag>
                        <n-tag v-if="item.petDeleted" size="tiny" round :bordered="false">
                          档案已删除
                        </n-tag>
                        <span
                          v-else
                          class="inline-flex items-center gap-1 text-[11px] font-medium text-brand bg-white border border-brand/25 px-2 py-0.5 rounded-full"
                        >
                          <FileHeart class="w-3 h-3" />
                          健康档案
                        </span>
                      </div>
                      <div class="text-xs text-[#6B7280] mt-1 flex flex-wrap items-center gap-1.5">
                        <span v-if="item.petBreed" class="text-[#374151] font-medium">{{ item.petBreed }}</span>
                        <span v-if="item.petSizeLevel">
                          · {{ getEnumLabel(PET_SIZE_SHORT_LABELS, item.petSizeLevel) }}
                        </span>
                        <span v-if="item.petCoatType">
                          / {{ getEnumLabel(COAT_TYPE_LABELS, item.petCoatType) }}
                        </span>
                      </div>
                    </div>
                  </button>

                  <!-- Owner Contact Info -->
                  <div class="hidden sm:flex flex-col justify-center py-1 text-xs text-[#6B7280] space-y-1.5">
                    <div class="flex items-center gap-1.5">
                      <User class="w-3.5 h-3.5 text-[#9CA3AF]" />
                      <span class="font-medium text-[#374151]">{{ item.ownerNickname || '宠物主' }}</span>
                    </div>
                    <div v-if="item.ownerPhoneMasked" class="flex items-center gap-1.5 tabular-nums">
                      <Phone class="w-3.5 h-3.5 text-[#9CA3AF]" />
                      <span>{{ item.ownerPhoneMasked }}</span>
                    </div>
                  </div>
                </div>

                <!-- Mobile Owner Info -->
                <div class="flex sm:hidden flex-wrap items-center gap-3 text-xs text-[#6B7280]">
                  <span class="inline-flex items-center gap-1">
                    <User class="w-3.5 h-3.5 text-[#9CA3AF]" />
                    {{ item.ownerNickname || '宠物主' }}
                  </span>
                  <span v-if="item.ownerPhoneMasked" class="inline-flex items-center gap-1 tabular-nums">
                    <Phone class="w-3.5 h-3.5 text-[#9CA3AF]" />
                    {{ item.ownerPhoneMasked }}
                  </span>
                </div>

                <!-- Prominent Pet Alert Badges -->
                <div
                  v-if="item.alertTags && item.alertTags.length > 0"
                  class="rounded-xl px-3.5 py-2.5 border"
                  :class="
                    hasHighSeverityAlert(item)
                      ? 'bg-[#FEF5F2] border-[#F8C8BC]'
                      : 'bg-[#FFFDF5] border-[#FDE68A]'
                  "
                >
                  <div class="flex items-center gap-1.5 text-xs font-semibold mb-1.5" :class="hasHighSeverityAlert(item) ? 'text-[#C94B2F]' : 'text-[#B45309]'">
                    <ShieldAlert class="w-3.5 h-3.5 shrink-0" />
                    <span>重点洗护禁忌与注意事项（请务必留心）</span>
                  </div>
                  <PetAlertBadges :tags="item.alertTags" />
                </div>

                <!-- Service Items Chips -->
                <div class="flex flex-wrap items-center gap-1.5">
                  <span class="text-xs text-[#6B7280] mr-0.5">预约项目：</span>
                  <span
                    v-for="(svcName, idx) in item.itemNames"
                    :key="`${item.id}-svc-${idx}`"
                    class="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-brand-surface/70 text-[#134E4A] text-xs font-medium border border-brand/15"
                  >
                    <Sparkles class="w-3 h-3 text-brand shrink-0" />
                    {{ svcName }}
                  </span>
                  <span v-if="!item.itemNames || item.itemNames.length === 0" class="text-xs text-[#9CA3AF]">
                    暂无项目明细
                  </span>
                </div>

                <!-- Owner Remark -->
                <div
                  v-if="item.ownerRemark"
                  class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3.5 py-2 text-xs text-[#4B5563] leading-relaxed"
                >
                  <span class="font-semibold text-[#1F2937]">主人备注：</span>
                  {{ item.ownerRemark }}
                </div>

                <!-- Post-Checkup Abnormal Info Pill (when suitable=1 but hasAbnormality=1) -->
                <div
                  v-if="item.checkup && item.checkup.hasAbnormality === 1 && item.checkup.suitableForGrooming === 1"
                  class="rounded-xl bg-[#FFFBEB] border border-[#FDE68A] px-3.5 py-2 text-xs text-[#92400E] flex flex-wrap items-center gap-2"
                >
                  <AlertTriangle class="w-3.5 h-3.5 text-[#F59E0B] shrink-0" />
                  <span class="font-semibold">初检异常已同步归档：</span>
                  <span>{{ getAbnormalSummaryLabels(item).join('、') || '存在体况异常' }}</span>
                  <span v-if="item.checkup.findings" class="text-[#78350F]">
                    （{{ item.checkup.findings }}）
                  </span>
                </div>
              </div>

              <!-- Right: Contextual Primary & Secondary Actions -->
              <div class="lg:w-[236px] lg:pl-5 lg:border-l lg:border-borderWarm shrink-0 flex flex-col justify-center gap-2.5 lg:items-stretch">
                <!-- CONFIRMED -->
                <template v-if="item.status === 'CONFIRMED'">
                  <n-tooltip
                    v-if="item.cancelRequestStatus === 'PENDING'"
                    trigger="hover"
                    placement="top"
                  >
                    <template #trigger>
                      <span class="w-full lg:w-auto inline-flex">
                        <n-button
                          type="primary"
                          size="medium"
                          class="w-full lg:w-auto lg:min-w-[188px]"
                          disabled
                        >
                          <template #icon>
                            <KeyRound class="w-4 h-4" />
                          </template>
                          核销到店
                        </n-button>
                      </span>
                    </template>
                    <span>退单待审中，请联系管理员处理</span>
                  </n-tooltip>
                  <n-button
                    v-else
                    type="primary"
                    size="medium"
                    class="w-full lg:w-auto lg:min-w-[188px]"
                    :loading="actionLoadingId === item.id"
                    @click="openCheckInModal(item)"
                  >
                    <template #icon>
                      <KeyRound class="w-4 h-4" />
                    </template>
                    核销到店
                  </n-button>
                  <div
                    v-if="item.cancelRequestStatus === 'PENDING'"
                    class="w-full rounded-xl bg-[#FFFBEB] border border-[#FDE68A] px-3 py-2 text-[11px] text-[#B45309] leading-relaxed"
                  >
                    退单待审中，请联系管理员处理
                  </div>
                  <n-button
                    type="error"
                    secondary
                    size="small"
                    class="w-full lg:w-auto lg:min-w-[188px]"
                    :disabled="item.cancelRequestStatus === 'PENDING'"
                    :loading="actionLoadingId === item.id"
                    @click="confirmMarkNoShow(item)"
                  >
                    <template #icon>
                      <UserX class="w-3.5 h-3.5" />
                    </template>
                    标记爽约
                  </n-button>
                </template>

                <!-- IN_SERVICE + CHECKED_IN -->
                <template v-else-if="item.status === 'IN_SERVICE' && item.serviceStage === 'CHECKED_IN'">
                  <n-button
                    type="primary"
                    size="medium"
                    class="w-full lg:w-auto lg:min-w-[196px]"
                    :loading="actionLoadingId === item.id"
                    @click="handleStartCheckup(item)"
                  >
                    <template #icon>
                      <Stethoscope class="w-4 h-4" />
                    </template>
                    开始健康初检
                  </n-button>
                  <span class="text-[11px] text-[#6B7280] lg:text-right">
                    洗浴前必须完成禁忌核对与体况初检
                  </span>
                </template>

                <!-- IN_SERVICE + PRE_CHECK -->
                <template v-else-if="item.status === 'IN_SERVICE' && item.serviceStage === 'PRE_CHECK'">
                  <template v-if="!item.checkup">
                    <n-button
                      type="warning"
                      size="medium"
                      class="w-full lg:w-auto lg:min-w-[196px]"
                      @click="openContinueCheckup(item)"
                    >
                      <template #icon>
                        <ClipboardCheck class="w-4 h-4" />
                      </template>
                      继续填写初检单
                    </n-button>
                    <span class="text-[11px] text-[#B45309] lg:text-right">
                      尚未提交初检评估，提交后方可洗浴
                    </span>
                  </template>
                  <template v-else-if="item.checkup.suitableForGrooming === 0">
                    <div
                      v-if="item.cancelRequestStatus === 'REJECTED'"
                      class="w-full space-y-2.5"
                    >
                      <div
                        class="w-full rounded-xl bg-[#FFFBEB] border border-[#F59E0B] px-3.5 py-3 text-xs text-[#92400E] space-y-1"
                      >
                        <div class="font-bold flex items-start gap-1.5 text-[#B45309]">
                          <AlertTriangle class="w-4 h-4 shrink-0 mt-0.5 text-[#F59E0B]" />
                          <span>管理员已驳回初检中止申请，请重新核验爱宠状态并修订初检单</span>
                        </div>
                        <div v-if="item.checkup.findings" class="text-[#92400E]/90 leading-relaxed pl-5">
                          原初检说明：{{ item.checkup.findings }}
                        </div>
                      </div>
                      <n-button
                        type="warning"
                        size="medium"
                        class="w-full lg:w-auto lg:min-w-[196px]"
                        @click="openReviseCheckup(item)"
                      >
                        <template #icon>
                          <ClipboardCheck class="w-4 h-4" />
                        </template>
                        修订健康初检
                      </n-button>
                    </div>
                    <div
                      v-else-if="item.cancelRequestStatus === 'PENDING'"
                      class="w-full rounded-xl bg-[#FEF1EE] border border-[#F5B7A8] px-3.5 py-3 text-xs text-[#C94B2F] space-y-1"
                    >
                      <div class="font-bold flex items-center gap-1.5">
                        <AlertTriangle class="w-4 h-4 shrink-0" />
                        <span>已判定不适宜洗护，等待管理员审核退款</span>
                      </div>
                      <div v-if="item.checkup.findings" class="text-[#9F2E16]/90 leading-relaxed pl-5">
                        说明：{{ item.checkup.findings }}
                      </div>
                    </div>
                    <div
                      v-else
                      class="w-full rounded-xl bg-[#FEF1EE] border border-[#F5B7A8] px-3.5 py-3 text-xs text-[#C94B2F] space-y-1"
                    >
                      <div class="font-bold flex items-center gap-1.5">
                        <AlertTriangle class="w-4 h-4 shrink-0" />
                        <span>已判定不适宜洗护，等待后续处理</span>
                      </div>
                      <div v-if="item.checkup.findings" class="text-[#9F2E16]/90 leading-relaxed pl-5">
                        说明：{{ item.checkup.findings }}
                      </div>
                    </div>
                  </template>
                </template>

                <!-- IN_SERVICE + WASHING -->
                <template v-else-if="item.status === 'IN_SERVICE' && item.serviceStage === 'WASHING'">
                  <n-button
                    type="primary"
                    size="medium"
                    class="w-full lg:w-auto"
                    :loading="actionLoadingId === item.id"
                    @click="handleAdvanceToGrooming(item)"
                  >
                    <template #icon>
                      <Wind class="w-4 h-4" />
                    </template>
                    洗浴完成 · 进入吹干造型
                  </n-button>
                </template>

                <!-- IN_SERVICE + GROOMING -->
                <template v-else-if="item.status === 'IN_SERVICE' && item.serviceStage === 'GROOMING'">
                  <n-button
                    type="primary"
                    size="medium"
                    class="w-full lg:w-auto"
                    :loading="actionLoadingId === item.id"
                    @click="openCareAdviceModal(item)"
                  >
                    <template #icon>
                      <ArrowRight class="w-4 h-4" />
                    </template>
                    造型完成 · 填写建议并通知接回
                  </n-button>
                </template>

                <!-- IN_SERVICE + READY_PICKUP -->
                <template v-else-if="item.status === 'IN_SERVICE' && item.serviceStage === 'READY_PICKUP'">
                  <n-button
                    type="success"
                    size="medium"
                    class="w-full lg:w-auto lg:min-w-[196px]"
                    :loading="actionLoadingId === item.id"
                    @click="confirmFinishHandover(item)"
                  >
                    <template #icon>
                      <CheckCircle2 class="w-4 h-4" />
                    </template>
                    确认交接完成
                  </n-button>
                  <div
                    v-if="item.checkup?.careAdvice"
                    class="w-full rounded-xl bg-[#ECFDF5] border border-[#A7F3D0] px-3 py-2 text-xs text-[#065F46] leading-relaxed"
                  >
                    <span class="font-semibold">已发护理建议：</span>{{ item.checkup.careAdvice }}
                  </div>
                </template>

                <!-- COMPLETED -->
                <template v-else-if="item.status === 'COMPLETED'">
                  <div class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#ECFDF5] text-[#059669] border border-[#A7F3D0] text-xs font-semibold">
                    <CheckCircle2 class="w-4 h-4 shrink-0" />
                    <span>本次洗护服务已完成</span>
                  </div>
                  <div
                    v-if="item.checkup?.careAdvice"
                    class="w-full rounded-xl bg-[#FAF9F6] border border-borderWarm px-3 py-2 text-xs text-[#4B5563] leading-relaxed"
                  >
                    <span class="font-semibold text-[#1F2937]">护理建议：</span>
                    {{ item.checkup.careAdvice }}
                  </div>
                </template>
              </div>
            </div>

            <!-- Live 6-Stage Stepper for IN_SERVICE orders -->
            <div
              v-if="item.status === 'IN_SERVICE'"
              class="pt-4 border-t border-borderWarm"
            >
              <AppointmentStepper
                :status="item.status"
                :service-stage="item.serviceStage"
              />
            </div>
          </div>
        </article>
      </div>
    </section>

    <!-- 6-Digit Verify Code Check-In Modal -->
    <n-modal
      v-model:show="checkInModalOpen"
      preset="card"
      title="核销到店验证码"
      :style="{ width: '420px', maxWidth: '94vw' }"
      :mask-closable="!checkInSubmitting"
      :closable="!checkInSubmitting"
    >
      <div v-if="activeCheckInOrder" class="space-y-4">
        <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3.5 text-xs space-y-1">
          <div class="flex items-center justify-between gap-2">
            <span class="font-semibold text-sm text-[#1F2937]">
              {{ activeCheckInOrder.petName || '爱宠' }}
            </span>
            <span class="text-[#6B7280] tabular-nums">
              {{ formatTimeRange(activeCheckInOrder.startTime, activeCheckInOrder.endTime) }}
            </span>
          </div>
          <div class="text-[#6B7280] tabular-nums">
            订单号：{{ activeCheckInOrder.orderNo }} · 主人：{{ activeCheckInOrder.ownerNickname || '-' }}
          </div>
        </div>

        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-2">
            请输入宠物主出示的 6 位数字核销码
          </label>
          <n-input
            :value="verifyCodeInput"
            size="large"
            :maxlength="6"
            placeholder="例如 382910"
            class="tabular-nums tracking-[0.25em] text-center font-semibold"
            :disabled="checkInSubmitting"
            @update:value="handleVerifyCodeInput"
            @keyup.enter="submitCheckIn"
          />
          <p class="text-[11px] text-[#9CA3AF] mt-1.5 mb-0">
            核销成功后订单将进入「服务中 - 已到店」，接下来请尽快开展健康初检。
          </p>
        </div>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button :disabled="checkInSubmitting" @click="checkInModalOpen = false">
            取消
          </n-button>
          <n-button
            type="primary"
            :disabled="verifyCodeInput.length !== 6"
            :loading="checkInSubmitting"
            @click="submitCheckIn"
          >
            确认核销到店
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Care Advice Modal (GROOMING -> READY_PICKUP) -->
    <n-modal
      v-model:show="careAdviceModalOpen"
      preset="card"
      title="填写洗护后护理建议并通知接回"
      :style="{ width: '520px', maxWidth: '94vw' }"
      :mask-closable="!careAdviceSubmitting"
      :closable="!careAdviceSubmitting"
    >
      <div v-if="activeCareAdviceOrder" class="space-y-4">
        <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3.5 text-xs flex items-center justify-between gap-2">
          <div>
            <span class="font-semibold text-sm text-[#1F2937]">
              {{ activeCareAdviceOrder.petName || '爱宠' }}
            </span>
            <span class="text-[#6B7280] ml-2">
              主人：{{ activeCareAdviceOrder.ownerNickname || '-' }}
            </span>
          </div>
          <span class="text-[#6B7280] tabular-nums">{{ activeCareAdviceOrder.orderNo }}</span>
        </div>

        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-2">
            快捷护理建议标签（点击一键追加）
          </label>
          <div class="flex flex-wrap gap-1.5">
            <button
              v-for="(chip, idx) in CARE_ADVICE_CHIPS"
              :key="idx"
              type="button"
              class="px-2.5 py-1 rounded-lg bg-[#FAF9F6] hover:bg-brand-surface border border-borderWarm hover:border-brand/40 text-xs text-[#4B5563] hover:text-brand transition-colors cursor-pointer text-left"
              @click="appendCareAdviceChip(chip)"
            >
              + {{ chip }}
            </button>
          </div>
        </div>

        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-2">
            洗护后护理建议（将同步推送给宠物主并归档）
          </label>
          <n-input
            v-model:value="careAdviceInput"
            type="textarea"
            :rows="4"
            :maxlength="500"
            show-count
            :disabled="careAdviceSubmitting"
            placeholder="请输入针对本次洗护体况的居家护理建议、梳毛频率、复洗周期或健康观察要点..."
          />
        </div>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button :disabled="careAdviceSubmitting" @click="careAdviceModalOpen = false">
            取消
          </n-button>
          <n-button
            type="primary"
            :loading="careAdviceSubmitting"
            @click="submitReadyPickup"
          >
            确认并通知宠物主接回
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Health Pre-Checkup Drawer -->
    <CheckupDrawer
      v-model:show="checkupDrawerOpen"
      :appointment="activeCheckupOrder"
      :initial-checkup="activeCheckupInitial"
      @submitted="handleCheckupSubmitted"
    />

    <!-- Readonly Pet Health Summary Drawer -->
    <n-drawer v-model:show="petDrawerOpen" placement="right" :width="petDrawerWidth">
      <n-drawer-content closable :native-scrollbar="false">
        <template #header>
          <div class="flex items-center justify-between gap-2 w-full pr-2">
            <div class="flex items-center gap-2 min-w-0">
              <div class="w-8 h-8 rounded-lg bg-brand-surface text-brand flex items-center justify-center shrink-0">
                <FileHeart class="w-4 h-4" />
              </div>
              <div class="min-w-0">
                <div class="text-sm font-bold text-[#1F2937] truncate">
                  宠物健康摘要（只读速览）
                </div>
                <div class="text-[11px] text-[#6B7280]">
                  快速查阅禁忌标签与近期体检/初检时间轴
                </div>
              </div>
            </div>
            <n-button
              v-if="activePetId"
              size="tiny"
              secondary
              type="primary"
              @click="goFullPetProfile(activePetId)"
            >
              完整档案
            </n-button>
          </div>
        </template>

        <div v-if="petDrawerLoading" class="space-y-4">
          <n-skeleton height="96px" :sharp="false" class="rounded-2xl" />
          <n-skeleton height="64px" :sharp="false" class="rounded-2xl" />
          <n-skeleton v-for="i in 3" :key="i" height="88px" :sharp="false" class="rounded-xl" />
        </div>

        <div v-else-if="activePetDetail" class="space-y-5">
          <!-- Pet Basic Card -->
          <div class="rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4 space-y-3">
            <div class="flex items-center gap-3.5">
              <n-avatar
                round
                :size="54"
                :src="activePetDetail.avatarUrl || undefined"
                class="bg-brand-surface text-brand font-bold text-lg shrink-0 border border-borderWarm"
              >
                {{ activePetDetail.name.slice(0, 1) }}
              </n-avatar>
              <div class="min-w-0 flex-1">
                <div class="flex flex-wrap items-center gap-1.5">
                  <span class="text-base font-bold text-[#1F2937]">{{ activePetDetail.name }}</span>
                  <n-tag size="tiny" round :bordered="false" type="info">
                    {{ getEnumLabel(PET_SPECIES_LABELS, activePetDetail.species) }}
                  </n-tag>
                  <n-tag size="tiny" round :bordered="false" type="default">
                    {{ getEnumLabel(PET_GENDER_LABELS, activePetDetail.gender) }}
                  </n-tag>
                  <n-tag
                    size="tiny"
                    round
                    :bordered="false"
                    :type="activePetDetail.neutered === 1 ? 'success' : 'default'"
                  >
                    {{ activePetDetail.neutered === 1 ? '已绝育' : '未绝育' }}
                  </n-tag>
                </div>
                <div class="text-xs text-[#6B7280] mt-1">
                  {{ activePetDetail.breed }} ·
                  {{ getEnumLabel(PET_SIZE_LABELS, activePetDetail.sizeLevel) }} ·
                  {{ getEnumLabel(COAT_TYPE_LABELS, activePetDetail.coatType) }}
                </div>
              </div>
            </div>

            <div class="grid grid-cols-2 sm:grid-cols-3 gap-2 pt-2 border-t border-borderWarm text-xs">
              <div class="bg-white rounded-xl px-3 py-2 border border-borderWarm">
                <div class="text-[11px] text-[#9CA3AF]">当前体重</div>
                <div class="font-bold text-[#1F2937] mt-0.5 tabular-nums">
                  {{ activePetDetail.weightKg }} kg
                </div>
              </div>
              <div class="bg-white rounded-xl px-3 py-2 border border-borderWarm">
                <div class="text-[11px] text-[#9CA3AF]">出生日期</div>
                <div class="font-semibold text-[#1F2937] mt-0.5 tabular-nums">
                  {{ activePetDetail.birthday || '未填写' }}
                </div>
              </div>
              <div class="bg-white rounded-xl px-3 py-2 border border-borderWarm col-span-2 sm:col-span-1">
                <div class="text-[11px] text-[#9CA3AF]">最近初检</div>
                <div class="font-semibold text-[#1F2937] mt-0.5 tabular-nums truncate">
                  {{ activePetDetail.lastCheckupAt ? activePetDetail.lastCheckupAt.slice(0, 10) : '暂无记录' }}
                </div>
              </div>
            </div>

            <div
              v-if="activePetDetail.remark"
              class="text-xs text-[#4B5563] bg-white rounded-xl px-3 py-2 border border-borderWarm leading-relaxed"
            >
              <span class="font-semibold text-[#1F2937]">档案备注：</span>
              {{ activePetDetail.remark }}
            </div>
          </div>

          <!-- Alert Tags Section -->
          <div class="space-y-2">
            <div class="text-xs font-bold text-[#374151] flex items-center gap-1.5">
              <ShieldAlert class="w-4 h-4 text-[#E76F51]" />
              <span>健康禁忌标签（{{ activePetDetail.alertTags?.length ?? 0 }}）</span>
            </div>
            <div v-if="activePetDetail.alertTags && activePetDetail.alertTags.length > 0">
              <PetAlertBadges :tags="activePetDetail.alertTags" />
            </div>
            <div
              v-else
              class="rounded-xl bg-[#ECFDF5] border border-[#A7F3D0] px-3 py-2 text-xs text-[#065F46]"
            >
              该爱宠暂无已登记的特殊禁忌或过敏标签。
            </div>
          </div>

          <!-- Health Timeline (Top 10 Recent) -->
          <div class="space-y-3">
            <div class="flex items-center justify-between">
              <span class="text-xs font-bold text-[#374151]">近期健康与洗护初检时间轴（最近 10 条）</span>
              <span class="text-[11px] text-[#9CA3AF] tabular-nums">
                共 {{ activePetTimeline.length }} 条
              </span>
            </div>

            <n-empty
              v-if="activePetTimeline.length === 0"
              description="暂无历史健康或初检记录"
              class="py-8"
            />

            <div v-else class="space-y-2.5">
              <div
                v-for="record in activePetTimeline"
                :key="record.id"
                class="rounded-xl border p-3.5 text-xs space-y-1.5"
                :class="
                  record.isAbnormal === 1
                    ? 'bg-[#FFF8F6] border-[#F5B7A8]'
                    : 'bg-white border-borderWarm'
                "
              >
                <div class="flex flex-wrap items-center justify-between gap-2">
                  <div class="flex flex-wrap items-center gap-1.5">
                    <n-tag
                      size="tiny"
                      round
                      :bordered="false"
                      :type="getEnumTagType(HEALTH_RECORD_TYPE_TAG_TYPES, record.recordType)"
                    >
                      {{ getEnumLabel(HEALTH_RECORD_TYPE_LABELS, record.recordType) }}
                    </n-tag>
                    <n-tag v-if="record.isAbnormal === 1" size="tiny" round :bordered="false" type="error">
                      存在异常
                    </n-tag>
                    <span class="font-semibold text-[#1F2937]">{{ record.title }}</span>
                  </div>
                  <span class="text-[11px] text-[#9CA3AF] tabular-nums">{{ record.recordDate }}</span>
                </div>

                <div class="flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-[#6B7280]">
                  <span v-if="record.weightKg !== null && record.weightKg !== undefined" class="tabular-nums">
                    体重：{{ record.weightKg }} kg
                  </span>
                  <span v-if="record.institution">机构：{{ record.institution }}</span>
                  <span v-if="record.productOrDrug">药品/品牌：{{ record.productOrDrug }}</span>
                  <span v-if="record.nextDueDate" class="tabular-nums">
                    下次到期：{{ record.nextDueDate }}
                  </span>
                </div>

                <p v-if="record.details" class="text-[#4B5563] leading-relaxed m-0 break-words">
                  {{ record.details }}
                </p>

                <div
                  v-if="record.attachmentUrls && record.attachmentUrls.length > 0"
                  class="pt-1 flex flex-wrap gap-2"
                >
                  <n-image-group>
                    <n-image
                      v-for="(imgUrl, imgIdx) in record.attachmentUrls"
                      :key="`${record.id}-img-${imgIdx}`"
                      :src="imgUrl"
                      width="56"
                      height="56"
                      object-fit="cover"
                      class="rounded-lg border border-borderWarm overflow-hidden"
                    />
                  </n-image-group>
                </div>
              </div>
            </div>
          </div>
        </div>

        <n-empty v-else description="未能加载宠物健康档案" class="py-12" />
      </n-drawer-content>
    </n-drawer>
  </div>
</template>
