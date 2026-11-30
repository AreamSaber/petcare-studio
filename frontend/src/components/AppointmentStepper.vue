<script setup lang="ts">
import { computed, ref, type Component } from 'vue'
import {
  BellRing,
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Droplets,
  MapPin,
  Stethoscope,
  Wind
} from 'lucide-vue-next'
import {
  APPOINTMENT_STATUS_LABELS,
  SERVICE_STAGE_LABELS,
  USER_ROLE_LABELS,
  getEnumLabel,
  type AppointmentStatus,
  type ServiceStage
} from '@/types/enums'
import type { AppointmentStageLog } from '@/types/models'

const props = withDefaults(
  defineProps<{
    status: AppointmentStatus
    serviceStage: ServiceStage
    stageLogs?: AppointmentStageLog[]
  }>(),
  {
    stageLogs: () => []
  }
)

interface StageStepDef {
  key: Exclude<ServiceStage, 'NONE'>
  label: string
  icon: Component
}

const STAGE_STEPS: StageStepDef[] = [
  { key: 'CHECKED_IN', label: '已到店', icon: MapPin },
  { key: 'PRE_CHECK', label: '健康初检', icon: Stethoscope },
  { key: 'WASHING', label: '洗护清洁', icon: Droplets },
  { key: 'GROOMING', label: '吹干造型', icon: Wind },
  { key: 'READY_PICKUP', label: '待接回', icon: BellRing },
  { key: 'FINISHED', label: '已完成', icon: CheckCircle2 }
]

const showLogs = ref(false)

const stageLogMap = computed<Record<string, AppointmentStageLog>>(() => {
  const map: Record<string, AppointmentStageLog> = {}
  for (const log of props.stageLogs ?? []) {
    if (log.toStage && log.toStage !== 'NONE') {
      map[log.toStage] = log
    }
  }
  return map
})

const currentIndex = computed<number>(() => {
  if (props.status === 'COMPLETED' || props.serviceStage === 'FINISHED') {
    return STAGE_STEPS.length - 1
  }
  return STAGE_STEPS.findIndex((s) => s.key === props.serviceStage)
})

const isTerminalAbnormal = computed<boolean>(
  () => props.status === 'CANCELLED' || props.status === 'NO_SHOW'
)

function stepState(idx: number, key: StageStepDef['key']): 'done' | 'active' | 'pending' {
  if (props.status === 'COMPLETED' || props.serviceStage === 'FINISHED') {
    return 'done'
  }
  if (isTerminalAbnormal.value) {
    return stageLogMap.value[key] ? 'done' : 'pending'
  }
  if (currentIndex.value < 0) {
    return 'pending'
  }
  if (idx < currentIndex.value) return 'done'
  if (idx === currentIndex.value) return 'active'
  return 'pending'
}

function formatShortTime(datetime: string | undefined): string {
  if (!datetime) return ''
  // "yyyy-MM-dd HH:mm:ss" -> "HH:mm"
  const parts = datetime.split(' ')
  if (parts.length >= 2) {
    return parts[1].slice(0, 5)
  }
  return datetime
}

function formatLogTitle(log: AppointmentStageLog): string {
  if (log.toStage && log.toStage !== 'NONE' && log.toStage !== log.fromStage) {
    return `推进至「${getEnumLabel(SERVICE_STAGE_LABELS, log.toStage)}」`
  }
  if (log.toStatus) {
    return `订单状态变更：${getEnumLabel(APPOINTMENT_STATUS_LABELS, log.toStatus)}`
  }
  return '状态更新'
}
</script>

<template>
  <div class="w-full">
    <div
      v-if="isTerminalAbnormal"
      class="mb-4 rounded-xl px-3.5 py-2.5 text-xs border"
      :class="
        status === 'NO_SHOW'
          ? 'bg-[#FEF1EE] border-[#F8C8BC] text-[#C94B2F]'
          : 'bg-[#F9FAFB] border-borderWarm text-[#4B5563]'
      "
    >
      当前订单状态为「{{ getEnumLabel(APPOINTMENT_STATUS_LABELS, status) }}」，洗护履约流程已中止。
    </div>

    <!-- Desktop / Tablet Horizontal Stepper -->
    <div class="hidden sm:grid sm:grid-cols-6 gap-2 relative">
      <div
        v-for="(step, idx) in STAGE_STEPS"
        :key="step.key"
        class="relative flex flex-col items-center text-center"
      >
        <!-- Connecting line to next step -->
        <div
          v-if="idx < STAGE_STEPS.length - 1"
          class="absolute top-4 left-[55%] w-[90%] h-0.5 rounded-full transition-colors"
          :class="
            stepState(idx, step.key) === 'done'
              ? 'bg-brand'
              : 'bg-borderWarm'
          "
        />

        <!-- Circle node -->
        <div
          class="relative z-10 w-8 h-8 rounded-full flex items-center justify-center transition-all border-2"
          :class="
            stepState(idx, step.key) === 'done'
              ? 'bg-brand border-brand text-white'
              : stepState(idx, step.key) === 'active'
                ? 'bg-brand-surface border-brand text-brand ring-4 ring-brand/15'
                : 'bg-white border-borderWarm text-[#9CA3AF]'
          "
        >
          <Check v-if="stepState(idx, step.key) === 'done'" class="w-4 h-4" />
          <component :is="step.icon" v-else class="w-4 h-4" />
        </div>

        <div
          class="mt-2 text-xs font-medium"
          :class="
            stepState(idx, step.key) === 'pending'
              ? 'text-[#9CA3AF]'
              : stepState(idx, step.key) === 'active'
                ? 'text-brand font-semibold'
                : 'text-[#1F2937]'
          "
        >
          {{ step.label }}
        </div>
        <div
          v-if="stageLogMap[step.key]"
          class="mt-0.5 text-[11px] text-[#6B7280] tabular-nums"
        >
          {{ formatShortTime(stageLogMap[step.key].createdAt) }}
        </div>
      </div>
    </div>

    <!-- Mobile Vertical Stepper -->
    <div class="sm:hidden space-y-3">
      <div
        v-for="(step, idx) in STAGE_STEPS"
        :key="`m-${step.key}`"
        class="flex items-start gap-3"
      >
        <div class="flex flex-col items-center">
          <div
            class="w-7 h-7 rounded-full flex items-center justify-center border-2 shrink-0"
            :class="
              stepState(idx, step.key) === 'done'
                ? 'bg-brand border-brand text-white'
                : stepState(idx, step.key) === 'active'
                  ? 'bg-brand-surface border-brand text-brand ring-4 ring-brand/15'
                  : 'bg-white border-borderWarm text-[#9CA3AF]'
            "
          >
            <Check v-if="stepState(idx, step.key) === 'done'" class="w-3.5 h-3.5" />
            <component :is="step.icon" v-else class="w-3.5 h-3.5" />
          </div>
          <div
            v-if="idx < STAGE_STEPS.length - 1"
            class="w-0.5 h-5 mt-1 rounded-full"
            :class="stepState(idx, step.key) === 'done' ? 'bg-brand' : 'bg-borderWarm'"
          />
        </div>
        <div class="pt-0.5 flex-1 min-w-0">
          <div class="flex items-center justify-between gap-2">
            <span
              class="text-sm font-medium"
              :class="
                stepState(idx, step.key) === 'pending'
                  ? 'text-[#9CA3AF]'
                  : stepState(idx, step.key) === 'active'
                    ? 'text-brand font-semibold'
                    : 'text-[#1F2937]'
              "
            >
              {{ step.label }}
            </span>
            <span
              v-if="stageLogMap[step.key]"
              class="text-xs text-[#6B7280] tabular-nums"
            >
              {{ formatShortTime(stageLogMap[step.key].createdAt) }}
            </span>
          </div>
          <p
            v-if="stageLogMap[step.key]?.note"
            class="text-xs text-[#6B7280] mt-0.5 mb-0 break-words"
          >
            {{ stageLogMap[step.key].note }}
          </p>
        </div>
      </div>
    </div>

    <!-- Collapsible stage logs timeline -->
    <div v-if="stageLogs && stageLogs.length > 0" class="mt-4 pt-3 border-t border-borderWarm">
      <button
        type="button"
        class="inline-flex items-center gap-1.5 text-xs font-medium text-[#4B5563] hover:text-brand transition-colors cursor-pointer bg-transparent border-0 p-0"
        @click="showLogs = !showLogs"
      >
        <span>{{ showLogs ? '收起' : '查看' }}状态流转记录（{{ stageLogs.length }} 条）</span>
        <ChevronUp v-if="showLogs" class="w-3.5 h-3.5" />
        <ChevronDown v-else class="w-3.5 h-3.5" />
      </button>

      <div v-if="showLogs" class="mt-3 space-y-2.5 pl-2 border-l-2 border-brand-surface">
        <div
          v-for="log in stageLogs"
          :key="log.id"
          class="relative pl-3 text-xs"
        >
          <span class="absolute -left-[7px] top-1.5 w-2.5 h-2.5 rounded-full bg-brand/70 border-2 border-white" />
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div class="flex items-center gap-1.5">
              <span class="font-medium text-[#1F2937]">{{ formatLogTitle(log) }}</span>
              <n-tag v-if="log.operatorRole" size="tiny" :bordered="false" round>
                {{ getEnumLabel(USER_ROLE_LABELS, log.operatorRole, log.operatorRole) }}
              </n-tag>
            </div>
            <span class="text-[#9CA3AF] tabular-nums">{{ log.createdAt }}</span>
          </div>
          <p v-if="log.note" class="text-[#4B5563] mt-0.5 mb-0 leading-relaxed">
            {{ log.note }}
          </p>
        </div>
      </div>
    </div>
  </div>
</template>
