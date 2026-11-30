<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import {
  AlertTriangle,
  Ban,
  BellRing,
  Calendar,
  Cat,
  CheckCircle2,
  ChevronRight,
  Clock,
  Dog,
  HeartPulse,
  PawPrint
} from 'lucide-vue-next'
import { listMyPetsApi } from '@/api/pet'
import { listMyRemindersApi, updateReminderStatusApi } from '@/api/health'
import { useNotificationStore } from '@/stores/notification'
import {
  HEALTH_RECORD_TYPE_LABELS,
  HEALTH_RECORD_TYPE_TAG_TYPES,
  PET_SPECIES_LABELS,
  REMINDER_STATUS_LABELS,
  REMINDER_STATUS_TAG_TYPES,
  getEnumLabel,
  getEnumTagType,
  type ReminderStatus
} from '@/types/enums'
import type { HealthReminder, Pet } from '@/types/models'

const STATUS_FILTER_OPTIONS: Array<{ value: 'ALL' | ReminderStatus; label: string }> = [
  { value: 'ALL', label: '全部状态' },
  { value: 'OVERDUE', label: '已逾期' },
  { value: 'DUE_SOON', label: '即将到期' },
  { value: 'UPCOMING', label: '未到期' },
  { value: 'DONE', label: '已完成' },
  { value: 'IGNORED', label: '已忽略' }
]

const STATUS_SORT_RANK: Record<string, number> = {
  OVERDUE: 1,
  DUE_SOON: 2,
  UPCOMING: 3,
  DONE: 4,
  IGNORED: 5
}

const router = useRouter()
const message = useMessage()
const notificationStore = useNotificationStore()

const loading = ref<boolean>(true)
const pets = ref<Pet[]>([])
const allReminders = ref<HealthReminder[]>([])
const selectedPetId = ref<number | null>(null)
const selectedStatus = ref<'ALL' | ReminderStatus>('ALL')
const updatingId = ref<number | null>(null)

const petScopedReminders = computed<HealthReminder[]>(() => {
  if (selectedPetId.value === null) {
    return allReminders.value
  }
  return allReminders.value.filter((r) => r.petId === selectedPetId.value)
})

const summaryCounts = computed(() => {
  const list = petScopedReminders.value
  return {
    overdue: list.filter((r) => r.status === 'OVERDUE').length,
    dueSoon: list.filter((r) => r.status === 'DUE_SOON').length,
    upcoming: list.filter((r) => r.status === 'UPCOMING').length,
    done: list.filter((r) => r.status === 'DONE').length
  }
})

const filteredReminders = computed<HealthReminder[]>(() => {
  const base =
    selectedStatus.value === 'ALL'
      ? petScopedReminders.value
      : petScopedReminders.value.filter((r) => r.status === selectedStatus.value)

  return [...base].sort((a, b) => {
    const rankDiff = (STATUS_SORT_RANK[a.status] ?? 9) - (STATUS_SORT_RANK[b.status] ?? 9)
    if (rankDiff !== 0) return rankDiff
    return a.dueDate.localeCompare(b.dueDate)
  })
})

const petSelectOptions = computed(() => [
  { label: '全部爱宠', value: 'ALL' },
  ...pets.value.map((p) => ({
    label: `${p.name}（${p.breed}）`,
    value: String(p.id)
  }))
])

const selectedPetOptionValue = computed<string>({
  get: () => (selectedPetId.value === null ? 'ALL' : String(selectedPetId.value)),
  set: (val) => {
    selectedPetId.value = val === 'ALL' ? null : Number(val)
  }
})

function toggleSummaryStatus(status: ReminderStatus): void {
  selectedStatus.value = selectedStatus.value === status ? 'ALL' : status
}

function formatDueText(reminder: HealthReminder): string {
  if (reminder.status === 'DONE') return '已完成'
  if (reminder.status === 'IGNORED') return '已忽略'
  if (reminder.daysUntilDue < 0) return `已逾期 ${Math.abs(reminder.daysUntilDue)} 天`
  if (reminder.daysUntilDue === 0) return '今日到期'
  return `${reminder.daysUntilDue} 天后到期`
}

function isActionable(status: ReminderStatus): boolean {
  return status === 'OVERDUE' || status === 'DUE_SOON' || status === 'UPCOMING'
}

async function fetchData(): Promise<void> {
  loading.value = true
  try {
    const [petList, reminderList] = await Promise.all([
      listMyPetsApi(),
      listMyRemindersApi()
    ])
    pets.value = petList
    allReminders.value = reminderList
  } catch {
    // Handled by interceptor
  } finally {
    loading.value = false
  }
}

async function handleMarkStatus(
  reminder: HealthReminder,
  targetStatus: Extract<ReminderStatus, 'DONE' | 'IGNORED'>
): Promise<void> {
  updatingId.value = reminder.id
  try {
    const updated = await updateReminderStatusApi(reminder.id, targetStatus)
    allReminders.value = allReminders.value.map((item) =>
      item.id === updated.id ? updated : item
    )
    message.success(targetStatus === 'DONE' ? '已标记为完成' : '已忽略该项提醒')
    await notificationStore.refreshUnread()
  } catch {
    // Handled by interceptor
  } finally {
    updatingId.value = null
  }
}

function goToPetPassport(petId: number, openRemindersTab = false): void {
  if (openRemindersTab) {
    router.push({ path: `/pets/${petId}`, query: { tab: 'reminders' } })
  } else {
    router.push(`/pets/${petId}`)
  }
}

onMounted(() => {
  fetchData()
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
          <BellRing class="w-3.5 h-3.5" />
          <span>智能周期健康守护</span>
        </div>
        <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">健康提醒中心</h1>
        <p class="text-sm text-[#6B7280] mt-1.5 mb-0">
          集中查看名下所有爱宠的疫苗接种、体内外驱虫与体检到期计划，逾期与临期事项一目了然。
        </p>
      </div>

      <div class="flex items-center gap-2.5 shrink-0">
        <n-button secondary @click="router.push('/pets')">
          <template #icon>
            <PawPrint class="w-4 h-4" />
          </template>
          我的爱宠档案
        </n-button>
      </div>
    </section>

    <!-- 4 Summary Pills (clickable quick filters) -->
    <section class="grid grid-cols-2 lg:grid-cols-4 gap-3.5">
      <button
        type="button"
        class="text-left rounded-2xl border p-4 transition-all cursor-pointer bg-white"
        :class="
          selectedStatus === 'OVERDUE'
            ? 'border-[#E76F51] ring-2 ring-[#E76F51]/20 bg-[#FEF1EE]/40'
            : 'border-borderWarm hover:border-[#E76F51]/60'
        "
        @click="toggleSummaryStatus('OVERDUE')"
      >
        <div class="flex items-center justify-between text-xs font-medium text-[#C94B2F]">
          <span>已逾期</span>
          <AlertTriangle class="w-4 h-4" />
        </div>
        <div class="text-2xl sm:text-3xl font-bold text-[#C94B2F] mt-2 tabular-nums">
          {{ summaryCounts.overdue }}
        </div>
        <div class="text-[11px] text-[#9CA3AF] mt-1">建议立即安排补种/驱虫</div>
      </button>

      <button
        type="button"
        class="text-left rounded-2xl border p-4 transition-all cursor-pointer bg-white"
        :class="
          selectedStatus === 'DUE_SOON'
            ? 'border-[#F59E0B] ring-2 ring-[#F59E0B]/20 bg-[#FFFBEB]/60'
            : 'border-borderWarm hover:border-[#F59E0B]/60'
        "
        @click="toggleSummaryStatus('DUE_SOON')"
      >
        <div class="flex items-center justify-between text-xs font-medium text-[#B45309]">
          <span>即将到期</span>
          <Clock class="w-4 h-4" />
        </div>
        <div class="text-2xl sm:text-3xl font-bold text-[#D97706] mt-2 tabular-nums">
          {{ summaryCounts.dueSoon }}
        </div>
        <div class="text-[11px] text-[#9CA3AF] mt-1">已进入提前提醒窗口</div>
      </button>

      <button
        type="button"
        class="text-left rounded-2xl border p-4 transition-all cursor-pointer bg-white"
        :class="
          selectedStatus === 'UPCOMING'
            ? 'border-[#3B82F6] ring-2 ring-[#3B82F6]/20 bg-[#EFF6FF]/60'
            : 'border-borderWarm hover:border-[#3B82F6]/60'
        "
        @click="toggleSummaryStatus('UPCOMING')"
      >
        <div class="flex items-center justify-between text-xs font-medium text-[#1D4ED8]">
          <span>未到期</span>
          <Calendar class="w-4 h-4" />
        </div>
        <div class="text-2xl sm:text-3xl font-bold text-[#1F2937] mt-2 tabular-nums">
          {{ summaryCounts.upcoming }}
        </div>
        <div class="text-[11px] text-[#9CA3AF] mt-1">后续周期守护中</div>
      </button>

      <button
        type="button"
        class="text-left rounded-2xl border p-4 transition-all cursor-pointer bg-white"
        :class="
          selectedStatus === 'DONE'
            ? 'border-brand ring-2 ring-brand/20 bg-brand-surface/40'
            : 'border-borderWarm hover:border-brand/60'
        "
        @click="toggleSummaryStatus('DONE')"
      >
        <div class="flex items-center justify-between text-xs font-medium text-brand">
          <span>已完成</span>
          <CheckCircle2 class="w-4 h-4" />
        </div>
        <div class="text-2xl sm:text-3xl font-bold text-brand mt-2 tabular-nums">
          {{ summaryCounts.done }}
        </div>
        <div class="text-[11px] text-[#9CA3AF] mt-1">已履约并归档记录</div>
      </button>
    </section>

    <!-- Filter Controls -->
    <section
      class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:px-5 flex flex-col md:flex-row md:items-center justify-between gap-3.5"
    >
      <div class="flex flex-wrap items-center gap-2">
        <button
          v-for="opt in STATUS_FILTER_OPTIONS"
          :key="opt.value"
          type="button"
          class="px-3 py-1.5 rounded-full text-xs font-medium transition-all cursor-pointer border"
          :class="
            selectedStatus === opt.value
              ? 'bg-brand text-white border-brand'
              : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/50 hover:text-brand'
          "
          @click="selectedStatus = opt.value"
        >
          {{ opt.label }}
        </button>
      </div>

      <div class="w-full md:w-56 shrink-0">
        <n-select
          v-model:value="selectedPetOptionValue"
          :options="petSelectOptions"
          size="small"
          placeholder="按爱宠筛选"
        />
      </div>
    </section>

    <!-- Loading -->
    <div v-if="loading" class="space-y-3">
      <n-skeleton v-for="i in 4" :key="i" height="96px" :sharp="false" class="rounded-2xl" />
    </div>

    <!-- No Pets State -->
    <div
      v-else-if="pets.length === 0"
      class="bg-white rounded-2xl border border-borderWarm p-12 text-center"
    >
      <n-empty description="您还没有添加爱宠档案，创建档案后即可开启健康到期提醒">
        <template #extra>
          <n-button type="primary" @click="router.push('/pets')">去添加宠物档案</n-button>
        </template>
      </n-empty>
    </div>

    <!-- Empty Reminders State -->
    <div
      v-else-if="filteredReminders.length === 0"
      class="bg-white rounded-2xl border border-borderWarm p-12 text-center"
    >
      <n-empty
        :description="
          allReminders.length === 0
            ? '暂无健康提醒任务，可在爱宠健康护照中录入疫苗或驱虫记录开启自动提醒'
            : '当前筛选条件下暂无健康提醒'
        "
      >
        <template v-if="selectedStatus !== 'ALL' || selectedPetId !== null" #extra>
          <n-button
            size="small"
            secondary
            @click="() => { selectedStatus = 'ALL'; selectedPetId = null }"
          >
            重置筛选条件
          </n-button>
        </template>
      </n-empty>
    </div>

    <!-- Reminders List -->
    <section v-else class="space-y-3.5">
      <article
        v-for="rem in filteredReminders"
        :key="rem.id"
        class="bg-white rounded-2xl border shadow-soft p-4 sm:p-5 flex flex-col md:flex-row md:items-center justify-between gap-4 transition-all"
        :class="
          rem.status === 'OVERDUE'
            ? 'border-[#F8C8BC] border-l-4 border-l-[#E76F51]'
            : rem.status === 'DUE_SOON'
              ? 'border-[#FDE68A] border-l-4 border-l-[#F59E0B]'
              : rem.status === 'UPCOMING'
                ? 'border-borderWarm border-l-4 border-l-brand'
                : 'border-borderWarm/80 opacity-85'
        "
      >
        <div class="space-y-2 min-w-0 flex-1">
          <!-- Tags & Pet Pill -->
          <div class="flex flex-wrap items-center gap-2">
            <button
              type="button"
              class="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-xs font-semibold border transition-colors cursor-pointer"
              :class="
                rem.petSpecies === 'DOG'
                  ? 'bg-brand-surface/75 text-brand border-brand/25 hover:bg-brand-surface'
                  : 'bg-apricot-surface text-[#C26525] border-[#F8D8BE] hover:bg-[#FDE9D7]'
              "
              @click="goToPetPassport(rem.petId)"
            >
              <Dog v-if="rem.petSpecies === 'DOG'" class="w-3.5 h-3.5" />
              <Cat v-else class="w-3.5 h-3.5" />
              <span>{{ rem.petName }}</span>
              <span class="opacity-70 text-[11px]">
                ({{ getEnumLabel(PET_SPECIES_LABELS, rem.petSpecies) }})
              </span>
            </button>

            <n-tag
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(REMINDER_STATUS_TAG_TYPES, rem.status)"
            >
              {{ getEnumLabel(REMINDER_STATUS_LABELS, rem.status) }}
            </n-tag>

            <n-tag
              size="small"
              round
              :bordered="false"
              :type="getEnumTagType(HEALTH_RECORD_TYPE_TAG_TYPES, rem.recordType)"
            >
              {{ getEnumLabel(HEALTH_RECORD_TYPE_LABELS, rem.recordType) }}
            </n-tag>
          </div>

          <!-- Title -->
          <h3 class="text-base font-bold text-[#1F2937] m-0 break-words">
            {{ rem.title }}
          </h3>

          <!-- Due Date & Countdown -->
          <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-[#6B7280] tabular-nums">
            <span class="inline-flex items-center gap-1">
              <Calendar class="w-3.5 h-3.5 text-[#9CA3AF]" />
              到期日期：<strong class="text-[#1F2937]">{{ rem.dueDate }}</strong>
            </span>
            <span
              class="font-semibold"
              :class="
                rem.status === 'OVERDUE'
                  ? 'text-[#C94B2F]'
                  : rem.status === 'DUE_SOON'
                    ? 'text-[#B45309]'
                    : rem.status === 'UPCOMING'
                      ? 'text-brand'
                      : 'text-[#6B7280]'
              "
            >
              {{ formatDueText(rem) }}
            </span>
            <span class="text-[#9CA3AF]">提前 {{ rem.advanceDays }} 天提醒</span>
          </div>
        </div>

        <!-- Actions -->
        <div class="flex flex-wrap items-center gap-2 shrink-0">
          <n-button
            size="small"
            secondary
            type="primary"
            @click="goToPetPassport(rem.petId, true)"
          >
            <template #icon>
              <HeartPulse class="w-3.5 h-3.5" />
            </template>
            去登记 / 档案
            <ChevronRight class="w-3.5 h-3.5 ml-0.5" />
          </n-button>

          <template v-if="isActionable(rem.status)">
            <n-button
              size="small"
              type="primary"
              :loading="updatingId === rem.id"
              @click="handleMarkStatus(rem, 'DONE')"
            >
              <template #icon>
                <CheckCircle2 class="w-3.5 h-3.5" />
              </template>
              标记完成
            </n-button>

            <n-button
              size="small"
              quaternary
              :loading="updatingId === rem.id"
              @click="handleMarkStatus(rem, 'IGNORED')"
            >
              <template #icon>
                <Ban class="w-3.5 h-3.5" />
              </template>
              忽略
            </n-button>
          </template>
        </div>
      </article>
    </section>
  </div>
</template>
