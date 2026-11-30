<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { SelectOption } from 'naive-ui'
import {
  AlertTriangle,
  Calendar,
  CheckCircle2,
  Clock,
  ExternalLink,
  History,
  Phone,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  Sparkles,
  User
} from 'lucide-vue-next'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
import { listGroomerAppointmentsApi } from '@/api/groomer'
import {
  APPOINTMENT_STATUS_LABELS,
  APPOINTMENT_STATUS_TAG_TYPES,
  CHECKUP_COAT_LABELS,
  CHECKUP_EAR_LABELS,
  CHECKUP_MOOD_LABELS,
  CHECKUP_SKIN_LABELS,
  COAT_TYPE_LABELS,
  FOLLOW_UP_STATUS_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  SERVICE_STAGE_LABELS,
  SERVICE_STAGE_TAG_TYPES,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { GroomerQueueItem } from '@/types/workspace'

const router = useRouter()

const STATUS_OPTIONS: SelectOption[] = [
  { label: '全部状态', value: 'ALL' },
  { label: '待服务（已确认）', value: 'CONFIRMED' },
  { label: '服务进行中', value: 'IN_SERVICE' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已取消', value: 'CANCELLED' },
  { label: '未到店（爽约）', value: 'NO_SHOW' },
  { label: '待支付', value: 'PENDING_PAY' }
]

const loading = ref<boolean>(true)
const statusFilter = ref<string>('ALL')
const dateRange = ref<[string, string] | null>(null)
const page = ref<number>(1)
const pageSize = ref<number>(10)
const total = ref<number>(0)
const records = ref<GroomerQueueItem[]>([])

const hasActiveFilter = computed<boolean>(
  () => statusFilter.value !== 'ALL' || Boolean(dateRange.value)
)

function formatTimeRange(startTime?: string | null, endTime?: string | null): string {
  const s = startTime ? startTime.slice(0, 5) : '--:--'
  const e = endTime ? endTime.slice(0, 5) : '--:--'
  return `${s} - ${e}`
}

function getAbnormalDetails(row: GroomerQueueItem): string[] {
  const checkup = row.checkup
  if (!checkup) return []
  const items: string[] = []
  if (checkup.skinStatus !== 'NORMAL') {
    items.push(`皮肤：${getEnumLabel(CHECKUP_SKIN_LABELS, checkup.skinStatus)}`)
  }
  if (checkup.earStatus !== 'NORMAL') {
    items.push(`耳道：${getEnumLabel(CHECKUP_EAR_LABELS, checkup.earStatus)}`)
  }
  if (checkup.coatStatus !== 'NORMAL') {
    items.push(`毛发：${getEnumLabel(CHECKUP_COAT_LABELS, checkup.coatStatus)}`)
  }
  if (checkup.moodStatus !== 'CALM') {
    items.push(`情绪：${getEnumLabel(CHECKUP_MOOD_LABELS, checkup.moodStatus)}`)
  }
  return items
}

async function fetchAppointments(): Promise<void> {
  loading.value = true
  try {
    const res = await listGroomerAppointmentsApi({
      status: statusFilter.value === 'ALL' ? undefined : statusFilter.value,
      startDate: dateRange.value?.[0] || undefined,
      endDate: dateRange.value?.[1] || undefined,
      page: page.value,
      size: pageSize.value
    })
    records.value = res.records ?? []
    total.value = res.total ?? 0
  } catch {
    // Error toast handled by Axios interceptor
  } finally {
    loading.value = false
  }
}

function handleStatusChange(val: string): void {
  statusFilter.value = val
  page.value = 1
  fetchAppointments()
}

function handleDateRangeChange(val: string | [string, string] | null): void {
  dateRange.value = Array.isArray(val) ? val : null
  page.value = 1
  fetchAppointments()
}

function handleResetFilters(): void {
  statusFilter.value = 'ALL'
  dateRange.value = null
  page.value = 1
  fetchAppointments()
}

function handlePageChange(nextPage: number): void {
  page.value = nextPage
  fetchAppointments()
}

function handlePageSizeChange(nextSize: number): void {
  pageSize.value = nextSize
  page.value = 1
  fetchAppointments()
}

function goAppointmentDetail(id: number): void {
  router.push(`/appointments/${id}`)
}

function goPetDetail(petId: number): void {
  router.push(`/pets/${petId}`)
}

onMounted(() => {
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
        <div
          class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2"
        >
          <History class="w-3.5 h-3.5" />
          <span>本人履约与健康初检归档</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">历史服务记录</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          按订单状态与预约日期检索指派给本人的全部洗护订单，随时追溯初检异常与护理建议。
        </p>
      </div>

      <div class="flex items-center gap-2 shrink-0">
        <n-button secondary :loading="loading" @click="fetchAppointments">
          <template #icon>
            <RefreshCw class="w-4 h-4" />
          </template>
          刷新列表
        </n-button>
      </div>
    </section>

    <!-- Filter Bar -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5 flex flex-col md:flex-row md:items-center justify-between gap-3"
    >
      <div class="flex flex-col sm:flex-row sm:items-center gap-3 flex-1">
        <div class="w-full sm:w-48">
          <n-select
            :value="statusFilter"
            :options="STATUS_OPTIONS"
            placeholder="筛选订单状态"
            @update:value="handleStatusChange"
          />
        </div>

        <div class="w-full sm:w-72">
          <n-date-picker
            :formatted-value="dateRange"
            type="daterange"
            value-format="yyyy-MM-dd"
            clearable
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            class="w-full"
            @update:formatted-value="handleDateRangeChange"
          />
        </div>

        <n-button
          v-if="hasActiveFilter"
          quaternary
          size="small"
          @click="handleResetFilters"
        >
          <template #icon>
            <RotateCcw class="w-3.5 h-3.5" />
          </template>
          重置筛选
        </n-button>
      </div>

      <div class="text-xs text-[#6B7280] tabular-nums shrink-0">
        共查询到 <strong class="text-[#1F2937] font-bold">{{ total }}</strong> 条服务订单
      </div>
    </section>

    <!-- Table & Cards Container -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden">
      <!-- Loading Skeleton -->
      <div v-if="loading && records.length === 0" class="p-5 space-y-3">
        <n-skeleton v-for="n in 5" :key="n" height="64px" :sharp="false" class="rounded-xl" />
      </div>

      <!-- Empty State -->
      <div v-else-if="records.length === 0" class="py-16 px-4 text-center">
        <n-empty
          :description="hasActiveFilter ? '当前筛选条件下暂无匹配的服务记录' : '暂无历史服务订单记录'"
        >
          <template v-if="hasActiveFilter" #extra>
            <n-button size="small" secondary @click="handleResetFilters">
              清空筛选条件
            </n-button>
          </template>
        </n-empty>
      </div>

      <template v-else>
        <!-- Desktop Table View -->
        <div class="hidden lg:block overflow-x-auto">
          <n-spin :show="loading">
            <table class="w-full border-collapse text-left">
              <thead>
                <tr class="bg-[#FAF9F6] border-b border-borderWarm text-xs font-semibold text-[#6B7280]">
                  <th class="py-3.5 px-5 whitespace-nowrap">预约日期与单号</th>
                  <th class="py-3.5 px-4 whitespace-nowrap">爱宠与主人</th>
                  <th class="py-3.5 px-4 whitespace-nowrap">洗护项目</th>
                  <th class="py-3.5 px-4 whitespace-nowrap">履约状态 / 阶段</th>
                  <th class="py-3.5 px-4 whitespace-nowrap">健康初检</th>
                  <th class="py-3.5 px-5 text-right whitespace-nowrap">操作</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-borderWarm text-sm">
                <tr
                  v-for="row in records"
                  :key="row.id"
                  class="hover:bg-[#FAF9F6]/70 transition-colors"
                >
                  <!-- Date & OrderNo -->
                  <td class="py-4 px-5 align-middle whitespace-nowrap">
                    <div class="font-semibold text-[#1F2937] tabular-nums flex items-center gap-1.5">
                      <Calendar class="w-3.5 h-3.5 text-brand shrink-0" />
                      <span>{{ row.appointmentDate }}</span>
                    </div>
                    <div class="text-xs text-[#4B5563] mt-1 tabular-nums flex items-center gap-1.5">
                      <Clock class="w-3.5 h-3.5 text-[#9CA3AF] shrink-0" />
                      <span>{{ formatTimeRange(row.startTime, row.endTime) }}</span>
                      <span class="text-[#9CA3AF]">({{ row.totalDurationMinutes }}分)</span>
                    </div>
                    <div class="text-[11px] text-[#9CA3AF] mt-1 tabular-nums">
                      {{ row.orderNo }}
                    </div>
                  </td>

                  <!-- Pet & Owner -->
                  <td class="py-4 px-4 align-middle min-w-[220px]">
                    <div class="flex items-center gap-2.5">
                      <n-avatar
                        round
                        :size="38"
                        :src="row.petAvatarUrl || undefined"
                        :class="[
                          'bg-brand-surface text-brand font-bold shrink-0 border border-borderWarm',
                          row.petDeleted ? 'opacity-70' : 'cursor-pointer'
                        ]"
                        @click="!row.petDeleted && goPetDetail(row.petId)"
                      >
                        {{ (row.petName || '宠').slice(0, 1) }}
                      </n-avatar>
                      <div class="min-w-0 space-y-1">
                        <div class="flex flex-wrap items-center gap-1.5">
                          <span
                            v-if="row.petDeleted"
                            class="font-semibold text-[#6B7280] text-sm"
                          >
                            {{ row.petName || '已删除宠物' }}
                          </span>
                          <button
                            v-else
                            type="button"
                            class="font-semibold text-[#1F2937] hover:text-brand transition-colors cursor-pointer bg-transparent border-0 p-0 text-sm"
                            @click="goPetDetail(row.petId)"
                          >
                            {{ row.petName || '未知爱宠' }}
                          </button>
                          <n-tag v-if="row.petSpecies" size="tiny" round :bordered="false" type="info">
                            {{ getEnumLabel(PET_SPECIES_LABELS, row.petSpecies) }}
                          </n-tag>
                          <n-tag v-if="row.petDeleted" size="tiny" round :bordered="false">
                            档案已删除
                          </n-tag>
                        </div>
                        <div class="text-xs text-[#6B7280] truncate">
                          {{ row.petBreed || '-' }} ·
                          {{ getEnumLabel(PET_SIZE_SHORT_LABELS, row.petSizeLevel) }} /
                          {{ getEnumLabel(COAT_TYPE_LABELS, row.petCoatType) }}
                        </div>
                        <div class="text-[11px] text-[#9CA3AF] flex items-center gap-2 tabular-nums">
                          <span>{{ row.ownerNickname || '宠物主' }}</span>
                          <span v-if="row.ownerPhoneMasked">{{ row.ownerPhoneMasked }}</span>
                        </div>
                        <PetAlertBadges
                          v-if="row.alertTags && row.alertTags.length > 0"
                          :tags="row.alertTags"
                          size="small"
                          :max-display="2"
                        />
                      </div>
                    </div>
                  </td>

                  <!-- Service Items -->
                  <td class="py-4 px-4 align-middle max-w-[240px]">
                    <div class="flex flex-wrap gap-1.5">
                      <span
                        v-for="(svc, idx) in row.itemNames"
                        :key="`${row.id}-svc-${idx}`"
                        class="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-brand-surface/70 text-[#134E4A] text-xs font-medium border border-brand/15"
                      >
                        <Sparkles class="w-3 h-3 text-brand shrink-0" />
                        {{ svc }}
                      </span>
                      <span v-if="!row.itemNames || row.itemNames.length === 0" class="text-xs text-[#9CA3AF]">
                        -
                      </span>
                    </div>
                    <div
                      v-if="row.ownerRemark"
                      class="mt-1.5 text-[11px] text-[#6B7280] line-clamp-2"
                      :title="row.ownerRemark"
                    >
                      备注：{{ row.ownerRemark }}
                    </div>
                  </td>

                  <!-- Status & Stage -->
                  <td class="py-4 px-4 align-middle whitespace-nowrap">
                    <div class="flex flex-col items-start gap-1.5">
                      <n-tag
                        size="small"
                        round
                        :bordered="false"
                        :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, row.status)"
                      >
                        {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, row.status) }}
                      </n-tag>
                      <n-tag
                        v-if="
                          row.serviceStage &&
                          row.serviceStage !== 'NONE' &&
                          !(row.status === 'COMPLETED' && row.serviceStage === 'FINISHED')
                        "
                        size="tiny"
                        round
                        :type="getEnumTagType(SERVICE_STAGE_TAG_TYPES, row.serviceStage)"
                      >
                        {{ getEnumLabel(SERVICE_STAGE_LABELS, row.serviceStage) }}
                      </n-tag>
                      <n-tag
                        v-if="row.cancelRequestStatus === 'PENDING'"
                        size="tiny"
                        round
                        :bordered="false"
                        :type="row.status === 'IN_SERVICE' ? 'error' : 'warning'"
                      >
                        {{ row.status === 'IN_SERVICE' ? '初检中止待审' : '临期退单待审' }}
                      </n-tag>
                    </div>
                  </td>

                  <!-- Checkup Abnormality Badge -->
                  <td class="py-4 px-4 align-middle whitespace-nowrap">
                    <template v-if="!row.checkup">
                      <span class="text-xs text-[#9CA3AF]">未初检</span>
                    </template>
                    <n-tooltip v-else trigger="hover" placement="top">
                      <template #trigger>
                        <div class="inline-flex flex-col items-start gap-1 cursor-default">
                          <span
                            v-if="row.checkup.suitableForGrooming === 0"
                            class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-[#FEF1EE] border border-[#F5B7A8] text-[#C94B2F] text-xs font-semibold"
                          >
                            <ShieldAlert class="w-3.5 h-3.5 shrink-0" />
                            不适宜洗护
                          </span>
                          <span
                            v-else-if="row.checkup.hasAbnormality === 1"
                            class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-[#FFFBEB] border border-[#FDE68A] text-[#B45309] text-xs font-semibold"
                          >
                            <AlertTriangle class="w-3.5 h-3.5 shrink-0" />
                            初检异常
                          </span>
                          <span
                            v-else
                            class="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-[#ECFDF5] border border-[#A7F3D0] text-[#059669] text-xs font-medium"
                          >
                            <CheckCircle2 class="w-3.5 h-3.5 shrink-0" />
                            初检正常
                          </span>
                          <span
                            v-if="row.checkup.weightKg !== null && row.checkup.weightKg !== undefined"
                            class="text-[11px] text-[#6B7280] tabular-nums"
                          >
                            实测 {{ row.checkup.weightKg }} kg
                          </span>
                        </div>
                      </template>
                      <div class="max-w-[260px] text-xs space-y-1">
                        <div class="font-semibold">
                          初检状态：{{
                            row.checkup.suitableForGrooming === 0
                              ? '不适宜洗护（已中止申请）'
                              : row.checkup.hasAbnormality === 1
                                ? '发现体况异常'
                                : '四维体况正常'
                          }}
                        </div>
                        <div v-if="getAbnormalDetails(row).length > 0">
                          异常项：{{ getAbnormalDetails(row).join('；') }}
                        </div>
                        <div v-if="row.checkup.findings">
                          描述：{{ row.checkup.findings }}
                        </div>
                        <div v-if="row.checkup.followUpStatus && row.checkup.followUpStatus !== 'NONE'">
                          跟进状态：{{ getEnumLabel(FOLLOW_UP_STATUS_LABELS, row.checkup.followUpStatus) }}
                        </div>
                      </div>
                    </n-tooltip>
                  </td>

                  <!-- Action -->
                  <td class="py-4 px-5 align-middle text-right whitespace-nowrap">
                    <n-button
                      size="small"
                      secondary
                      type="primary"
                      @click="goAppointmentDetail(row.id)"
                    >
                      <template #icon>
                        <ExternalLink class="w-3.5 h-3.5" />
                      </template>
                      查看订单详情
                    </n-button>
                  </td>
                </tr>
              </tbody>
            </table>
          </n-spin>
        </div>

        <!-- Mobile / Tablet Card View -->
        <div class="lg:hidden divide-y divide-borderWarm">
          <n-spin :show="loading">
            <article
              v-for="row in records"
              :key="`m-${row.id}`"
              class="p-4 sm:p-5 space-y-3"
            >
              <div class="flex flex-wrap items-center justify-between gap-2">
                <div class="text-xs font-semibold text-[#1F2937] tabular-nums flex items-center gap-1.5">
                  <Calendar class="w-3.5 h-3.5 text-brand" />
                  <span>{{ row.appointmentDate }}</span>
                  <span class="text-[#6B7280]">{{ formatTimeRange(row.startTime, row.endTime) }}</span>
                </div>
                <div class="flex items-center gap-1.5">
                  <n-tag
                    size="tiny"
                    round
                    :bordered="false"
                    :type="getEnumTagType(APPOINTMENT_STATUS_TAG_TYPES, row.status)"
                  >
                    {{ getEnumLabel(APPOINTMENT_STATUS_LABELS, row.status) }}
                  </n-tag>
                  <n-tag
                    v-if="row.serviceStage && row.serviceStage !== 'NONE'"
                    size="tiny"
                    round
                    :type="getEnumTagType(SERVICE_STAGE_TAG_TYPES, row.serviceStage)"
                  >
                    {{ getEnumLabel(SERVICE_STAGE_LABELS, row.serviceStage) }}
                  </n-tag>
                  <n-tag
                    v-if="row.cancelRequestStatus === 'PENDING'"
                    size="tiny"
                    round
                    :bordered="false"
                    :type="row.status === 'IN_SERVICE' ? 'error' : 'warning'"
                  >
                    {{ row.status === 'IN_SERVICE' ? '初检中止待审' : '临期退单待审' }}
                  </n-tag>
                </div>
              </div>

              <div class="flex items-center gap-3">
                <n-avatar
                  round
                  :size="42"
                  :src="row.petAvatarUrl || undefined"
                  class="bg-brand-surface text-brand font-bold shrink-0 border border-borderWarm"
                >
                  {{ (row.petName || '宠').slice(0, 1) }}
                </n-avatar>
                <div class="min-w-0 flex-1">
                  <div class="flex flex-wrap items-center gap-1.5">
                    <span class="text-sm font-bold text-[#1F2937]">{{ row.petName || '已删除宠物' }}</span>
                    <n-tag v-if="row.petSpecies" size="tiny" round :bordered="false" type="info">
                      {{ getEnumLabel(PET_SPECIES_LABELS, row.petSpecies) }}
                    </n-tag>
                    <n-tag v-if="row.petDeleted" size="tiny" round :bordered="false">
                      档案已删除
                    </n-tag>
                    <span class="text-xs text-[#6B7280]">{{ row.petBreed || '' }}</span>
                  </div>
                  <div class="text-xs text-[#6B7280] mt-0.5 flex flex-wrap items-center gap-2.5 tabular-nums">
                    <span class="inline-flex items-center gap-1">
                      <User class="w-3 h-3 text-[#9CA3AF]" />
                      {{ row.ownerNickname || '宠物主' }}
                    </span>
                    <span v-if="row.ownerPhoneMasked" class="inline-flex items-center gap-1">
                      <Phone class="w-3 h-3 text-[#9CA3AF]" />
                      {{ row.ownerPhoneMasked }}
                    </span>
                  </div>
                </div>
              </div>

              <PetAlertBadges
                v-if="row.alertTags && row.alertTags.length > 0"
                :tags="row.alertTags"
                size="small"
                :max-display="3"
              />

              <div class="flex flex-wrap gap-1.5">
                <span
                  v-for="(svc, idx) in row.itemNames"
                  :key="`m-${row.id}-svc-${idx}`"
                  class="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-brand-surface/70 text-[#134E4A] text-xs font-medium"
                >
                  {{ svc }}
                </span>
              </div>

              <div class="pt-2 border-t border-borderWarm flex flex-wrap items-center justify-between gap-2">
                <div class="flex items-center gap-2 text-xs">
                  <span v-if="!row.checkup" class="text-[#9CA3AF]">未初检</span>
                  <span
                    v-else-if="row.checkup.suitableForGrooming === 0"
                    class="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[#FEF1EE] text-[#C94B2F] font-semibold"
                  >
                    <ShieldAlert class="w-3.5 h-3.5" />
                    不适宜洗护
                  </span>
                  <span
                    v-else-if="row.checkup.hasAbnormality === 1"
                    class="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[#FFFBEB] text-[#B45309] font-semibold"
                  >
                    <AlertTriangle class="w-3.5 h-3.5" />
                    初检异常
                  </span>
                  <span
                    v-else
                    class="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-[#ECFDF5] text-[#059669] font-medium"
                  >
                    <CheckCircle2 class="w-3.5 h-3.5" />
                    初检正常
                  </span>
                  <span class="text-[11px] text-[#9CA3AF] tabular-nums">{{ row.orderNo }}</span>
                </div>

                <n-button
                  size="small"
                  secondary
                  type="primary"
                  @click="goAppointmentDetail(row.id)"
                >
                  查看订单详情
                </n-button>
              </div>
            </article>
          </n-spin>
        </div>

        <!-- Pagination Footer -->
        <div
          class="px-5 py-4 border-t border-borderWarm bg-[#FAF9F6]/50 flex flex-col sm:flex-row items-center justify-between gap-3"
        >
          <span class="text-xs text-[#6B7280] tabular-nums">
            第 {{ page }} 页 · 每页 {{ pageSize }} 条 · 共 {{ total }} 条记录
          </span>
          <n-pagination
            :page="page"
            :page-size="pageSize"
            :item-count="total"
            :page-sizes="[10, 20, 50]"
            show-size-picker
            size="small"
            @update:page="handlePageChange"
            @update:page-size="handlePageSizeChange"
          />
        </div>
      </template>
    </section>
  </div>
</template>
