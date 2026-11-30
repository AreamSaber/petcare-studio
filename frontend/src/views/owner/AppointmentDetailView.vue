<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { useDialog, useMessage } from 'naive-ui'
import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  Calendar,
  CalendarClock,
  Cat,
  Check,
  CheckCircle2,
  Clock,
  Copy,
  CreditCard,
  Dog,
  HeartPulse,
  KeyRound,
  MessageSquareHeart,
  RefreshCw,
  RotateCcw,
  Scale,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  Star,
  Stethoscope,
  User,
  XCircle
} from 'lucide-vue-next'
import {
  cancelAppointmentApi,
  getAppointmentDetailApi,
  getAvailableSlotsApi,
  mockPayAppointmentApi,
  rescheduleAppointmentApi,
  submitCancelRequestApi,
  submitReviewApi
} from '@/api/appointment'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'
import { ApiError, ERROR_CODES } from '@/types/api'
import {
  APPOINTMENT_STATUS_LABELS,
  APPOINTMENT_STATUS_TAG_TYPES,
  CANCEL_REQUEST_STATUS_LABELS,
  CANCEL_REQUEST_STATUS_TAG_TYPES,
  CHECKUP_COAT_LABELS,
  CHECKUP_COAT_TAG_TYPES,
  CHECKUP_EAR_LABELS,
  CHECKUP_EAR_TAG_TYPES,
  CHECKUP_MOOD_LABELS,
  CHECKUP_MOOD_TAG_TYPES,
  CHECKUP_SKIN_LABELS,
  CHECKUP_SKIN_TAG_TYPES,
  COAT_TYPE_LABELS,
  FOLLOW_UP_STATUS_LABELS,
  FOLLOW_UP_STATUS_TAG_TYPES,
  PAY_STATUS_LABELS,
  PAY_STATUS_TAG_TYPES,
  PET_GENDER_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  SERVICE_STAGE_LABELS,
  SERVICE_STAGE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type {
  AppointmentDetail,
  AvailableSlotsData,
  GroomerSlots,
  TimeSlot
} from '@/types/models'
import AppointmentStepper from '@/components/AppointmentStepper.vue'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
import SlotPickerGrid from '@/components/SlotPickerGrid.vue'
import ImageUploader from '@/components/ImageUploader.vue'

interface DateChip {
  date: string
  dayLabel: string
  mmdd: string
}

const WEEKDAY_NAMES = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
const REVIEW_QUICK_TAGS = ['初检细致', '温柔耐心', '吹干蓬松', '环境整洁', '准时高效']

const route = useRoute()
const router = useRouter()
const message = useMessage()
const dialog = useDialog()
const authStore = useAuthStore()
const notificationStore = useNotificationStore()

const appointmentId = computed<number>(() => Number(route.params.id))
const isOwner = computed<boolean>(() => authStore.role === 'OWNER')

const loading = ref<boolean>(true)
const detail = ref<AppointmentDetail | null>(null)
const payLoading = ref<boolean>(false)
const cancelLoading = ref<boolean>(false)
const hasAutoOpenedReview = ref<boolean>(false)

// Live PENDING_PAY 1-second countdown
const remainingSeconds = ref<number>(0)
let countdownTimer: ReturnType<typeof setInterval> | null = null
let expiryRefreshTimer: ReturnType<typeof setTimeout> | null = null
let autoRefreshedOnExpiry = false

const formattedCountdown = computed<string>(() => {
  const secs = Math.max(0, remainingSeconds.value)
  const mins = Math.floor(secs / 60)
  const rem = secs % 60
  return `${String(mins).padStart(2, '0')}:${String(rem).padStart(2, '0')}`
})

function clearCountdown(): void {
  if (countdownTimer !== null) {
    clearInterval(countdownTimer)
    countdownTimer = null
  }
  if (expiryRefreshTimer !== null) {
    clearTimeout(expiryRefreshTimer)
    expiryRefreshTimer = null
  }
}

function syncCountdown(): void {
  clearCountdown()
  if (!detail.value || detail.value.status !== 'PENDING_PAY' || !detail.value.expireAt) {
    remainingSeconds.value = 0
    return
  }

  const expireAtStr = detail.value.expireAt
  const calc = (): number => Math.max(0, dayjs(expireAtStr).diff(dayjs(), 'second'))
  remainingSeconds.value = calc()

  if (remainingSeconds.value <= 0) {
    if (!autoRefreshedOnExpiry) {
      autoRefreshedOnExpiry = true
      if (expiryRefreshTimer !== null) {
        clearTimeout(expiryRefreshTimer)
      }
      expiryRefreshTimer = setTimeout(() => {
        expiryRefreshTimer = null
        fetchDetail(true)
      }, 1000)
    }
    return
  }

  countdownTimer = setInterval(() => {
    const next = calc()
    remainingSeconds.value = next
    if (next <= 0) {
      clearCountdown()
      if (!autoRefreshedOnExpiry) {
        autoRefreshedOnExpiry = true
        fetchDetail(true)
      }
    }
  }, 1000)
}

// 15-Day date strip [today, today + 14] for Reschedule Modal
const rescheduleDateChips = computed<DateChip[]>(() => {
  const today = dayjs().startOf('day')
  const list: DateChip[] = []
  for (let i = 0; i <= 14; i++) {
    const d = today.add(i, 'day')
    list.push({
      date: d.format('YYYY-MM-DD'),
      dayLabel: i === 0 ? '今天' : i === 1 ? '明天' : WEEKDAY_NAMES[d.day()],
      mmdd: d.format('MM-DD')
    })
  }
  return list
})

// Reschedule Modal state
const rescheduleModalOpen = ref<boolean>(false)
const rescheduleDate = ref<string>(dayjs().format('YYYY-MM-DD'))
const rescheduleGroomerId = ref<number | null>(null)
const rescheduleStartTime = ref<string | null>(null)
const rescheduleSlotsLoading = ref<boolean>(false)
const rescheduleSlotsData = ref<AvailableSlotsData | null>(null)
const rescheduleSubmitting = ref<boolean>(false)
let rescheduleSlotsSeq = 0

const selectedRescheduleGroomer = computed<GroomerSlots | null>(() => {
  const list = rescheduleSlotsData.value?.groomers ?? []
  if (list.length === 0 || rescheduleGroomerId.value === null) return null
  return list.find((g) => g.groomerId === rescheduleGroomerId.value) ?? null
})

const selectedRescheduleSlot = computed<TimeSlot | null>(() => {
  if (!selectedRescheduleGroomer.value || !rescheduleStartTime.value) return null
  return (
    selectedRescheduleGroomer.value.slots.find(
      (s) => s.startTime === rescheduleStartTime.value
    ) ?? null
  )
})

// Self Cancel & Manual Cancel Request Modal state
const cancelModalOpen = ref<boolean>(false)
const cancelModalMode = ref<'SELF' | 'MANUAL'>('SELF')
const cancelReasonInput = ref<string>('')
const cancelRequestSubmitting = ref<boolean>(false)

// Review Modal state
const reviewModalOpen = ref<boolean>(false)
const reviewSubmitting = ref<boolean>(false)
const reviewForm = reactive<{
  serviceRating: number
  groomerRating: number
  tags: string[]
  content: string
  imageUrls: string[]
}>({
  serviceRating: 5,
  groomerRating: 5,
  tags: [],
  content: '',
  imageUrls: []
})

const showProgressSection = computed<boolean>(() => {
  if (!detail.value) return false
  return (
    detail.value.status === 'IN_SERVICE' ||
    detail.value.status === 'COMPLETED' ||
    Boolean(detail.value.checkup) ||
    (detail.value.stageLogs && detail.value.stageLogs.length > 0)
  )
})

const canWriteReview = computed<boolean>(() => {
  return Boolean(
    detail.value &&
      detail.value.status === 'COMPLETED' &&
      !detail.value.reviewed &&
      isOwner.value
  )
})

function formatAmount(val: number | null | undefined): string {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return '0.00'
  return Number(val).toFixed(2)
}

async function copyText(text: string, label: string): Promise<void> {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
    } else {
      const textarea = document.createElement('textarea')
      textarea.value = text
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    message.success(`${label}已复制`)
  } catch {
    message.info(`${label}：${text}`)
  }
}

function handleBack(): void {
  if (isOwner.value) {
    router.push('/appointments')
  } else {
    router.back()
  }
}

async function fetchDetail(silentLoading = false): Promise<void> {
  if (!appointmentId.value || Number.isNaN(appointmentId.value)) return
  if (!silentLoading) {
    loading.value = true
  }
  try {
    const data = await getAppointmentDetailApi(appointmentId.value)
    detail.value = data
    syncCountdown()

    if (
      route.query.action === 'review' &&
      !hasAutoOpenedReview.value &&
      data.status === 'COMPLETED' &&
      !data.reviewed &&
      isOwner.value
    ) {
      hasAutoOpenedReview.value = true
      openReviewModal()
    }
  } catch {
    if (!silentLoading) {
      detail.value = null
    }
  } finally {
    loading.value = false
  }
}

// PENDING_PAY Actions
async function handleMockPay(): Promise<void> {
  if (!detail.value) return
  payLoading.value = true
  try {
    const updated = await mockPayAppointmentApi(detail.value.id)
    detail.value = updated
    syncCountdown()
    await notificationStore.refreshUnread()
    message.success(
      updated.verifyCode
        ? `模拟支付成功！到店核销码：${updated.verifyCode}`
        : '模拟支付成功，预约已确认！'
    )
  } catch {
    // Error toast handled by interceptor
    await fetchDetail(true)
  } finally {
    payLoading.value = false
  }
}

function handleCancelPendingOrder(): void {
  if (!detail.value) return
  const orderId = detail.value.id
  dialog.warning({
    title: '取消待支付订单',
    content: '确认取消当前未支付预约吗？取消后所占用的洗护时间槽将立即释放。',
    positiveText: '确认取消',
    negativeText: '再想想',
    positiveButtonProps: { type: 'error' },
    onPositiveClick: async () => {
      cancelLoading.value = true
      try {
        const updated = await cancelAppointmentApi(orderId, {
          reason: '宠物主主动取消未支付订单'
        })
        detail.value = updated
        syncCountdown()
        await notificationStore.refreshUnread()
        message.success('预约订单已取消')
      } catch {
        // Handled by interceptor
      } finally {
        cancelLoading.value = false
      }
    }
  })
}

// CONFIRMED Reschedule Modal Actions
async function fetchRescheduleSlots(): Promise<void> {
  if (!detail.value || !rescheduleDate.value) return
  const seq = ++rescheduleSlotsSeq
  rescheduleSlotsLoading.value = true
  try {
    const res = await getAvailableSlotsApi({
      date: rescheduleDate.value,
      petId: detail.value.petId,
      durationMinutes: detail.value.totalDurationMinutes,
      excludeAppointmentId: detail.value.id
    })
    if (seq !== rescheduleSlotsSeq) return
    rescheduleSlotsData.value = res
    const groomers = res.groomers ?? []
    if (groomers.length === 0) {
      rescheduleGroomerId.value = null
      rescheduleStartTime.value = null
      return
    }
    const preferred = rescheduleGroomerId.value ?? detail.value.groomerId
    const found = groomers.find((g) => g.groomerId === preferred)
    if (found) {
      rescheduleGroomerId.value = found.groomerId
    } else {
      const firstAvail = groomers.find((g) => g.slots.some((s) => s.available))
      rescheduleGroomerId.value = (firstAvail ?? groomers[0]).groomerId
    }

    const active = groomers.find((g) => g.groomerId === rescheduleGroomerId.value)
    if (rescheduleStartTime.value && active) {
      const valid = active.slots.some(
        (s) => s.startTime === rescheduleStartTime.value && s.available
      )
      if (!valid) {
        rescheduleStartTime.value = null
      }
    }
  } catch {
    if (seq !== rescheduleSlotsSeq) return
    rescheduleSlotsData.value = null
  } finally {
    if (seq === rescheduleSlotsSeq) {
      rescheduleSlotsLoading.value = false
    }
  }
}

function openRescheduleModal(): void {
  if (!detail.value) return
  const validDates = rescheduleDateChips.value.map((c) => c.date)
  rescheduleDate.value = validDates.includes(detail.value.appointmentDate)
    ? detail.value.appointmentDate
    : validDates[0]
  rescheduleGroomerId.value = detail.value.groomerId
  rescheduleStartTime.value = null
  rescheduleModalOpen.value = true
  fetchRescheduleSlots()
}

function selectRescheduleDate(date: string): void {
  if (rescheduleDate.value === date) return
  rescheduleDate.value = date
  rescheduleStartTime.value = null
  fetchRescheduleSlots()
}

function selectRescheduleGroomer(groomerId: number): void {
  if (rescheduleGroomerId.value === groomerId) return
  rescheduleGroomerId.value = groomerId
  rescheduleStartTime.value = null
}

async function handleConfirmReschedule(): Promise<void> {
  if (!detail.value || !selectedRescheduleGroomer.value || !rescheduleStartTime.value) {
    message.warning('请选择新的洗护师与可用开始时段')
    return
  }

  rescheduleSubmitting.value = true
  try {
    const updated = await rescheduleAppointmentApi(
      detail.value.id,
      {
        groomerId: selectedRescheduleGroomer.value.groomerId,
        appointmentDate: rescheduleDate.value,
        startTime: rescheduleStartTime.value
      },
      { silentError: true }
    )
    detail.value = updated
    rescheduleModalOpen.value = false
    await notificationStore.refreshUnread()
    message.success(`改期成功！新预约时间：${updated.appointmentDate} ${updated.startTime}–${updated.endTime}`)
  } catch (err) {
    if (err instanceof ApiError && err.code === ERROR_CODES.APPT_SLOT_CONFLICT) {
      rescheduleStartTime.value = null
      message.warning('该时段刚被其他用户抢占，已为您刷新最新可用时段')
      await fetchRescheduleSlots()
    } else if (err instanceof ApiError) {
      message.error(err.message)
    } else {
      message.error('改期失败，请稍后重试')
    }
  } finally {
    rescheduleSubmitting.value = false
  }
}

// Self Cancel & Manual Cancel Request Modal Actions
function openCancelModal(mode: 'SELF' | 'MANUAL'): void {
  cancelModalMode.value = mode
  cancelReasonInput.value = ''
  cancelModalOpen.value = true
}

async function handleSubmitCancelModal(): Promise<void> {
  if (!detail.value) return
  const reason = cancelReasonInput.value.trim()
  if (cancelModalMode.value === 'MANUAL' && !reason) {
    message.warning('请简要填写临期退单原因以便门店快速审核')
    return
  }

  cancelRequestSubmitting.value = true
  try {
    if (cancelModalMode.value === 'SELF') {
      const updated = await cancelAppointmentApi(detail.value.id, {
        reason: reason || '宠物主自助取消预约'
      })
      detail.value = updated
      message.success('预约已取消，已为您模拟全额原路退款')
    } else {
      const updated = await submitCancelRequestApi(detail.value.id, { reason })
      detail.value = updated
      message.success('人工退单申请已提交，请等待门店管理员审核处理')
    }
    cancelModalOpen.value = false
    await notificationStore.refreshUnread()
  } catch {
    // Handled by interceptor
  } finally {
    cancelRequestSubmitting.value = false
  }
}

// Review Modal Actions
function openReviewModal(): void {
  reviewForm.serviceRating = 5
  reviewForm.groomerRating = 5
  reviewForm.tags = []
  reviewForm.content = ''
  reviewForm.imageUrls = []
  reviewModalOpen.value = true
}

function toggleReviewTag(tag: string): void {
  if (reviewForm.tags.includes(tag)) {
    reviewForm.tags = reviewForm.tags.filter((t) => t !== tag)
  } else {
    reviewForm.tags = [...reviewForm.tags, tag]
  }
}

async function handleSubmitReview(): Promise<void> {
  if (!detail.value) return
  if (reviewForm.serviceRating < 1 || reviewForm.groomerRating < 1) {
    message.warning('请为整体服务与洗护师专业度打分（1 ~ 5 星）')
    return
  }

  reviewSubmitting.value = true
  try {
    await submitReviewApi(detail.value.id, {
      serviceRating: reviewForm.serviceRating,
      groomerRating: reviewForm.groomerRating,
      tags: reviewForm.tags,
      content: reviewForm.content.trim() || null,
      imageUrls: reviewForm.imageUrls
    })
    reviewModalOpen.value = false
    message.success('感谢您的真实评价！您的反馈已同步至门店评价广场')
    await fetchDetail(true)
  } catch {
    // Handled by interceptor
  } finally {
    reviewSubmitting.value = false
  }
}

watch(
  () => route.params.id,
  () => {
    clearCountdown()
    autoRefreshedOnExpiry = false
    hasAutoOpenedReview.value = false
    fetchDetail()
  }
)

onMounted(() => {
  fetchDetail()
})

onBeforeUnmount(() => {
  clearCountdown()
})
</script>

<template>
  <div class="space-y-6">
    <!-- Top Bar -->
    <div class="flex flex-wrap items-center justify-between gap-3">
      <button
        type="button"
        class="inline-flex items-center gap-1.5 text-sm font-medium text-[#4B5563] hover:text-brand transition-colors bg-transparent border-0 p-0 cursor-pointer"
        @click="handleBack"
      >
        <ArrowLeft class="w-4 h-4" />
        <span>{{ isOwner ? '返回我的预约订单' : '返回上一页' }}</span>
      </button>

      <n-button size="small" secondary :loading="loading" @click="fetchDetail(true)">
        <template #icon>
          <RefreshCw class="w-3.5 h-3.5" />
        </template>
        刷新最新状态
      </n-button>
    </div>

    <!-- Loading Skeleton -->
    <div v-if="loading" class="space-y-4">
      <n-skeleton height="120px" :sharp="false" class="rounded-2xl" />
      <div class="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <div class="lg:col-span-8 space-y-4">
          <n-skeleton height="200px" :sharp="false" class="rounded-2xl" />
          <n-skeleton height="180px" :sharp="false" class="rounded-2xl" />
        </div>
        <div class="lg:col-span-4">
          <n-skeleton height="280px" :sharp="false" class="rounded-2xl" />
        </div>
      </div>
    </div>

    <!-- Not Found -->
    <div v-else-if="!detail" class="bg-white rounded-2xl border border-borderWarm p-12 text-center">
      <n-empty description="未找到该预约订单或无权查看">
        <template #extra>
          <n-button type="primary" @click="handleBack">返回</n-button>
        </template>
      </n-empty>
    </div>

    <template v-else>
      <!-- Order Identity Header -->
      <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
        <div class="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div class="space-y-1.5">
            <div class="flex flex-wrap items-center gap-2">
              <n-tag
                size="medium"
                round
                :bordered="false"
                :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, detail.status)"
              >
                {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, detail.status) }}
              </n-tag>

              <n-tag
                v-if="detail.status === 'IN_SERVICE' && detail.serviceStage !== 'NONE'"
                size="medium"
                round
                :bordered="false"
                :type="getEnumTagType(SERVICE_STAGE_TAG_TYPES, detail.serviceStage)"
              >
                当前阶段：{{ getEnumLabel(SERVICE_STAGE_LABELS, detail.serviceStage) }}
              </n-tag>

              <n-tag
                size="medium"
                round
                :bordered="false"
                :type="getEnumTagType(PAY_STATUS_TAG_TYPES, detail.payStatus)"
              >
                {{ getEnumLabel(PAY_STATUS_LABELS, detail.payStatus) }}
              </n-tag>

              <n-tag
                v-if="detail.cancelRequestStatus === 'PENDING' || detail.cancelRequestStatus === 'REJECTED'"
                size="medium"
                round
                :bordered="false"
                :type="getEnumTagType(CANCEL_REQUEST_STATUS_TAG_TYPES, detail.cancelRequestStatus)"
              >
                {{
                  detail.status === 'IN_SERVICE'
                    ? detail.cancelRequestStatus === 'PENDING'
                      ? '初检中止待审'
                      : '初检中止已驳回'
                    : getEnumLabel(CANCEL_REQUEST_STATUS_LABELS, detail.cancelRequestStatus)
                }}
              </n-tag>
            </div>

            <div class="flex flex-wrap items-center gap-2 text-sm text-[#4B5563]">
              <span class="font-semibold text-[#1F2937] tabular-nums">
                订单号：{{ detail.orderNo }}
              </span>
              <button
                type="button"
                class="inline-flex items-center gap-1 text-xs text-brand hover:underline bg-transparent border-0 p-0 cursor-pointer"
                @click="copyText(detail.orderNo, '订单号')"
              >
                <Copy class="w-3 h-3" />
                复制
              </button>
              <span class="text-[#D1D5DB]">|</span>
              <span class="text-xs text-[#9CA3AF] tabular-nums">
                下单时间：{{ detail.createdAt }}
              </span>
            </div>
          </div>

          <div class="text-left sm:text-right">
            <div class="text-xs text-[#9CA3AF]">预约金额</div>
            <div class="text-2xl font-bold text-brand tabular-nums">
              <span class="text-sm font-semibold mr-0.5">¥</span>{{ formatAmount(detail.totalAmount) }}
            </div>
          </div>
        </div>
      </section>

      <!-- 1. PENDING_PAY Live Countdown & Mock Pay Banner -->
      <section
        v-if="detail.status === 'PENDING_PAY'"
        class="rounded-2xl border border-[#FDE68A] bg-gradient-to-r from-[#FFFBEB] via-[#FEF4EC]/70 to-white p-5 sm:p-6 shadow-soft"
      >
        <div class="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div class="flex items-start gap-3.5">
            <div class="w-11 h-11 rounded-2xl bg-[#F59E0B] text-white flex items-center justify-center shrink-0">
              <Clock class="w-5 h-5" />
            </div>
            <div>
              <div class="flex flex-wrap items-center gap-2">
                <h2 class="text-base sm:text-lg font-bold text-[#1F2937] m-0">
                  等待完成模拟支付
                </h2>
                <span
                  v-if="remainingSeconds > 0"
                  class="px-2.5 py-0.5 rounded-full text-sm font-bold bg-[#FEF1EE] text-[#C94B2F] border border-[#F8C8BC] tabular-nums"
                >
                  剩余 {{ formattedCountdown }}
                </span>
                <span
                  v-else
                  class="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-[#F3F4F6] text-[#6B7280]"
                >
                  支付倒计时已结束
                </span>
              </div>
              <p class="text-xs sm:text-sm text-[#4B5563] mt-1 mb-0">
                <template v-if="remainingSeconds > 0">
                  已为您锁定「{{ detail.appointmentDate }} {{ detail.startTime }}–{{ detail.endTime }}」洗护时段，请在倒计时结束前点击模拟支付以生成 6 位到店核销码。
                </template>
                <template v-else>
                  该订单已超过 15 分钟未支付窗口，系统将自动取消并释放时段，可点击右上角刷新确认最新状态。
                </template>
              </p>
            </div>
          </div>

          <div v-if="isOwner" class="flex flex-wrap items-center gap-2.5 shrink-0">
            <n-button
              type="primary"
              size="large"
              :disabled="remainingSeconds <= 0"
              :loading="payLoading"
              @click="handleMockPay"
            >
              <template #icon>
                <CreditCard class="w-4 h-4" />
              </template>
              模拟立即支付 ¥{{ formatAmount(detail.totalAmount) }}
            </n-button>
            <n-button
              size="large"
              secondary
              :loading="cancelLoading"
              @click="handleCancelPendingOrder"
            >
              取消订单
            </n-button>
          </div>
        </div>
      </section>

      <!-- 2. CONFIRMED Verify Code & Self Reschedule / Cancel Card (Owner Only) -->
      <section
        v-if="isOwner && detail.status === 'CONFIRMED'"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden"
      >
        <div class="p-5 sm:p-6 bg-gradient-to-r from-brand-surface/75 via-brand-surface/25 to-white flex flex-col lg:flex-row lg:items-center justify-between gap-5">
          <!-- Verify Code Box (strictly Owner + CONFIRMED + verifyCode) -->
          <div
            v-if="isOwner && detail.status === 'CONFIRMED' && detail.verifyCode"
            class="flex flex-col sm:flex-row sm:items-center gap-4"
          >
            <div class="w-12 h-12 rounded-2xl bg-brand text-white flex items-center justify-center shrink-0 shadow-sm">
              <KeyRound class="w-6 h-6" />
            </div>
            <div>
              <div class="text-xs font-semibold text-brand">预约已确认 · 到店出示核销码</div>
              <div class="mt-1 flex flex-wrap items-center gap-3">
                <span
                  class="text-3xl font-extrabold text-[#1F2937] tabular-nums tracking-[0.22em] bg-white px-4 py-1.5 rounded-xl border border-brand/30 shadow-sm"
                >
                  {{ detail.verifyCode }}
                </span>
                <n-button
                  size="small"
                  secondary
                  type="primary"
                  @click="copyText(detail.verifyCode, '到店核销码')"
                >
                  <template #icon>
                    <Copy class="w-3.5 h-3.5" />
                  </template>
                  复制核销码
                </n-button>
              </div>
              <p class="text-xs text-[#6B7280] mt-2 mb-0 tabular-nums">
                请于 <strong>{{ detail.appointmentDate }} {{ detail.startTime }}</strong> 前携爱宠到店出示此 6 位核销码完成签到。
              </p>
            </div>
          </div>

          <!-- Owner Self-Service Controls -->
          <div class="flex flex-col items-start lg:items-end gap-2.5 shrink-0">
            <div class="flex flex-wrap items-center gap-2.5">
              <!-- Self Reschedule -->
              <n-button
                secondary
                type="primary"
                :disabled="!detail.canSelfReschedule"
                @click="openRescheduleModal"
              >
                <template #icon>
                  <RotateCcw class="w-4 h-4" />
                </template>
                自助改期（已用 {{ detail.rescheduleCount }}/2 次）
              </n-button>

              <!-- Self Cancel (auto refund) -->
              <n-button
                v-if="detail.canSelfCancel"
                secondary
                type="error"
                @click="openCancelModal('SELF')"
              >
                <template #icon>
                  <XCircle class="w-4 h-4" />
                </template>
                自助取消（自动退款）
              </n-button>

              <!-- Manual Cancel Request when < 2h and NONE -->
              <n-button
                v-else-if="detail.cancelRequestStatus === 'NONE'"
                type="warning"
                @click="openCancelModal('MANUAL')"
              >
                申请门店人工退单
              </n-button>
            </div>

            <div
              v-if="!detail.canSelfCancel"
              class="inline-flex items-center gap-1.5 text-xs text-[#B45309] bg-[#FFFBEB] border border-[#FDE68A] px-3 py-1.5 rounded-xl"
            >
              <AlertCircle class="w-3.5 h-3.5 shrink-0" />
              <span>距预约开始不足 2 小时，暂不支持自助取消或改期，请申请门店人工处理</span>
            </div>
          </div>
        </div>
      </section>

      <!-- 2.5 Standalone Cancel / Pre-Check Abort Approval Status Banner (Visible across CONFIRMED / IN_SERVICE / CANCELLED) -->
      <section
        v-if="detail.cancelRequestStatus && detail.cancelRequestStatus !== 'NONE'"
        class="rounded-2xl border px-5 py-4 shadow-soft flex flex-wrap items-center justify-between gap-2.5 text-xs sm:text-sm"
        :class="
          detail.cancelRequestStatus === 'PENDING'
            ? 'bg-[#FFFBEB] border-[#FDE68A] text-[#92400E]'
            : detail.cancelRequestStatus === 'REJECTED'
              ? 'bg-[#FEF1EE] border-[#F8C8BC] text-[#9A3412]'
              : 'bg-brand-surface/50 border-brand/25 text-brand'
        "
      >
        <div class="flex flex-wrap items-center gap-2">
          <n-tag
            size="small"
            round
            :bordered="false"
            :type="getEnumTagType(CANCEL_REQUEST_STATUS_TAG_TYPES, detail.cancelRequestStatus)"
          >
            {{
              detail.status === 'IN_SERVICE'
                ? detail.cancelRequestStatus === 'PENDING'
                  ? '初检中止待审'
                  : detail.cancelRequestStatus === 'REJECTED'
                    ? '初检中止已驳回'
                    : '初检中止已通过'
                : getEnumLabel(CANCEL_REQUEST_STATUS_LABELS, detail.cancelRequestStatus)
            }}
          </n-tag>
          <span class="font-medium">
            <template v-if="detail.cancelRequestStatus === 'PENDING'">
              <template v-if="detail.status === 'IN_SERVICE'">
                洗护师健康初检评估暂不适宜洗护，已提交中止服务与退款申请，正在等待门店管理员审批。
              </template>
              <template v-else>
                临期人工退单申请正在等待门店管理员审批，请保持关注站内消息。
              </template>
            </template>
            <template v-else-if="detail.cancelRequestStatus === 'REJECTED'">
              <template v-if="detail.status === 'IN_SERVICE'">
                门店管理员已驳回初检中止申请，洗护师将重新核验爱宠状态并修订初检单。
              </template>
              <template v-else>
                门店已驳回退单申请，当前预约订单继续有效。
              </template>
            </template>
            <template v-else>
              退单/中止申请已审批通过，订单已取消并完成全额退款处理。
            </template>
          </span>
        </div>
        <span v-if="detail.cancelReason" class="text-xs opacity-90">
          说明：{{ detail.cancelReason }}
        </span>
      </section>

      <!-- Main 12-Col Detail Body -->
      <div class="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <!-- Left 8 Cols: Progress Stepper, Checkup Report, Service Items & Review -->
        <div class="lg:col-span-8 min-w-0 space-y-6">
          <!-- 3. IN_SERVICE / COMPLETED Stepper & Stage Logs -->
          <section
            v-if="showProgressSection"
            class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6"
          >
            <div class="flex items-center justify-between gap-2 mb-5">
              <div class="flex items-center gap-2">
                <CalendarClock class="w-4 h-4 text-brand" />
                <h2 class="text-base font-bold text-[#1F2937] m-0">洗护作业实时进度</h2>
              </div>
              <span
                v-if="detail.completedAt"
                class="text-xs text-[#6B7280] tabular-nums"
              >
                完成于 {{ detail.completedAt }}
              </span>
            </div>

            <AppointmentStepper
              :status="detail.status"
              :service-stage="detail.serviceStage"
              :stage-logs="detail.stageLogs"
            />
          </section>

          <!-- 4. Grooming Health Checkup Summary Card -->
          <section
            v-if="detail.checkup"
            class="bg-white rounded-2xl border shadow-soft overflow-hidden"
            :class="detail.checkup.hasAbnormality ? 'border-[#F8C8BC]' : 'border-borderWarm'"
          >
            <div
              class="px-5 py-4 border-b flex flex-wrap items-center justify-between gap-2"
              :class="
                detail.checkup.hasAbnormality
                  ? 'bg-[#FEF1EE]/65 border-[#F8C8BC]'
                  : 'bg-brand-surface/45 border-borderWarm'
              "
            >
              <div class="flex items-center gap-2">
                <Stethoscope
                  class="w-4 h-4"
                  :class="detail.checkup.hasAbnormality ? 'text-[#E76F51]' : 'text-brand'"
                />
                <h2 class="text-base font-bold text-[#1F2937] m-0">门店洗护前健康初检报告</h2>
              </div>

              <div class="flex flex-wrap items-center gap-1.5">
                <n-tag
                  size="small"
                  round
                  :bordered="false"
                  :type="detail.checkup.hasAbnormality ? 'error' : 'success'"
                >
                  {{ detail.checkup.hasAbnormality ? '初检发现异常项' : '初检体征正常' }}
                </n-tag>

                <n-tag
                  size="small"
                  round
                  :bordered="false"
                  :type="detail.checkup.suitableForGrooming ? 'success' : 'error'"
                >
                  {{ detail.checkup.suitableForGrooming ? '判定适宜洗护' : '不适宜洗护（建议就医）' }}
                </n-tag>

                <n-tag
                  v-if="detail.checkup.followUpStatus !== 'NONE'"
                  size="small"
                  round
                  :bordered="false"
                  :type="getEnumTagType(FOLLOW_UP_STATUS_TAG_TYPES, detail.checkup.followUpStatus)"
                >
                  {{ getEnumLabel(FOLLOW_UP_STATUS_LABELS, detail.checkup.followUpStatus) }}
                </n-tag>
              </div>
            </div>

            <div class="p-5 sm:p-6 space-y-4">
              <!-- 4-Dimension Evaluation Grid -->
              <div class="grid grid-cols-2 sm:grid-cols-4 gap-3">
                <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3 text-center">
                  <div class="text-[11px] text-[#9CA3AF] mb-1.5">皮肤状况</div>
                  <n-tag
                    size="small"
                    round
                    :bordered="false"
                    :type="getEnumTagType(CHECKUP_SKIN_TAG_TYPES, detail.checkup.skinStatus)"
                  >
                    {{ getEnumLabel(CHECKUP_SKIN_LABELS, detail.checkup.skinStatus) }}
                  </n-tag>
                </div>

                <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3 text-center">
                  <div class="text-[11px] text-[#9CA3AF] mb-1.5">耳道状况</div>
                  <n-tag
                    size="small"
                    round
                    :bordered="false"
                    :type="getEnumTagType(CHECKUP_EAR_TAG_TYPES, detail.checkup.earStatus)"
                  >
                    {{ getEnumLabel(CHECKUP_EAR_LABELS, detail.checkup.earStatus) }}
                  </n-tag>
                </div>

                <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3 text-center">
                  <div class="text-[11px] text-[#9CA3AF] mb-1.5">毛发状态</div>
                  <n-tag
                    size="small"
                    round
                    :bordered="false"
                    :type="getEnumTagType(CHECKUP_COAT_TAG_TYPES, detail.checkup.coatStatus)"
                  >
                    {{ getEnumLabel(CHECKUP_COAT_LABELS, detail.checkup.coatStatus) }}
                  </n-tag>
                </div>

                <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm p-3 text-center">
                  <div class="text-[11px] text-[#9CA3AF] mb-1.5">精神与应激</div>
                  <n-tag
                    size="small"
                    round
                    :bordered="false"
                    :type="getEnumTagType(CHECKUP_MOOD_TAG_TYPES, detail.checkup.moodStatus)"
                  >
                    {{ getEnumLabel(CHECKUP_MOOD_LABELS, detail.checkup.moodStatus) }}
                  </n-tag>
                </div>
              </div>

              <!-- Weight & Alert Confirmed Strip -->
              <div class="flex flex-wrap items-center gap-x-5 gap-y-2 text-xs text-[#4B5563]">
                <span
                  v-if="detail.checkup.weightKg !== null && detail.checkup.weightKg !== undefined"
                  class="inline-flex items-center gap-1.5 tabular-nums"
                >
                  <Scale class="w-3.5 h-3.5 text-brand" />
                  当次门店称重：<strong class="text-[#1F2937]"
                    >{{ Number(detail.checkup.weightKg).toFixed(2) }} kg</strong
                  >
                  <span class="text-[#9CA3AF]">（已同步至宠物成长体重曲线）</span>
                </span>
                <span class="inline-flex items-center gap-1.5">
                  <ShieldCheck class="w-3.5 h-3.5 text-brand" />
                  禁忌核对：{{ detail.checkup.alertConfirmed ? '洗护师已逐项确认' : '未确认' }}
                </span>
                <span class="text-[#9CA3AF] tabular-nums">
                  初检时间：{{ detail.checkup.createdAt }}
                </span>
              </div>

              <!-- Findings -->
              <div
                v-if="detail.checkup.findings"
                class="rounded-xl border p-3.5 text-xs sm:text-sm leading-relaxed"
                :class="
                  detail.checkup.hasAbnormality
                    ? 'bg-[#FEF1EE]/50 border-[#F8C8BC] text-[#7C2D12]'
                    : 'bg-[#FAF9F6] border-borderWarm text-[#374151]'
                "
              >
                <div class="font-semibold mb-1 flex items-center gap-1.5">
                  <AlertTriangle v-if="detail.checkup.hasAbnormality" class="w-3.5 h-3.5 text-[#E76F51]" />
                  <span>初检异常与体征发现</span>
                </div>
                <p class="m-0 whitespace-pre-line">{{ detail.checkup.findings }}</p>
              </div>

              <!-- Post-Grooming Care Advice Callout -->
              <div
                v-if="detail.checkup.careAdvice"
                class="rounded-2xl bg-gradient-to-r from-brand-surface/70 to-[#FEF4EC]/50 border border-brand/25 p-4"
              >
                <div class="flex items-center gap-1.5 text-sm font-bold text-brand mb-1.5">
                  <Sparkles class="w-4 h-4" />
                  <span>洗护师居家护理建议</span>
                </div>
                <p class="text-xs sm:text-sm text-[#374151] leading-relaxed m-0 whitespace-pre-line">
                  {{ detail.checkup.careAdvice }}
                </p>
              </div>

              <!-- Store Follow-up Note -->
              <div
                v-if="detail.checkup.followUpStatus === 'FOLLOWED' && detail.checkup.followUpNote"
                class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3.5 py-2.5 text-xs text-[#4B5563]"
              >
                <span class="font-semibold text-[#1F2937]">门店健康回访跟进记录：</span>
                <span>{{ detail.checkup.followUpNote }}</span>
                <span v-if="detail.checkup.followedAt" class="text-[#9CA3AF] ml-2 tabular-nums">
                  ({{ detail.checkup.followedAt }})
                </span>
              </div>

              <!-- Checkup Photos Gallery -->
              <div v-if="detail.checkup.photoUrls && detail.checkup.photoUrls.length > 0">
                <div class="text-xs font-semibold text-[#4B5563] mb-2">
                  初检实拍留证照片（{{ detail.checkup.photoUrls.length }} 张，点击查看大图）
                </div>
                <n-image-group>
                  <div class="flex flex-wrap gap-2.5">
                    <n-image
                      v-for="(url, idx) in detail.checkup.photoUrls"
                      :key="`chk-${idx}`"
                      :src="url"
                      width="92"
                      height="92"
                      object-fit="cover"
                      class="rounded-xl overflow-hidden border border-borderWarm cursor-pointer"
                    />
                  </div>
                </n-image-group>
              </div>
            </div>
          </section>

          <!-- 5. Service Items Snapshot & Payment Summary -->
          <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 space-y-4">
            <h2 class="text-base font-bold text-[#1F2937] m-0">服务项目与结算明细</h2>

            <!-- Appointment Schedule & Groomer Info -->
            <div class="grid grid-cols-1 sm:grid-cols-2 gap-3.5 rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4">
              <div class="flex items-center gap-3">
                <div class="w-10 h-10 rounded-xl bg-brand-surface text-brand flex items-center justify-center shrink-0">
                  <Calendar class="w-5 h-5" />
                </div>
                <div>
                  <div class="text-[11px] text-[#9CA3AF]">预约服务时段</div>
                  <div class="text-sm font-bold text-[#1F2937] tabular-nums">
                    {{ detail.appointmentDate }} {{ detail.startTime }}–{{ detail.endTime }}
                  </div>
                  <div class="text-[11px] text-[#6B7280] tabular-nums">
                    预计总耗时 {{ detail.totalDurationMinutes }} 分钟
                  </div>
                </div>
              </div>

              <div class="flex items-center gap-3">
                <n-avatar
                  round
                  :size="40"
                  :src="detail.groomerInfo?.avatarUrl || undefined"
                  class="bg-apricot-surface text-[#C26525] font-bold shrink-0"
                >
                  {{ detail.groomerInfo?.nickname?.slice(0, 1) || '师' }}
                </n-avatar>
                <div class="min-w-0">
                  <div class="text-[11px] text-[#9CA3AF]">指派洗护师</div>
                  <div class="text-sm font-bold text-[#1F2937] truncate">
                    {{ detail.groomerInfo?.nickname || `洗护师 #${detail.groomerId}` }}
                    <span v-if="detail.groomerInfo?.title" class="text-xs font-normal text-[#6B7280] ml-1">
                      {{ detail.groomerInfo.title }}
                    </span>
                  </div>
                  <div v-if="detail.groomerInfo" class="text-[11px] text-[#6B7280] inline-flex items-center gap-2 tabular-nums">
                    <span>工号 {{ detail.groomerInfo.employeeNo }}</span>
                    <span class="inline-flex items-center gap-0.5 text-[#D97706]">
                      <Star class="w-3 h-3 fill-[#F4A261] text-[#F4A261]" />
                      {{ Number(detail.groomerInfo.avgRating || 5).toFixed(1) }}
                    </span>
                  </div>
                </div>
              </div>
            </div>

            <!-- Itemized Snapshot List -->
            <div class="divide-y divide-borderWarm border border-borderWarm rounded-2xl overflow-hidden">
              <div
                v-for="item in detail.items"
                :key="item.id"
                class="px-4 py-3 flex items-center justify-between gap-3 bg-white"
              >
                <div class="min-w-0">
                  <div class="flex items-center gap-2">
                    <n-tag
                      size="tiny"
                      round
                      :bordered="false"
                      :type="item.itemType === 'PACKAGE' ? 'success' : 'warning'"
                    >
                      {{ getEnumLabel(SERVICE_ITEM_TYPE_LABELS, item.itemType) }}
                    </n-tag>
                    <span class="text-sm font-semibold text-[#1F2937] truncate">
                      {{ item.serviceName }}
                    </span>
                  </div>
                  <div class="text-xs text-[#9CA3AF] mt-0.5 tabular-nums">
                    标准耗时 {{ item.durationMinutes }} 分钟
                  </div>
                </div>
                <span class="text-sm font-bold text-[#1F2937] shrink-0 tabular-nums">
                  ¥{{ formatAmount(item.unitPrice) }}
                </span>
              </div>
            </div>

            <!-- Owner Remark & Payment Meta -->
            <div class="space-y-2 text-xs sm:text-sm text-[#4B5563] pt-1">
              <div
                v-if="detail.ownerRemark"
                class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3.5 py-2.5"
              >
                <span class="font-semibold text-[#374151]">主人预约备注：</span>
                <span>{{ detail.ownerRemark }}</span>
              </div>

              <div class="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-borderWarm">
                <div class="space-y-1 text-xs text-[#6B7280] tabular-nums">
                  <div v-if="detail.payTime">支付时间：{{ detail.payTime }}</div>
                  <div v-if="detail.cancelledAt">
                    取消时间：{{ detail.cancelledAt }}
                    <span v-if="detail.cancelReason" class="ml-1">（{{ detail.cancelReason }}）</span>
                  </div>
                </div>

                <div class="flex items-baseline gap-2">
                  <span class="text-sm text-[#4B5563]">订单实付总额</span>
                  <span class="text-xl font-bold text-brand tabular-nums">
                    ¥{{ formatAmount(detail.totalAmount) }}
                  </span>
                </div>
              </div>
            </div>
          </section>

          <!-- 6. Review Section (when COMPLETED) -->
          <section
            v-if="detail.status === 'COMPLETED'"
            class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6"
          >
            <div class="flex items-center justify-between gap-2 mb-4">
              <div class="flex items-center gap-2">
                <MessageSquareHeart class="w-4 h-4 text-[#F4A261]" />
                <h2 class="text-base font-bold text-[#1F2937] m-0">服务评价与晒图反馈</h2>
              </div>
              <n-tag v-if="detail.reviewed" size="small" round :bordered="false" type="success">
                已评价
              </n-tag>
            </div>

            <!-- Prompt Owner to Write Review -->
            <div
              v-if="canWriteReview"
              class="rounded-2xl bg-gradient-to-r from-[#FEF4EC]/75 to-brand-surface/40 border border-[#F8D8BE] p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
            >
              <div>
                <div class="text-sm font-bold text-[#1F2937]">本次洗护体验还满意吗？</div>
                <p class="text-xs text-[#4B5563] mt-1 mb-0">
                  分享爱宠洗护后的蓬松美照与真实感受，帮助更多宠主挑选心仪洗护师。
                </p>
              </div>
              <n-button type="primary" class="shrink-0" @click="openReviewModal">
                <template #icon>
                  <MessageSquareHeart class="w-4 h-4" />
                </template>
                立即撰写服务评价
              </n-button>
            </div>

            <!-- Submitted Review Display -->
            <div v-else-if="detail.review" class="space-y-4">
              <div class="flex flex-wrap items-center gap-x-6 gap-y-2 rounded-xl bg-[#FAF9F6] border border-borderWarm px-4 py-3">
                <div class="flex items-center gap-2 text-xs sm:text-sm">
                  <span class="text-[#6B7280]">整体服务评分</span>
                  <n-rate readonly :value="detail.review.serviceRating" size="small" />
                  <span class="font-bold text-[#D97706] tabular-nums">
                    {{ detail.review.serviceRating }}.0
                  </span>
                </div>
                <div class="flex items-center gap-2 text-xs sm:text-sm">
                  <span class="text-[#6B7280]">洗护师专业度</span>
                  <n-rate readonly :value="detail.review.groomerRating" size="small" />
                  <span class="font-bold text-[#D97706] tabular-nums">
                    {{ detail.review.groomerRating }}.0
                  </span>
                </div>
                <span class="text-xs text-[#9CA3AF] tabular-nums ml-auto">
                  {{ detail.review.createdAt }}
                </span>
              </div>

              <div v-if="detail.review.tags && detail.review.tags.length > 0" class="flex flex-wrap gap-1.5">
                <span
                  v-for="tag in detail.review.tags"
                  :key="tag"
                  class="px-2.5 py-0.5 rounded-full text-xs font-medium bg-brand-surface text-brand"
                >
                  {{ tag }}
                </span>
              </div>

              <p
                v-if="detail.review.content"
                class="text-sm text-[#374151] leading-relaxed m-0 whitespace-pre-line"
              >
                {{ detail.review.content }}
              </p>

              <div v-if="detail.review.imageUrls && detail.review.imageUrls.length > 0">
                <n-image-group>
                  <div class="flex flex-wrap gap-2.5">
                    <n-image
                      v-for="(url, idx) in detail.review.imageUrls"
                      :key="`rev-img-${idx}`"
                      :src="url"
                      width="92"
                      height="92"
                      object-fit="cover"
                      class="rounded-xl overflow-hidden border border-borderWarm cursor-pointer"
                    />
                  </div>
                </n-image-group>
              </div>

              <!-- Merchant Reply Box -->
              <div
                v-if="detail.review.merchantReply"
                class="rounded-xl bg-[#FAF9F6] border-l-4 border-l-brand border border-borderWarm p-3.5"
              >
                <div class="flex items-center justify-between gap-2 text-xs mb-1">
                  <span class="font-bold text-brand">宠悦家门店官方回复</span>
                  <span v-if="detail.review.repliedAt" class="text-[#9CA3AF] tabular-nums">
                    {{ detail.review.repliedAt }}
                  </span>
                </div>
                <p class="text-xs sm:text-sm text-[#4B5563] leading-relaxed m-0 whitespace-pre-line">
                  {{ detail.review.merchantReply }}
                </p>
              </div>
            </div>

            <div v-else class="text-xs text-[#9CA3AF] py-3">
              该已完成订单暂未提交用户评价。
            </div>
          </section>
        </div>

        <!-- Right 4 Cols: Pet & Alert Tags Snapshot Card -->
        <aside class="lg:col-span-4 min-w-0 space-y-5 lg:sticky lg:top-20">
          <section class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden">
            <div class="px-5 py-4 bg-gradient-to-r from-brand-surface/65 to-white border-b border-borderWarm flex items-center justify-between gap-2">
              <h3 class="text-base font-bold text-[#1F2937] m-0 flex items-center gap-1.5">
                <HeartPulse class="w-4 h-4 text-brand" />
                <span>爱宠与禁忌快照</span>
              </h3>
              <n-button
                v-if="detail.petInfo && !detail.petInfo.deleted"
                size="tiny"
                secondary
                type="primary"
                @click="router.push(`/pets/${detail.petInfo.id}`)"
              >
                查看健康护照
              </n-button>
            </div>

            <div class="p-5 space-y-4">
              <div v-if="detail.petInfo" class="flex items-center gap-3.5">
                <div
                  v-if="detail.petInfo.avatarUrl"
                  class="w-14 h-14 rounded-2xl overflow-hidden border border-borderWarm shrink-0 bg-[#FAF9F6]"
                >
                  <img
                    :src="detail.petInfo.avatarUrl"
                    :alt="detail.petInfo.name || '已删除宠物'"
                    class="w-full h-full object-cover"
                  />
                </div>
                <div
                  v-else
                  class="w-14 h-14 rounded-2xl shrink-0 flex flex-col items-center justify-center"
                  :class="
                    detail.petInfo.species === 'DOG'
                      ? 'bg-brand-surface text-brand'
                      : 'bg-apricot-surface text-[#D97706]'
                  "
                >
                  <Dog v-if="detail.petInfo.species === 'DOG'" class="w-5 h-5" />
                  <Cat v-else class="w-5 h-5" />
                  <span class="text-[11px] font-bold mt-0.5 leading-none">
                    {{ (detail.petInfo.name || '宠').slice(0, 1) }}
                  </span>
                </div>

                <div class="min-w-0">
                  <div class="flex flex-wrap items-center gap-1.5">
                    <span class="text-base font-bold text-[#1F2937] truncate">
                      {{ detail.petInfo.name || '已删除宠物' }}
                    </span>
                    <n-tag
                      size="tiny"
                      round
                      :bordered="false"
                      :type="detail.petInfo.species === 'DOG' ? 'success' : 'warning'"
                    >
                      {{ getEnumLabel(PET_SPECIES_LABELS, detail.petInfo.species) }}
                    </n-tag>
                    <n-tag
                      v-if="detail.petInfo.deleted"
                      size="tiny"
                      round
                      :bordered="false"
                      type="default"
                    >
                      档案已删除
                    </n-tag>
                  </div>
                  <div class="text-xs text-[#6B7280] mt-0.5 truncate">
                    {{ detail.petInfo.breed }} ·
                    {{ getEnumLabel(PET_GENDER_LABELS, detail.petInfo.gender) }}
                  </div>
                  <div class="text-xs text-[#4B5563] mt-1 tabular-nums">
                    {{
                      detail.petInfo.weightKg !== null && detail.petInfo.weightKg !== undefined
                        ? `${Number(detail.petInfo.weightKg).toFixed(1)} kg`
                        : '-'
                    }} ·
                    {{ getEnumLabel(PET_SIZE_SHORT_LABELS, detail.petInfo.sizeLevel) }} ·
                    {{ getEnumLabel(COAT_TYPE_LABELS, detail.petInfo.coatType) }}
                  </div>
                </div>
              </div>

              <div
                v-else
                class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3.5 py-3 flex items-center gap-2.5 text-xs text-[#6B7280]"
              >
                <AlertCircle class="w-4 h-4 text-[#9CA3AF] shrink-0" />
                <div>
                  <div class="font-semibold text-[#374151]">该宠物档案已删除</div>
                  <div class="text-[11px] text-[#9CA3AF] mt-0.5">
                    订单仍完整保留下单时的禁忌标签与洗护服务快照。
                  </div>
                </div>
              </div>

              <div
                v-if="detail.petInfo?.remark"
                class="text-xs text-[#6B7280] bg-[#FAF9F6] rounded-xl px-3 py-2 leading-relaxed"
              >
                <span class="font-medium text-[#374151]">档案备注：</span>{{ detail.petInfo.remark }}
              </div>

              <!-- Alert Tags Snapshot -->
              <div class="pt-3 border-t border-borderWarm space-y-2">
                <div class="flex items-center gap-1.5 text-xs font-semibold text-[#374151]">
                  <ShieldAlert class="w-3.5 h-3.5 text-[#E76F51]" />
                  <span>下单时洗护禁忌快照</span>
                </div>

                <PetAlertBadges
                  v-if="detail.alertTagsSnapshot && detail.alertTagsSnapshot.length > 0"
                  :tags="detail.alertTagsSnapshot"
                />
                <div
                  v-else
                  class="inline-flex items-center gap-1.5 text-xs text-[#6B7280] bg-[#FAF9F6] px-3 py-1.5 rounded-xl border border-borderWarm"
                >
                  <ShieldCheck class="w-3.5 h-3.5 text-brand" />
                  <span>下单时无已知洗护禁忌标签</span>
                </div>
              </div>

              <!-- Owner Contact Info (for Groomer / Admin viewing) -->
              <div
                v-if="!isOwner && (detail.ownerNickname || detail.ownerPhone)"
                class="pt-3 border-t border-borderWarm text-xs text-[#6B7280] space-y-1"
              >
                <div class="flex items-center gap-1.5 font-semibold text-[#374151]">
                  <User class="w-3.5 h-3.5 text-brand" />
                  <span>宠物主联系信息</span>
                </div>
                <div>
                  {{ detail.ownerNickname || '宠物主' }}
                  <span v-if="detail.ownerPhone" class="ml-2 tabular-nums">
                    {{ detail.ownerPhone }}
                  </span>
                </div>
              </div>
            </div>
          </section>
        </aside>
      </div>
    </template>

    <!-- Reschedule Modal -->
    <n-modal
      v-model:show="rescheduleModalOpen"
      preset="card"
      title="自助改期 — 重新选择日期、洗护师与时段"
      :bordered="false"
      class="w-[94vw] max-w-[720px]"
      :mask-closable="false"
    >
      <div v-if="detail" class="space-y-5">
        <div class="rounded-xl bg-[#FAF9F6] border border-borderWarm px-3.5 py-2.5 text-xs text-[#4B5563] flex flex-wrap items-center justify-between gap-2">
          <span>
            原预约：<strong class="text-[#1F2937] tabular-nums"
              >{{ detail.appointmentDate }} {{ detail.startTime }}–{{ detail.endTime }}</strong
            >
          </span>
          <span class="tabular-nums">
            本次为第 <strong>{{ detail.rescheduleCount + 1 }}</strong> / 2 次自助改期
          </span>
        </div>

        <!-- 14-Day Scrollable Date Strip -->
        <div>
          <div class="text-xs font-semibold text-[#374151] mb-2">选择新日期（未来 14 天）</div>
          <div class="w-full overflow-x-auto pb-1.5">
            <div class="flex items-center gap-2 w-max">
              <button
                v-for="chip in rescheduleDateChips"
                :key="chip.date"
                type="button"
                class="w-[70px] py-2 px-2 rounded-xl border text-center transition-all cursor-pointer shrink-0 focus:outline-none"
                :class="
                  rescheduleDate === chip.date
                    ? 'bg-brand border-brand text-white shadow-sm'
                    : 'bg-[#FAF9F6] border-borderWarm text-[#374151] hover:border-brand/50'
                "
                @click="selectRescheduleDate(chip.date)"
              >
                <div
                  class="text-[11px]"
                  :class="rescheduleDate === chip.date ? 'text-white/90' : 'text-[#6B7280]'"
                >
                  {{ chip.dayLabel }}
                </div>
                <div class="text-xs font-bold mt-0.5 tabular-nums">{{ chip.mmdd }}</div>
              </button>
            </div>
          </div>
        </div>

        <!-- Groomer Picker -->
        <div>
          <div class="flex items-center justify-between mb-2">
            <span class="text-xs font-semibold text-[#374151]">选择当值洗护师</span>
            <n-button size="tiny" quaternary :loading="rescheduleSlotsLoading" @click="fetchRescheduleSlots">
              <template #icon>
                <RefreshCw class="w-3 h-3" />
              </template>
              刷新
            </n-button>
          </div>

          <n-empty
            v-if="!rescheduleSlotsLoading && (!rescheduleSlotsData || rescheduleSlotsData.groomers.length === 0)"
            description="该日期暂无可用在岗洗护师，请切换其他日期"
            class="py-4"
          />

          <div v-else-if="rescheduleSlotsData" class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
            <button
              v-for="g in rescheduleSlotsData.groomers"
              :key="g.groomerId"
              type="button"
              class="text-left rounded-xl border p-3 transition-all cursor-pointer flex items-center justify-between gap-2"
              :class="
                rescheduleGroomerId === g.groomerId
                  ? 'border-brand bg-brand-surface/35'
                  : 'border-borderWarm bg-white hover:border-brand/50'
              "
              @click="selectRescheduleGroomer(g.groomerId)"
            >
              <div class="min-w-0">
                <div class="text-sm font-bold text-[#1F2937] truncate">
                  {{ g.nickname }}
                  <span class="text-xs font-normal text-[#6B7280] ml-1">{{ g.title }}</span>
                </div>
                <div class="text-xs text-[#6B7280] mt-0.5 tabular-nums">
                  评分 {{ Number(g.avgRating || 5).toFixed(1) }} · 余 {{ g.remainingOrders }} 单
                </div>
              </div>
              <span
                class="w-5 h-5 rounded-full flex items-center justify-center shrink-0"
                :class="
                  rescheduleGroomerId === g.groomerId
                    ? 'bg-brand text-white'
                    : 'border border-borderWarm bg-white'
                "
              >
                <Check v-if="rescheduleGroomerId === g.groomerId" class="w-3 h-3" />
              </span>
            </button>
          </div>
        </div>

        <!-- Slot Picker Grid -->
        <div v-if="selectedRescheduleGroomer">
          <SlotPickerGrid
            v-model="rescheduleStartTime"
            :slots="selectedRescheduleGroomer.slots"
            :required-slots="
              rescheduleSlotsData?.requiredSlots ?? Math.ceil(detail.totalDurationMinutes / 30)
            "
            :loading="rescheduleSlotsLoading"
          />
        </div>
      </div>

      <template #footer>
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div class="text-xs text-[#4B5563] tabular-nums">
            <template v-if="selectedRescheduleGroomer && selectedRescheduleSlot">
              新时段：<strong class="text-brand"
                >{{ rescheduleDate }} {{ selectedRescheduleSlot.startTime }}–{{
                  selectedRescheduleSlot.endTime
                }}</strong
              >（{{ selectedRescheduleGroomer.nickname }}）
            </template>
            <template v-else>请选择新的可用开始时段</template>
          </div>
          <div class="flex items-center gap-2">
            <n-button @click="rescheduleModalOpen = false">取消</n-button>
            <n-button
              type="primary"
              :disabled="!selectedRescheduleGroomer || !rescheduleStartTime"
              :loading="rescheduleSubmitting"
              @click="handleConfirmReschedule"
            >
              确认改期
            </n-button>
          </div>
        </div>
      </template>
    </n-modal>

    <!-- Self Cancel / Manual Cancel Request Modal -->
    <n-modal
      v-model:show="cancelModalOpen"
      preset="card"
      :title="cancelModalMode === 'SELF' ? '自助取消预约（全额模拟退款）' : '申请门店人工退单'"
      :bordered="false"
      class="w-[94vw] max-w-[480px]"
      :mask-closable="false"
    >
      <div class="space-y-3.5">
        <div
          class="rounded-xl p-3.5 text-xs leading-relaxed border"
          :class="
            cancelModalMode === 'SELF'
              ? 'bg-brand-surface/40 border-brand/25 text-[#374151]'
              : 'bg-[#FFFBEB] border-[#FDE68A] text-[#92400E]'
          "
        >
          <template v-if="cancelModalMode === 'SELF'">
            当前距离预约开始时间 ≥ 2 小时，取消后订单立即终止并释放洗护时段，已支付费用将自动模拟全额退款。
          </template>
          <template v-else>
            当前距离预约开始不足 2 小时，需提交原因由门店管理员人工审批后办理退单与退款。
          </template>
        </div>

        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-1.5">
            {{ cancelModalMode === 'SELF' ? '取消原因（选填）' : '退单申请说明（必填）' }}
          </label>
          <n-input
            v-model:value="cancelReasonInput"
            type="textarea"
            :autosize="{ minRows: 3, maxRows: 5 }"
            :placeholder="
              cancelModalMode === 'SELF'
                ? '如：临时行程有变，改天再约'
                : '请说明临期退单原因（如爱宠突发不适等），方便门店快速审批'
            "
            maxlength="255"
            show-count
          />
        </div>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2">
          <n-button @click="cancelModalOpen = false">再想想</n-button>
          <n-button
            :type="cancelModalMode === 'SELF' ? 'error' : 'warning'"
            :loading="cancelRequestSubmitting"
            @click="handleSubmitCancelModal"
          >
            {{ cancelModalMode === 'SELF' ? '确认取消并退款' : '提交人工退单申请' }}
          </n-button>
        </div>
      </template>
    </n-modal>

    <!-- Review Modal -->
    <n-modal
      v-model:show="reviewModalOpen"
      preset="card"
      title="撰写本次洗护服务评价"
      :bordered="false"
      class="w-[94vw] max-w-[580px]"
      :mask-closable="false"
    >
      <div class="space-y-5">
        <div class="grid grid-cols-1 sm:grid-cols-2 gap-4 rounded-2xl bg-[#FAF9F6] border border-borderWarm p-4">
          <div>
            <div class="text-xs font-semibold text-[#374151] mb-1.5">整体服务满意度</div>
            <div class="flex items-center gap-2">
              <n-rate v-model:value="reviewForm.serviceRating" />
              <span class="text-sm font-bold text-[#D97706] tabular-nums">
                {{ reviewForm.serviceRating }} 星
              </span>
            </div>
          </div>

          <div>
            <div class="text-xs font-semibold text-[#374151] mb-1.5">洗护师专业度评分</div>
            <div class="flex items-center gap-2">
              <n-rate v-model:value="reviewForm.groomerRating" />
              <span class="text-sm font-bold text-[#D97706] tabular-nums">
                {{ reviewForm.groomerRating }} 星
              </span>
            </div>
          </div>
        </div>

        <!-- Quick Impression Tags -->
        <div>
          <div class="text-xs font-semibold text-[#374151] mb-2">服务亮点标签（可多选）</div>
          <div class="flex flex-wrap gap-2">
            <button
              v-for="tag in REVIEW_QUICK_TAGS"
              :key="tag"
              type="button"
              class="px-3 py-1.5 rounded-full text-xs font-medium border transition-all cursor-pointer"
              :class="
                reviewForm.tags.includes(tag)
                  ? 'bg-brand text-white border-brand shadow-sm'
                  : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
              "
              @click="toggleReviewTag(tag)"
            >
              {{ tag }}
            </button>
          </div>
        </div>

        <!-- Text Content -->
        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-1.5">
            详细体验评价（选填，最多 500 字）
          </label>
          <n-input
            v-model:value="reviewForm.content"
            type="textarea"
            :autosize="{ minRows: 3, maxRows: 5 }"
            placeholder="聊聊洗护师对毛孩子的照顾细节、初检体验或洗后毛发蓬松度吧~"
            maxlength="500"
            show-count
          />
        </div>

        <!-- Photo Uploads -->
        <div>
          <label class="block text-xs font-semibold text-[#374151] mb-1.5">
            爱宠洗后晒图（选填，最多 6 张）
          </label>
          <ImageUploader
            v-model="reviewForm.imageUrls"
            biz-type="review"
            :max-count="6"
          />
        </div>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2.5">
          <n-button @click="reviewModalOpen = false">取消</n-button>
          <n-button type="primary" :loading="reviewSubmitting" @click="handleSubmitReview">
            <template #icon>
              <CheckCircle2 class="w-4 h-4" />
            </template>
            提交真实评价
          </n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>
