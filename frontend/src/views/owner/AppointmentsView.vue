<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Calendar,
  CalendarCheck,
  CalendarClock,
  Cat,
  ChevronRight,
  Clock,
  CreditCard,
  Dog,
  KeyRound,
  MessageSquareHeart,
  Plus,
  RefreshCw,
  User
} from 'lucide-vue-next'
import { listMyAppointmentsApi } from '@/api/appointment'
import {
  APPOINTMENT_STATUS_LABELS,
  APPOINTMENT_STATUS_TAG_TYPES,
  CANCEL_REQUEST_STATUS_LABELS,
  CANCEL_REQUEST_STATUS_TAG_TYPES,
  PAY_STATUS_LABELS,
  PAY_STATUS_TAG_TYPES,
  SERVICE_STAGE_LABELS,
  SERVICE_STAGE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { AppointmentListItem } from '@/types/models'

const STATUS_TABS: Array<{ key: string; label: string }> = [
  { key: 'ALL', label: '全部订单' },
  { key: 'PENDING_PAY', label: '待支付' },
  { key: 'CONFIRMED', label: '待到店' },
  { key: 'IN_SERVICE', label: '服务中' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'CANCELLED', label: '已取消' },
  { key: 'NO_SHOW', label: '爽约/未到店' }
]

const route = useRoute()
const router = useRouter()

const loading = ref<boolean>(true)
const activeStatus = ref<string>('ALL')
const page = ref<number>(1)
const pageSize = ref<number>(10)
const total = ref<number>(0)
const appointments = ref<AppointmentListItem[]>([])

function formatAmount(val: number | null | undefined): string {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return '0.00'
  return Number(val).toFixed(2)
}

function getServiceNames(item: AppointmentListItem): string[] {
  if (item.items && item.items.length > 0) {
    return item.items.map((sub) => sub.serviceName)
  }
  if (item.itemsSummary) {
    return item.itemsSummary
      .split(/[+、,]/)
      .map((s) => s.trim())
      .filter(Boolean)
  }
  return []
}

async function fetchAppointments(): Promise<void> {
  loading.value = true
  try {
    const res = await listMyAppointmentsApi({
      status: activeStatus.value === 'ALL' ? undefined : activeStatus.value,
      page: page.value,
      size: pageSize.value
    })
    appointments.value = res.records
    total.value = res.total
  } catch {
    // Handled by interceptor
  } finally {
    loading.value = false
  }
}

function handleTabChange(nextStatus: string): void {
  activeStatus.value = nextStatus
  page.value = 1
  fetchAppointments()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchAppointments()
}

function goDetail(id: number): void {
  router.push(`/appointments/${id}`)
}

function goReview(id: number): void {
  router.push({ path: `/appointments/${id}`, query: { action: 'review' } })
}

watch(
  () => route.query.status,
  (qStatus) => {
    if (typeof qStatus === 'string' && STATUS_TABS.some((t) => t.key === qStatus)) {
      if (activeStatus.value !== qStatus) {
        activeStatus.value = qStatus
        page.value = 1
        fetchAppointments()
      }
    }
  }
)

onMounted(() => {
  const qStatus = route.query.status
  if (typeof qStatus === 'string' && STATUS_TABS.some((t) => t.key === qStatus)) {
    activeStatus.value = qStatus
  }
  fetchAppointments()
})
</script>

<template>
  <div class="space-y-6">
    <!-- Header Banner -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
    >
      <div>
        <div class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2">
          <CalendarCheck class="w-3.5 h-3.5" />
          <span>洗护履约与订单追踪</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">我的预约订单</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          实时查看洗护进度、到店核销码、健康初检报告与洗护后护理建议。
        </p>
      </div>

      <div class="flex flex-wrap items-center gap-2.5 shrink-0">
        <n-button secondary :loading="loading" @click="fetchAppointments">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新
        </n-button>
        <n-button type="primary" @click="router.push('/booking')">
          <template #icon>
            <Plus class="w-4 h-4" />
          </template>
          新建洗护预约
        </n-button>
      </div>
    </section>

    <!-- Status Filter Tabs -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft px-4 sm:px-6 pt-2">
      <n-tabs
        :value="activeStatus"
        type="line"
        :animated="false"
        @update:value="handleTabChange"
      >
        <n-tab v-for="tab in STATUS_TABS" :key="tab.key" :name="tab.key">
          {{ tab.label }}
        </n-tab>
      </n-tabs>
    </section>

    <!-- Loading Skeletons -->
    <div v-if="loading" class="space-y-4">
      <div
        v-for="i in 3"
        :key="i"
        class="bg-white rounded-2xl border border-borderWarm p-5 space-y-3"
      >
        <div class="flex justify-between">
          <n-skeleton text width="35%" />
          <n-skeleton text width="18%" />
        </div>
        <n-skeleton height="64px" :sharp="false" class="rounded-xl" />
      </div>
    </div>

    <!-- Empty State -->
    <div
      v-else-if="appointments.length === 0"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft px-6 py-14 text-center"
    >
      <div class="w-14 h-14 rounded-2xl bg-brand-surface text-brand mx-auto flex items-center justify-center mb-4">
        <CalendarClock class="w-7 h-7" />
      </div>
      <h2 class="text-base font-bold text-[#1F2937] m-0">
        {{ activeStatus === 'ALL' ? '还没有任何洗护预约订单' : '当前状态下暂无预约订单' }}
      </h2>
      <p class="text-sm text-[#6B7280] mt-1.5 mb-5">
        挑选心仪的洗护套餐与温柔专业的洗护师，为毛孩子预约一次安心洗护体验吧。
      </p>
      <n-button type="primary" @click="router.push('/booking')">立即在线预约</n-button>
    </div>

    <!-- Orders List -->
    <section v-else class="space-y-4">
      <article
        v-for="item in appointments"
        :key="item.id"
        class="bg-white rounded-2xl border border-borderWarm shadow-soft hover:border-brand/45 transition-all overflow-hidden"
      >
        <!-- Card Top Strip -->
        <div class="px-4 sm:px-5 py-3 bg-[#FAF9F6] border-b border-borderWarm flex flex-wrap items-center justify-between gap-2">
          <div class="flex flex-wrap items-center gap-2 text-xs">
            <span class="font-semibold text-[#374151] tabular-nums">
              订单号：{{ item.orderNo }}
            </span>
            <span class="hidden sm:inline text-[#D1D5DB]">|</span>
            <span class="text-[#9CA3AF] tabular-nums">
              下单于 {{ item.createdAt }}
            </span>
          </div>

          <div class="flex flex-wrap items-center gap-1.5">
            <n-tag
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, item.status)"
            >
              {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, item.status) }}
            </n-tag>

            <n-tag
              v-if="item.status === 'IN_SERVICE' && item.serviceStage !== 'NONE'"
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(SERVICE_STAGE_TAG_TYPES, item.serviceStage)"
            >
              {{ getEnumLabel(SERVICE_STAGE_LABELS, item.serviceStage) }}
            </n-tag>

            <n-tag
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(PAY_STATUS_TAG_TYPES, item.payStatus)"
            >
              {{ getEnumLabel(PAY_STATUS_LABELS, item.payStatus) }}
            </n-tag>

            <n-tag
              v-if="item.cancelRequestStatus && item.cancelRequestStatus !== 'NONE'"
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(CANCEL_REQUEST_STATUS_TAG_TYPES, item.cancelRequestStatus)"
            >
              {{ getEnumLabel(CANCEL_REQUEST_STATUS_LABELS, item.cancelRequestStatus) }}
            </n-tag>
          </div>
        </div>

        <!-- Card Body -->
        <div class="p-4 sm:p-5 flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div class="flex items-start gap-3.5 min-w-0 flex-1">
            <!-- Pet Avatar -->
            <div
              v-if="item.petAvatarUrl"
              class="w-14 h-14 rounded-2xl overflow-hidden border border-borderWarm shrink-0 bg-[#FAF9F6] cursor-pointer"
              @click="goDetail(item.id)"
            >
              <img :src="item.petAvatarUrl" :alt="item.petName || '已删除宠物'" class="w-full h-full object-cover" />
            </div>
            <div
              v-else
              class="w-14 h-14 rounded-2xl shrink-0 flex flex-col items-center justify-center cursor-pointer"
              :class="
                item.petSpecies === 'DOG'
                  ? 'bg-brand-surface text-brand'
                  : 'bg-apricot-surface text-[#D97706]'
              "
              @click="goDetail(item.id)"
            >
              <Dog v-if="item.petSpecies === 'DOG'" class="w-5 h-5" />
              <Cat v-else class="w-5 h-5" />
              <span class="text-[11px] font-bold leading-none mt-0.5">{{ (item.petName || '宠').slice(0, 1) }}</span>
            </div>

            <div class="min-w-0 flex-1 space-y-2">
              <div class="flex flex-wrap items-center gap-2">
                <h2
                  class="text-base font-bold text-[#1F2937] hover:text-brand transition-colors cursor-pointer m-0"
                  @click="goDetail(item.id)"
                >
                  {{ item.petName || '已删除宠物' }}
                </h2>
                <span v-if="item.petBreed" class="text-xs text-[#6B7280]">{{ item.petBreed }}</span>

                <!-- 6-digit Verify Code Chip when CONFIRMED -->
                <span
                  v-if="item.status === 'CONFIRMED' && item.verifyCode"
                  class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-xs font-bold bg-brand-surface text-brand border border-brand/30 tabular-nums tracking-wider"
                >
                  <KeyRound class="w-3 h-3" />
                  核销码 {{ item.verifyCode }}
                </span>
              </div>

              <!-- Schedule & Groomer Row -->
              <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs sm:text-sm text-[#4B5563]">
                <span class="inline-flex items-center gap-1.5 tabular-nums font-medium text-[#1F2937]">
                  <Calendar class="w-3.5 h-3.5 text-brand" />
                  {{ item.appointmentDate }} {{ item.startTime }}–{{ item.endTime }}
                </span>
                <span class="inline-flex items-center gap-1 text-xs text-[#6B7280] tabular-nums">
                  <Clock class="w-3.5 h-3.5 text-[#9CA3AF]" />
                  预计 {{ item.totalDurationMinutes }} 分钟
                </span>
                <span class="inline-flex items-center gap-1 text-xs text-[#4B5563]">
                  <User class="w-3.5 h-3.5 text-[#9CA3AF]" />
                  {{ item.groomerNickname }}
                  <span v-if="item.groomerTitle" class="text-[#9CA3AF]">· {{ item.groomerTitle }}</span>
                </span>
              </div>

              <!-- Service Items Chips -->
              <div class="flex flex-wrap items-center gap-1.5">
                <span
                  v-for="(svcName, idx) in getServiceNames(item)"
                  :key="idx"
                  class="px-2.5 py-0.5 rounded-lg text-xs bg-[#FAF9F6] text-[#374151] border border-borderWarm"
                >
                  {{ svcName }}
                </span>
              </div>
            </div>
          </div>

          <!-- Right Price & Actions -->
          <div class="flex flex-row md:flex-col items-center md:items-end justify-between gap-3 pt-3 md:pt-0 border-t md:border-t-0 border-borderWarm shrink-0">
            <div class="text-left md:text-right">
              <div class="text-[11px] text-[#9CA3AF]">订单总额</div>
              <div class="text-xl font-bold text-[#1F2937] tabular-nums">
                <span class="text-xs font-semibold mr-0.5">¥</span>{{ formatAmount(item.totalAmount) }}
              </div>
            </div>

            <div class="flex flex-wrap items-center gap-2">
              <n-button
                v-if="item.status === 'PENDING_PAY'"
                size="small"
                type="primary"
                @click="goDetail(item.id)"
              >
                <template #icon>
                  <CreditCard class="w-3.5 h-3.5" />
                </template>
                去支付
              </n-button>

              <n-button
                v-else-if="item.status === 'COMPLETED' && !item.reviewed"
                size="small"
                type="warning"
                @click="goReview(item.id)"
              >
                <template #icon>
                  <MessageSquareHeart class="w-3.5 h-3.5" />
                </template>
                去评价
              </n-button>

              <n-button
                size="small"
                :type="item.status === 'IN_SERVICE' || item.status === 'CONFIRMED' ? 'primary' : 'default'"
                :secondary="item.status === 'IN_SERVICE' || item.status === 'CONFIRMED'"
                @click="goDetail(item.id)"
              >
                <span>
                  {{
                    item.status === 'IN_SERVICE'
                      ? '查看进度'
                      : item.status === 'COMPLETED' && item.reviewed
                        ? '查看详情与评价'
                        : '查看详情'
                  }}
                </span>
                <ChevronRight class="w-3.5 h-3.5 ml-0.5" />
              </n-button>
            </div>
          </div>
        </div>
      </article>

      <!-- Pagination -->
      <div v-if="total > pageSize" class="flex justify-center pt-2">
        <n-pagination
          :page="page"
          :page-size="pageSize"
          :item-count="total"
          @update:page="handlePageChange"
        />
      </div>
    </section>
  </div>
</template>
