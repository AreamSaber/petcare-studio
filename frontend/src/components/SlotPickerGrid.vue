<script setup lang="ts">
import { computed } from 'vue'
import { Check, Clock } from 'lucide-vue-next'
import type { TimeSlot } from '@/types/models'

const props = withDefaults(
  defineProps<{
    slots: TimeSlot[]
    modelValue: string | null
    requiredSlots?: number
    loading?: boolean
  }>(),
  {
    requiredSlots: 1,
    loading: false
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: string | null]
}>()

function parseMinutes(hhmm: string): number {
  const parts = hhmm.split(':')
  const h = Number(parts[0] ?? 0)
  const m = Number(parts[1] ?? 0)
  return h * 60 + m
}

const safeRequiredSlots = computed<number>(() => Math.max(1, props.requiredSlots || 1))

const selectedStartMinutes = computed<number | null>(() => {
  if (!props.modelValue) return null
  const found = props.slots.find((s) => s.startTime === props.modelValue)
  if (!found) return null
  return parseMinutes(found.startTime)
})

function isSelectedStart(slot: TimeSlot): boolean {
  return props.modelValue === slot.startTime
}

function isContinuationSlot(slot: TimeSlot): boolean {
  if (selectedStartMinutes.value === null || safeRequiredSlots.value <= 1) {
    return false
  }
  const startMin = parseMinutes(slot.startTime)
  const spanEndMin = selectedStartMinutes.value + safeRequiredSlots.value * 30
  return startMin > selectedStartMinutes.value && startMin < spanEndMin
}

const SLOT_REASON_LABELS: Record<string, string> = {
  PET_CONFLICT: '爱宠时段冲突'
}

const SLOT_REASON_TOOLTIPS: Record<string, string> = {
  PET_CONFLICT: '该爱宠在此时段已有其他有效预约，请错峰选择其他时段'
}

function getSlotReasonLabel(reason: string | null | undefined): string {
  if (!reason) return '不可约'
  return SLOT_REASON_LABELS[reason] ?? reason
}

function getSlotReasonTooltip(reason: string | null | undefined): string {
  if (!reason) return '该时段不可预约'
  return SLOT_REASON_TOOLTIPS[reason] ?? SLOT_REASON_LABELS[reason] ?? reason
}

function handleSelect(slot: TimeSlot): void {
  if (!slot.available) return
  emit('update:modelValue', slot.startTime)
}
</script>

<template>
  <div class="w-full">
    <div class="flex flex-wrap items-center justify-between gap-2 mb-3 text-xs text-[#4B5563]">
      <div class="inline-flex items-center gap-1.5">
        <Clock class="w-3.5 h-3.5 text-brand" />
        <span>
          需连续占用
          <strong class="text-[#1F2937] tabular-nums">{{ safeRequiredSlots }}</strong>
          个时段（共
          <strong class="text-[#1F2937] tabular-nums">{{ safeRequiredSlots * 30 }}</strong>
          分钟）
        </span>
      </div>
      <div class="flex flex-wrap items-center gap-3">
        <span class="inline-flex items-center gap-1">
          <span class="w-2.5 h-2.5 rounded-sm bg-white border border-borderWarm inline-block" />
          可预约
        </span>
        <span class="inline-flex items-center gap-1">
          <span class="w-2.5 h-2.5 rounded-sm bg-brand inline-block" />
          已选开始
        </span>
        <span v-if="safeRequiredSlots > 1" class="inline-flex items-center gap-1">
          <span class="w-2.5 h-2.5 rounded-sm bg-brand-surface border border-brand/60 border-dashed inline-block" />
          连续占用
        </span>
        <span class="inline-flex items-center gap-1">
          <span class="w-2.5 h-2.5 rounded-sm bg-[#F3F4F6] border border-[#E5E7EB] inline-block" />
          不可约
        </span>
      </div>
    </div>

    <div v-if="loading" class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-2.5">
      <n-skeleton v-for="i in 8" :key="i" height="54px" :sharp="false" class="rounded-xl" />
    </div>

    <n-empty
      v-else-if="slots.length === 0"
      description="该洗护师当日暂无可排班时段"
      class="py-6"
    />

    <div v-else class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-2.5">
      <template v-for="slot in slots" :key="slot.startTime">
        <!-- Unavailable slot with reason tooltip -->
        <n-tooltip v-if="!slot.available" trigger="hover" placement="top">
          <template #trigger>
            <button
              type="button"
              disabled
              class="w-full rounded-xl px-3 py-2.5 text-left border transition-all select-none cursor-not-allowed"
              :class="
                isContinuationSlot(slot)
                  ? 'bg-brand-surface/80 border-brand/50 border-dashed text-brand'
                  : 'bg-[#F3F4F6] border-[#E5E7EB] text-[#9CA3AF]'
              "
            >
              <div class="flex items-center justify-between gap-1">
                <span class="text-sm font-semibold tabular-nums">{{ slot.startTime }}</span>
                <span
                  v-if="isContinuationSlot(slot)"
                  class="text-[10px] font-medium px-1.5 py-0.5 rounded-full bg-brand/10 text-brand"
                >
                  连续占用
                </span>
                <span v-else class="text-[11px] truncate max-w-[74px]">
                  {{ getSlotReasonLabel(slot.reason) }}
                </span>
              </div>
              <div class="text-[11px] mt-0.5 tabular-nums opacity-80">
                至 {{ slot.endTime }}
              </div>
            </button>
          </template>
          <span>{{ getSlotReasonTooltip(slot.reason) }}</span>
        </n-tooltip>

        <!-- Available slot -->
        <button
          v-else
          type="button"
          class="w-full rounded-xl px-3 py-2.5 text-left border transition-all cursor-pointer select-none focus:outline-none"
          :class="
            isSelectedStart(slot)
              ? 'bg-brand border-brand text-white shadow-sm ring-2 ring-brand/25'
              : isContinuationSlot(slot)
                ? 'bg-brand-surface border-brand/60 border-dashed text-brand hover:border-brand'
                : 'bg-white border-borderWarm text-[#1F2937] hover:border-brand hover:bg-brand-surface/40'
          "
          @click="handleSelect(slot)"
        >
          <div class="flex items-center justify-between gap-1">
            <span class="text-sm font-semibold tabular-nums">{{ slot.startTime }}</span>
            <span
              v-if="isSelectedStart(slot)"
              class="inline-flex items-center justify-center w-4 h-4 rounded-full bg-white/20"
            >
              <Check class="w-3 h-3 text-white" />
            </span>
            <span
              v-else-if="isContinuationSlot(slot)"
              class="text-[10px] font-medium px-1.5 py-0.5 rounded-full bg-brand/15 text-brand"
            >
              连续占用
            </span>
            <span v-else class="text-[11px] text-brand font-medium">可约</span>
          </div>
          <div
            class="text-[11px] mt-0.5 tabular-nums"
            :class="isSelectedStart(slot) ? 'text-white/85' : 'text-[#6B7280]'"
          >
            预计 {{ slot.startTime }}–{{ slot.endTime }}
          </div>
        </button>
      </template>
    </div>
  </div>
</template>
