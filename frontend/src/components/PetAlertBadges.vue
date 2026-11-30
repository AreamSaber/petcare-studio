<script setup lang="ts">
import { computed } from 'vue'
import { AlertCircle, AlertTriangle, Info, X } from 'lucide-vue-next'
import {
  ALERT_SEVERITY_LABELS,
  ALERT_SEVERITY_PRIORITY,
  type AlertSeverity
} from '@/types/enums'
import type { AlertTagSnapshot } from '@/types/models'

export type AlertBadgeItem = Pick<AlertTagSnapshot, 'tagName' | 'severity' | 'description'> & {
  id?: number
}

const props = withDefaults(
  defineProps<{
    tags?: AlertBadgeItem[] | null
    size?: 'small' | 'medium'
    maxDisplay?: number
    closable?: boolean
  }>(),
  {
    tags: () => [],
    size: 'medium',
    maxDisplay: undefined,
    closable: false
  }
)

const emit = defineEmits<{
  remove: [tag: AlertBadgeItem]
}>()

function normalizeSeverity(severity: string | undefined): AlertSeverity {
  const upper = (severity || 'LOW').toUpperCase()
  if (upper === 'HIGH' || upper === 'MEDIUM' || upper === 'LOW') {
    return upper
  }
  return 'LOW'
}

const sortedTags = computed<AlertBadgeItem[]>(() => {
  const list = props.tags ?? []
  return [...list].sort((a, b) => {
    const pa = ALERT_SEVERITY_PRIORITY[normalizeSeverity(a.severity)] ?? 99
    const pb = ALERT_SEVERITY_PRIORITY[normalizeSeverity(b.severity)] ?? 99
    return pa - pb
  })
})

const visibleTags = computed<AlertBadgeItem[]>(() => {
  if (!props.maxDisplay || props.maxDisplay <= 0) {
    return sortedTags.value
  }
  return sortedTags.value.slice(0, props.maxDisplay)
})

const hiddenTags = computed<AlertBadgeItem[]>(() => {
  if (!props.maxDisplay || props.maxDisplay <= 0) {
    return []
  }
  return sortedTags.value.slice(props.maxDisplay)
})

function pillClass(severity: string): string {
  const level = normalizeSeverity(severity)
  const sizeClass =
    props.size === 'small' ? 'px-2 py-0.5 text-xs gap-1' : 'px-2.5 py-1 text-xs gap-1.5'

  if (level === 'HIGH') {
    return `${sizeClass} bg-[#FEF1EE] text-[#C94B2F] border border-[#F8C8BC] font-semibold`
  }
  if (level === 'MEDIUM') {
    return `${sizeClass} bg-[#FFFBEB] text-[#B45309] border border-[#FDE68A] font-medium`
  }
  return `${sizeClass} bg-[#EFF6FF] text-[#1D4ED8] border border-[#BFDBFE] font-medium`
}

function severityLabel(severity: string): string {
  return ALERT_SEVERITY_LABELS[normalizeSeverity(severity)]
}
</script>

<template>
  <div v-if="sortedTags.length > 0" class="flex flex-wrap items-center gap-1.5">
    <n-tooltip
      v-for="(tag, idx) in visibleTags"
      :key="tag.id ?? `${tag.tagName}-${idx}`"
      trigger="hover"
      placement="top"
    >
      <template #trigger>
        <span
          class="inline-flex items-center rounded-full leading-none transition-colors select-none"
          :class="pillClass(tag.severity)"
        >
          <AlertTriangle
            v-if="normalizeSeverity(tag.severity) === 'HIGH'"
            class="shrink-0"
            :class="size === 'small' ? 'w-3 h-3' : 'w-3.5 h-3.5'"
          />
          <AlertCircle
            v-else-if="normalizeSeverity(tag.severity) === 'MEDIUM'"
            class="shrink-0"
            :class="size === 'small' ? 'w-3 h-3' : 'w-3.5 h-3.5'"
          />
          <Info
            v-else
            class="shrink-0"
            :class="size === 'small' ? 'w-3 h-3' : 'w-3.5 h-3.5'"
          />
          <span>{{ tag.tagName }}</span>
          <button
            v-if="closable"
            type="button"
            class="ml-0.5 inline-flex items-center justify-center rounded-full p-0.5 hover:bg-black/10 transition-colors cursor-pointer bg-transparent border-0 text-current"
            aria-label="删除禁忌标签"
            @click.stop="emit('remove', tag)"
          >
            <X class="w-3 h-3" />
          </button>
        </span>
      </template>
      <div class="max-w-[240px]">
        <div class="font-semibold text-xs mb-0.5">
          {{ severityLabel(tag.severity) }} · {{ tag.tagName }}
        </div>
        <div class="text-xs opacity-90 leading-relaxed">
          {{ tag.description || '洗护接待与健康初检时请重点关注该项提示。' }}
        </div>
      </div>
    </n-tooltip>

    <n-tooltip v-if="hiddenTags.length > 0" trigger="hover" placement="top">
      <template #trigger>
        <span
          class="inline-flex items-center rounded-full bg-[#F3F4F6] text-[#4B5563] border border-[#E5E7EB] font-medium select-none"
          :class="size === 'small' ? 'px-2 py-0.5 text-xs' : 'px-2.5 py-1 text-xs'"
        >
          +{{ hiddenTags.length }}
        </span>
      </template>
      <div class="space-y-1 max-w-[240px]">
        <div
          v-for="(item, idx) in hiddenTags"
          :key="item.id ?? `more-${item.tagName}-${idx}`"
          class="text-xs"
        >
          <span class="font-semibold">[{{ severityLabel(item.severity) }}] {{ item.tagName }}</span>
          <span v-if="item.description" class="opacity-85">：{{ item.description }}</span>
        </div>
      </div>
    </n-tooltip>
  </div>
</template>
