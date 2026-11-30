import { ref } from 'vue'
import { defineStore } from 'pinia'
import type { QuoteData } from '@/types/models'

export const useBookingStore = defineStore('booking', () => {
  const petId = ref<number | null>(null)
  const packageServiceId = ref<number | null>(null)
  const addonServiceIds = ref<number[]>([])
  const quote = ref<QuoteData | null>(null)
  const selectedDate = ref<string>('')
  const selectedGroomerId = ref<number | null>(null)
  const selectedStartTime = ref<string | null>(null)
  const ownerRemark = ref<string>('')

  function resetScheduleSelection(): void {
    selectedGroomerId.value = null
    selectedStartTime.value = null
  }

  function setInitialSelection(opts: {
    petId?: number | null
    packageServiceId?: number | null
    groomerId?: number | null
  }): void {
    if (opts.petId !== undefined) {
      petId.value = opts.petId
    }
    if (opts.packageServiceId !== undefined) {
      packageServiceId.value = opts.packageServiceId
    }
    if (opts.groomerId !== undefined) {
      selectedGroomerId.value = opts.groomerId
    }
  }

  function reset(): void {
    petId.value = null
    packageServiceId.value = null
    addonServiceIds.value = []
    quote.value = null
    selectedDate.value = ''
    selectedGroomerId.value = null
    selectedStartTime.value = null
    ownerRemark.value = ''
  }

  return {
    petId,
    packageServiceId,
    addonServiceIds,
    quote,
    selectedDate,
    selectedGroomerId,
    selectedStartTime,
    ownerRemark,
    resetScheduleSelection,
    setInitialSelection,
    reset
  }
})
