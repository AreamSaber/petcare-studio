<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { useMessage } from 'naive-ui'
import {
  Calendar,
  CalendarClock,
  Cat,
  Check,
  CheckCircle2,
  Clock,
  Dog,
  PawPrint,
  Plus,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Sparkles,
  Star,
  User
} from 'lucide-vue-next'
import { listMyPetsApi } from '@/api/pet'
import { listPublicServicesApi } from '@/api/public'
import {
  createAppointmentApi,
  getAvailableSlotsApi,
  quoteAppointmentApi
} from '@/api/appointment'
import { useBookingStore } from '@/stores/booking'
import { useNotificationStore } from '@/stores/notification'
import { ApiError, ERROR_CODES } from '@/types/api'
import {
  COAT_TYPE_LABELS,
  PET_SIZE_SHORT_LABELS,
  PET_SPECIES_LABELS,
  getEnumLabel
} from '@/types/enums'
import type {
  AvailableSlotsData,
  GroomerSlots,
  Pet,
  PublicService,
  QuoteData,
  ServicePricing,
  TimeSlot
} from '@/types/models'
import PetAlertBadges from '@/components/PetAlertBadges.vue'
import SlotPickerGrid from '@/components/SlotPickerGrid.vue'

interface DateChip {
  date: string
  dayLabel: string
  mmdd: string
  isToday: boolean
}

interface MatchedServiceItem {
  service: PublicService
  pricing: ServicePricing
}

const WEEKDAY_NAMES = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']

const route = useRoute()
const router = useRouter()
const message = useMessage()
const bookingStore = useBookingStore()
const notificationStore = useNotificationStore()

const initLoading = ref<boolean>(true)
const pets = ref<Pet[]>([])
const allServices = ref<PublicService[]>([])

const selectedPetId = ref<number | null>(null)
const selectedPackageId = ref<number | null>(null)
const selectedAddonIds = ref<number[]>([])
const pendingPresetPackageId = ref<number | null>(null)
const pendingPresetAddonIds = ref<number[]>([])
const selectedDate = ref<string>(dayjs().format('YYYY-MM-DD'))
const selectedGroomerId = ref<number | null>(null)
const selectedStartTime = ref<string | null>(null)
const ownerRemark = ref<string>('')

const quoteLoading = ref<boolean>(false)
const quoteData = ref<QuoteData | null>(null)

const slotsLoading = ref<boolean>(false)
const availableSlotsData = ref<AvailableSlotsData | null>(null)
const submitting = ref<boolean>(false)

let quoteRequestSeq = 0
let slotsRequestSeq = 0

const dateChips = computed<DateChip[]>(() => {
  const today = dayjs().startOf('day')
  const list: DateChip[] = []
  for (let i = 0; i <= 14; i++) {
    const d = today.add(i, 'day')
    const dayLabel = i === 0 ? '今天' : i === 1 ? '明天' : WEEKDAY_NAMES[d.day()]
    list.push({
      date: d.format('YYYY-MM-DD'),
      dayLabel,
      mmdd: d.format('MM-DD'),
      isToday: i === 0
    })
  }
  return list
})

const selectedPet = computed<Pet | null>(() => {
  if (selectedPetId.value === null) return null
  return pets.value.find((p) => p.id === selectedPetId.value) ?? null
})

function findMatchedPricing(service: PublicService, pet: Pet): ServicePricing | null {
  if (service.applicableSpecies !== 'ALL' && service.applicableSpecies !== pet.species) {
    return null
  }
  const pricings = service.pricings ?? []
  return (
    pricings.find(
      (p) =>
        p.enabled === 1 &&
        p.species === pet.species &&
        p.sizeLevel === pet.sizeLevel &&
        p.coatType === pet.coatType
    ) ?? null
  )
}

const matchedPackages = computed<MatchedServiceItem[]>(() => {
  if (!selectedPet.value) return []
  const pet = selectedPet.value
  const result: MatchedServiceItem[] = []
  for (const service of allServices.value) {
    if (service.itemType !== 'PACKAGE') continue
    const pricing = findMatchedPricing(service, pet)
    if (pricing) {
      result.push({ service, pricing })
    }
  }
  return result
})

const matchedAddons = computed<MatchedServiceItem[]>(() => {
  if (!selectedPet.value) return []
  const pet = selectedPet.value
  const result: MatchedServiceItem[] = []
  for (const service of allServices.value) {
    if (service.itemType !== 'ADDON') continue
    const pricing = findMatchedPricing(service, pet)
    if (pricing) {
      result.push({ service, pricing })
    }
  }
  return result
})

const selectedGroomer = computed<GroomerSlots | null>(() => {
  const list = availableSlotsData.value?.groomers ?? []
  if (list.length === 0) return null
  if (selectedGroomerId.value !== null) {
    const exact = list.find((g) => g.groomerId === selectedGroomerId.value)
    if (exact) return exact
  }
  return null
})

const selectedSlot = computed<TimeSlot | null>(() => {
  if (!selectedGroomer.value || !selectedStartTime.value) return null
  return (
    selectedGroomer.value.slots.find((s) => s.startTime === selectedStartTime.value) ?? null
  )
})

const currentCompletedStep = computed<number>(() => {
  if (!selectedPet.value) return 1
  if (!selectedPackageId.value || !quoteData.value) return 2
  if (!selectedGroomer.value || !selectedStartTime.value) return 3
  return 4
})

const canSubmit = computed<boolean>(() => {
  return Boolean(
    selectedPet.value &&
      selectedPackageId.value &&
      quoteData.value &&
      selectedDate.value &&
      selectedGroomer.value &&
      selectedStartTime.value &&
      !quoteLoading.value &&
      !slotsLoading.value
  )
})

function formatPrice(val: number | null | undefined): string {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return '0.00'
  return Number(val).toFixed(2)
}

function countAvailableSlots(groomer: GroomerSlots): number {
  return groomer.slots.filter((s) => s.available).length
}

function applyPresetServicesForPet(
  pet: Pet,
  presetPkgId: number | null,
  presetAddonIds: number[]
): void {
  const validPkgIds = new Set(
    allServices.value
      .filter((s) => s.itemType === 'PACKAGE' && findMatchedPricing(s, pet) !== null)
      .map((s) => s.id)
  )
  const validAddonIds = new Set(
    allServices.value
      .filter((s) => s.itemType === 'ADDON' && findMatchedPricing(s, pet) !== null)
      .map((s) => s.id)
  )

  const incompatibleNames: string[] = []

  if (presetPkgId !== null) {
    if (validPkgIds.has(presetPkgId)) {
      selectedPackageId.value = presetPkgId
      bookingStore.packageServiceId = presetPkgId
    } else {
      const pkg = allServices.value.find((s) => s.id === presetPkgId)
      if (pkg) {
        incompatibleNames.push(pkg.name)
      }
      selectedPackageId.value = null
      bookingStore.packageServiceId = null
    }
  }

  if (presetAddonIds.length > 0) {
    const matchedAddonsList: number[] = []
    for (const id of presetAddonIds) {
      if (validAddonIds.has(id)) {
        if (!matchedAddonsList.includes(id)) {
          matchedAddonsList.push(id)
        }
      } else {
        const addon = allServices.value.find((s) => s.id === id)
        if (addon) {
          incompatibleNames.push(addon.name)
        }
      }
    }
    selectedAddonIds.value = matchedAddonsList
    bookingStore.addonServiceIds = [...matchedAddonsList]
  }

  if (incompatibleNames.length > 0) {
    message.info(
      `预选服务「${incompatibleNames.join('、')}」暂不适配「${pet.name}」，已为您自动过滤`
    )
  }
}

function selectPet(pet: Pet): void {
  if (selectedPetId.value === pet.id) return
  selectedPetId.value = pet.id
  bookingStore.petId = pet.id
  selectedStartTime.value = null
  bookingStore.selectedStartTime = null

  // Restore deferred pre-selected package/addons for multi-pet owners on first pet selection
  if (pendingPresetPackageId.value !== null || pendingPresetAddonIds.value.length > 0) {
    const presetPkgId = pendingPresetPackageId.value
    const presetAddons = [...pendingPresetAddonIds.value]
    pendingPresetPackageId.value = null
    pendingPresetAddonIds.value = []
    applyPresetServicesForPet(pet, presetPkgId, presetAddons)
    return
  }

  // Keep package/addons only if compatible with the new pet
  const validPkgIds = new Set(
    allServices.value
      .filter((s) => s.itemType === 'PACKAGE' && findMatchedPricing(s, pet) !== null)
      .map((s) => s.id)
  )
  const validAddonIds = new Set(
    allServices.value
      .filter((s) => s.itemType === 'ADDON' && findMatchedPricing(s, pet) !== null)
      .map((s) => s.id)
  )

  if (selectedPackageId.value !== null && !validPkgIds.has(selectedPackageId.value)) {
    selectedPackageId.value = null
    bookingStore.packageServiceId = null
  }
  selectedAddonIds.value = selectedAddonIds.value.filter((id) => validAddonIds.has(id))
  bookingStore.addonServiceIds = [...selectedAddonIds.value]
}

function selectPackage(serviceId: number): void {
  selectedPackageId.value = serviceId
  bookingStore.packageServiceId = serviceId
}

function toggleAddon(serviceId: number): void {
  const exists = selectedAddonIds.value.includes(serviceId)
  if (exists) {
    selectedAddonIds.value = selectedAddonIds.value.filter((id) => id !== serviceId)
  } else {
    selectedAddonIds.value = [...selectedAddonIds.value, serviceId]
  }
  bookingStore.addonServiceIds = [...selectedAddonIds.value]
}

function selectDateChip(date: string): void {
  if (selectedDate.value === date) return
  selectedDate.value = date
  bookingStore.selectedDate = date
  selectedStartTime.value = null
  bookingStore.selectedStartTime = null
}

function selectGroomerCard(groomerId: number): void {
  if (selectedGroomerId.value === groomerId) return
  selectedGroomerId.value = groomerId
  bookingStore.selectedGroomerId = groomerId
  selectedStartTime.value = null
  bookingStore.selectedStartTime = null
}

async function fetchQuote(): Promise<void> {
  if (selectedPetId.value === null || selectedPackageId.value === null) {
    quoteData.value = null
    bookingStore.quote = null
    availableSlotsData.value = null
    selectedStartTime.value = null
    return
  }

  const seq = ++quoteRequestSeq
  quoteLoading.value = true
  try {
    const res = await quoteAppointmentApi({
      petId: selectedPetId.value,
      packageServiceId: selectedPackageId.value,
      addonServiceIds: selectedAddonIds.value
    })
    if (seq !== quoteRequestSeq) return
    const prevDuration = quoteData.value?.totalDurationMinutes
    quoteData.value = res
    bookingStore.quote = res
    if (prevDuration !== res.totalDurationMinutes) {
      selectedStartTime.value = null
      bookingStore.selectedStartTime = null
    }
    await fetchAvailableSlots()
  } catch {
    if (seq !== quoteRequestSeq) return
    quoteData.value = null
    bookingStore.quote = null
    availableSlotsData.value = null
  } finally {
    if (seq === quoteRequestSeq) {
      quoteLoading.value = false
    }
  }
}

async function fetchAvailableSlots(): Promise<void> {
  if (
    selectedPetId.value === null ||
    !quoteData.value ||
    !quoteData.value.totalDurationMinutes ||
    !selectedDate.value
  ) {
    availableSlotsData.value = null
    return
  }

  const seq = ++slotsRequestSeq
  slotsLoading.value = true
  try {
    const res = await getAvailableSlotsApi({
      date: selectedDate.value,
      petId: selectedPetId.value,
      durationMinutes: quoteData.value.totalDurationMinutes
    })
    if (seq !== slotsRequestSeq) return
    availableSlotsData.value = res

    const groomers = res.groomers ?? []
    if (groomers.length === 0) {
      selectedGroomerId.value = null
      selectedStartTime.value = null
      return
    }

    const preferredId = selectedGroomerId.value ?? bookingStore.selectedGroomerId
    const foundPreferred = preferredId !== null
      ? groomers.find((g) => g.groomerId === preferredId)
      : undefined

    if (foundPreferred) {
      selectedGroomerId.value = foundPreferred.groomerId
    } else {
      const firstWithSlot = groomers.find((g) => g.slots.some((s) => s.available))
      selectedGroomerId.value = (firstWithSlot ?? groomers[0]).groomerId
    }
    bookingStore.selectedGroomerId = selectedGroomerId.value

    // Clear startTime if no longer available on the chosen groomer
    const activeGroomer = groomers.find((g) => g.groomerId === selectedGroomerId.value)
    if (selectedStartTime.value && activeGroomer) {
      const stillValid = activeGroomer.slots.some(
        (s) => s.startTime === selectedStartTime.value && s.available
      )
      if (!stillValid) {
        selectedStartTime.value = null
        bookingStore.selectedStartTime = null
      }
    }
  } catch {
    if (seq !== slotsRequestSeq) return
    availableSlotsData.value = null
  } finally {
    if (seq === slotsRequestSeq) {
      slotsLoading.value = false
    }
  }
}

async function handleSubmitAppointment(): Promise<void> {
  if (
    !selectedPet.value ||
    selectedPackageId.value === null ||
    !selectedGroomer.value ||
    !selectedStartTime.value ||
    !selectedDate.value
  ) {
    message.warning('请完整选择爱宠、洗护套餐、洗护师与预约时段')
    return
  }

  submitting.value = true
  try {
    const created = await createAppointmentApi(
      {
        petId: selectedPet.value.id,
        groomerId: selectedGroomer.value.groomerId,
        appointmentDate: selectedDate.value,
        startTime: selectedStartTime.value,
        packageServiceId: selectedPackageId.value,
        addonServiceIds: selectedAddonIds.value,
        ownerRemark: ownerRemark.value.trim() || null
      },
      { silentError: true }
    )
    bookingStore.reset()
    await notificationStore.refreshUnread()
    message.success('预约提交成功，请在 15 分钟内完成支付以锁定核销码')
    router.push(`/appointments/${created.id}`)
  } catch (err) {
    if (err instanceof ApiError && err.code === ERROR_CODES.APPT_SLOT_CONFLICT) {
      selectedStartTime.value = null
      bookingStore.selectedStartTime = null
      message.warning('该时段刚被其他用户抢占，已为您刷新最新可用时段')
      await fetchAvailableSlots()
    } else if (err instanceof ApiError) {
      message.error(err.message)
    } else {
      message.error('提交预约失败，请稍后重试')
    }
  } finally {
    submitting.value = false
  }
}

watch([selectedPetId, selectedPackageId, selectedAddonIds], () => {
  if (initLoading.value) return
  fetchQuote()
})

watch(selectedDate, () => {
  if (initLoading.value) return
  if (quoteData.value) {
    fetchAvailableSlots()
  }
})

watch(selectedStartTime, (val) => {
  bookingStore.selectedStartTime = val
})

watch(ownerRemark, (val) => {
  bookingStore.ownerRemark = val
})

onMounted(async () => {
  initLoading.value = true
  try {
    const [petList, servicesRes] = await Promise.all([
      listMyPetsApi(),
      listPublicServicesApi()
    ])
    pets.value = petList
    allServices.value = servicesRes.services ?? []

    // Honor pre-selection: explicit route query takes precedence over residual bookingStore state
    const parseQueryId = (val: unknown): number | null => {
      if (val === undefined || val === null || val === '') return null
      const num = Number(Array.isArray(val) ? val[0] : val)
      return Number.isInteger(num) && num > 0 ? num : null
    }

    const queryPetId = parseQueryId(route.query.petId)
    const queryServiceId = parseQueryId(route.query.serviceId)
    const queryGroomerId = parseQueryId(route.query.groomerId)

    const initPetId = queryPetId ?? bookingStore.petId
    const rawInitPkgId = queryServiceId ?? bookingStore.packageServiceId
    const initPkgId = rawInitPkgId && !Number.isNaN(rawInitPkgId) ? rawInitPkgId : null
    const initAddonIds = [...bookingStore.addonServiceIds]
    const initGroomerId = queryGroomerId ?? bookingStore.selectedGroomerId

    if (initGroomerId && !Number.isNaN(initGroomerId)) {
      selectedGroomerId.value = initGroomerId
      bookingStore.selectedGroomerId = initGroomerId
    }

    if (bookingStore.selectedDate && dateChips.value.some((d) => d.date === bookingStore.selectedDate)) {
      selectedDate.value = bookingStore.selectedDate
    }

    if (bookingStore.ownerRemark) {
      ownerRemark.value = bookingStore.ownerRemark
    }

    const matchedInitPet =
      initPetId !== null ? petList.find((p) => p.id === initPetId) ?? null : null
    const presetPkgService =
      initPkgId !== null ? allServices.value.find((s) => s.id === initPkgId) ?? null : null

    // Multi-pet cross-species guard: if a preset main package is carried and initPetId only comes
    // from stale bookingStore (not URL query), do not auto-select an incompatible pet.
    const isStaleIncompatibleStorePet =
      petList.length > 1 &&
      queryPetId === null &&
      matchedInitPet !== null &&
      presetPkgService !== null &&
      presetPkgService.applicableSpecies !== 'ALL' &&
      presetPkgService.applicableSpecies !== matchedInitPet.species

    if (isStaleIncompatibleStorePet) {
      selectedPetId.value = null
      bookingStore.petId = null
    } else if (matchedInitPet) {
      selectedPetId.value = matchedInitPet.id
      bookingStore.petId = matchedInitPet.id
    } else if (petList.length === 1) {
      selectedPetId.value = petList[0].id
      bookingStore.petId = petList[0].id
    } else {
      selectedPetId.value = null
      bookingStore.petId = null
    }

    const activePet = selectedPet.value
    if (activePet) {
      if (initPkgId !== null || initAddonIds.length > 0) {
        applyPresetServicesForPet(activePet, initPkgId, initAddonIds)
      }
    } else if (initPkgId !== null || initAddonIds.length > 0) {
      // Multi-pet owner hasn't picked a pet yet: hold pre-selected services until selectPet()
      pendingPresetPackageId.value = initPkgId
      pendingPresetAddonIds.value = initAddonIds
    }
  } catch {
    // Handled by interceptor
  } finally {
    initLoading.value = false
  }

  if (selectedPetId.value !== null && selectedPackageId.value !== null) {
    await fetchQuote()
  }
})
</script>

<template>
  <div class="space-y-6">
    <!-- Top Header + 4-Step Progress Strip -->
    <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
      <div class="flex flex-col md:flex-row md:items-center justify-between gap-4">
        <div>
          <div class="inline-flex items-center gap-1.5 text-xs font-semibold text-brand bg-brand-surface px-3 py-1 rounded-full mb-2">
            <CalendarClock class="w-3.5 h-3.5" />
            <span>30 分钟精准时段排班预约</span>
          </div>
          <h1 class="text-xl sm:text-2xl font-bold text-[#1F2937] m-0">在线洗护预约</h1>
          <p class="text-sm text-[#6B7280] mt-1 mb-0">
            按爱宠体型与毛长自动匹配阶梯计价，智能锁定连续空闲时段并同步健康禁忌标签。
          </p>
        </div>

        <!-- 4-Step Indicator Pills -->
        <div class="grid grid-cols-2 sm:grid-cols-4 gap-2 shrink-0">
          <div
            v-for="step in [
              { num: 1, title: '选择爱宠' },
              { num: 2, title: '套餐加项' },
              { num: 3, title: '选师选时' },
              { num: 4, title: '确认提交' }
            ]"
            :key="step.num"
            class="flex items-center gap-2 px-3 py-2 rounded-xl border text-xs transition-colors"
            :class="
              currentCompletedStep > step.num
                ? 'bg-brand-surface/70 border-brand/30 text-brand font-semibold'
                : currentCompletedStep === step.num
                  ? 'bg-brand text-white border-brand font-semibold shadow-sm'
                  : 'bg-[#FAF9F6] border-borderWarm text-[#9CA3AF]'
            "
          >
            <span
              class="w-5 h-5 rounded-full flex items-center justify-center text-[11px] font-bold shrink-0 tabular-nums"
              :class="
                currentCompletedStep > step.num
                  ? 'bg-brand text-white'
                  : currentCompletedStep === step.num
                    ? 'bg-white/25 text-white'
                    : 'bg-white border border-borderWarm text-[#9CA3AF]'
              "
            >
              <Check v-if="currentCompletedStep > step.num" class="w-3 h-3" />
              <template v-else>{{ step.num }}</template>
            </span>
            <span class="whitespace-nowrap">{{ step.title }}</span>
          </div>
        </div>
      </div>
    </section>

    <!-- Initial Loading -->
    <div v-if="initLoading" class="grid grid-cols-1 lg:grid-cols-12 gap-6">
      <div class="lg:col-span-8 space-y-5">
        <n-skeleton height="180px" :sharp="false" class="rounded-2xl" />
        <n-skeleton height="220px" :sharp="false" class="rounded-2xl" />
      </div>
      <div class="lg:col-span-4">
        <n-skeleton height="320px" :sharp="false" class="rounded-2xl" />
      </div>
    </div>

    <!-- Empty State: User has 0 pets -->
    <section
      v-else-if="pets.length === 0"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft px-6 py-14 text-center"
    >
      <div class="w-16 h-16 rounded-2xl bg-brand-surface text-brand mx-auto flex items-center justify-center mb-4">
        <PawPrint class="w-8 h-8" />
      </div>
      <h2 class="text-lg font-bold text-[#1F2937] m-0">预约前请先建立爱宠档案</h2>
      <p class="text-sm text-[#6B7280] mt-2 mb-6 max-w-md mx-auto leading-relaxed">
        我们需要了解爱宠的物种、体型、毛长以及洗护禁忌标签，才能为您精准计算阶梯价格并匹配擅长对应物种的洗护师。
      </p>
      <n-button type="primary" size="large" @click="router.push('/pets')">
        <template #icon>
          <Plus class="w-4 h-4" />
        </template>
        先添加宠物档案
      </n-button>
    </section>

    <!-- Main 12-Col Responsive Booking Layout -->
    <div v-else class="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      <!-- Left 8 Columns: 4-Step Wizard -->
      <div class="lg:col-span-8 min-w-0 space-y-6">
        <!-- STEP 1: Select Pet -->
        <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
          <div class="flex items-center justify-between gap-2 mb-4">
            <div class="flex items-center gap-2.5">
              <span class="w-7 h-7 rounded-full bg-brand text-white text-xs font-bold flex items-center justify-center shrink-0">
                1
              </span>
              <div>
                <h2 class="text-base font-bold text-[#1F2937] m-0">选择本次洗护的爱宠</h2>
                <p class="text-xs text-[#6B7280] m-0 mt-0.5">
                  系统将按所选爱宠的体型与毛发长度自动匹配对应定价
                </p>
              </div>
            </div>

            <n-button size="tiny" quaternary type="primary" @click="router.push('/pets')">
              管理宠物档案
            </n-button>
          </div>

          <div class="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <button
              v-for="pet in pets"
              :key="pet.id"
              type="button"
              class="text-left rounded-2xl border p-4 transition-all cursor-pointer flex flex-col gap-2.5 focus:outline-none"
              :class="
                selectedPetId === pet.id
                  ? 'border-brand bg-brand-surface/35 ring-2 ring-brand/20'
                  : 'border-borderWarm bg-white hover:border-brand/50 hover:bg-[#FAF9F6]/60'
              "
              @click="selectPet(pet)"
            >
              <div class="flex items-start justify-between gap-2.5">
                <div class="flex items-center gap-3 min-w-0">
                  <div
                    v-if="pet.avatarUrl"
                    class="w-12 h-12 rounded-xl overflow-hidden border border-borderWarm shrink-0 bg-[#FAF9F6]"
                  >
                    <img :src="pet.avatarUrl" :alt="pet.name" class="w-full h-full object-cover" />
                  </div>
                  <div
                    v-else
                    class="w-12 h-12 rounded-xl shrink-0 flex flex-col items-center justify-center"
                    :class="
                      pet.species === 'DOG'
                        ? 'bg-brand-surface text-brand'
                        : 'bg-apricot-surface text-[#D97706]'
                    "
                  >
                    <Dog v-if="pet.species === 'DOG'" class="w-4 h-4" />
                    <Cat v-else class="w-4 h-4" />
                    <span class="text-[10px] font-bold leading-none mt-0.5">{{ pet.name.slice(0, 1) }}</span>
                  </div>

                  <div class="min-w-0">
                    <div class="flex items-center gap-1.5">
                      <span class="text-sm font-bold text-[#1F2937] truncate">{{ pet.name }}</span>
                      <n-tag
                        size="tiny"
                        round
                        :bordered="false"
                        :type="pet.species === 'DOG' ? 'success' : 'warning'"
                      >
                        {{ getEnumLabel(PET_SPECIES_LABELS, pet.species) }}
                      </n-tag>
                    </div>
                    <div class="text-xs text-[#6B7280] mt-0.5 truncate">
                      {{ pet.breed }} ·
                      {{ getEnumLabel(PET_SIZE_SHORT_LABELS, pet.sizeLevel) }} ·
                      {{ getEnumLabel(COAT_TYPE_LABELS, pet.coatType) }} ·
                      <span class="tabular-nums">{{ Number(pet.weightKg).toFixed(1) }}kg</span>
                    </div>
                  </div>
                </div>

                <span
                  class="w-5 h-5 rounded-full flex items-center justify-center shrink-0 transition-colors"
                  :class="
                    selectedPetId === pet.id
                      ? 'bg-brand text-white'
                      : 'border border-borderWarm bg-white'
                  "
                >
                  <Check v-if="selectedPetId === pet.id" class="w-3 h-3" />
                </span>
              </div>

              <div v-if="pet.alertTags && pet.alertTags.length > 0">
                <PetAlertBadges :tags="pet.alertTags" size="small" :max-display="3" />
              </div>
            </button>
          </div>
        </section>

        <!-- STEP 2: Select Main Package & Optional Addons -->
        <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
          <div class="flex flex-wrap items-center justify-between gap-2 mb-4">
            <div class="flex items-center gap-2.5">
              <span
                class="w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center shrink-0"
                :class="selectedPet ? 'bg-brand text-white' : 'bg-[#F3F4F6] text-[#9CA3AF]'"
              >
                2
              </span>
              <div>
                <h2 class="text-base font-bold text-[#1F2937] m-0">选择主洗护套餐与可选加项</h2>
                <p class="text-xs text-[#6B7280] m-0 mt-0.5">
                  <template v-if="selectedPet">
                    当前已按「{{ selectedPet.name }}：{{
                      getEnumLabel(PET_SPECIES_LABELS, selectedPet.species)
                    }} / {{ getEnumLabel(PET_SIZE_SHORT_LABELS, selectedPet.sizeLevel) }} /
                    {{ getEnumLabel(COAT_TYPE_LABELS, selectedPet.coatType) }}」精准报价
                  </template>
                  <template v-else>请先在第 1 步选择需要洗护的爱宠</template>
                </p>
              </div>
            </div>
          </div>

          <div
            v-if="!selectedPet"
            class="rounded-2xl bg-[#FAF9F6] border border-dashed border-borderWarm py-8 text-center text-sm text-[#9CA3AF]"
          >
            请先选择爱宠以展示适配的洗护套餐与阶梯价格
          </div>

          <div v-else class="space-y-5">
            <!-- Main Packages (Single Select) -->
            <div>
              <div class="flex items-center justify-between mb-2.5">
                <span class="text-xs font-semibold text-[#374151]">主洗护套餐（必选 1 项）</span>
                <span class="text-[11px] text-[#9CA3AF] tabular-nums">
                  共 {{ matchedPackages.length }} 款适用套餐
                </span>
              </div>

              <n-empty
                v-if="matchedPackages.length === 0"
                description="暂无适配当前宠物体型/毛长的主洗护套餐，请联系门店配置定价"
                class="py-6"
              />

              <div v-else class="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                <button
                  v-for="{ service, pricing } in matchedPackages"
                  :key="service.id"
                  type="button"
                  class="text-left rounded-2xl border p-4 transition-all cursor-pointer flex flex-col justify-between gap-3 focus:outline-none"
                  :class="
                    selectedPackageId === service.id
                      ? 'border-brand bg-brand-surface/35 ring-2 ring-brand/20'
                      : 'border-borderWarm bg-white hover:border-brand/50'
                  "
                  @click="selectPackage(service.id)"
                >
                  <div>
                    <div class="flex items-start justify-between gap-2">
                      <div class="min-w-0">
                        <div class="flex flex-wrap items-center gap-1.5 mb-1">
                          <n-tag size="tiny" round :bordered="false" type="success">
                            {{ service.categoryName || '主套餐' }}
                          </n-tag>
                          <span
                            v-if="service.isFeatured === 1"
                            class="inline-flex items-center gap-0.5 text-[10px] font-semibold px-1.5 py-0.5 rounded-full bg-apricot-surface text-[#C26525]"
                          >
                            <Sparkles class="w-2.5 h-2.5" />
                            热门
                          </span>
                        </div>
                        <div class="text-sm font-bold text-[#1F2937] break-words">
                          {{ service.name }}
                        </div>
                      </div>
                      <span
                        class="w-5 h-5 rounded-full flex items-center justify-center shrink-0 mt-0.5"
                        :class="
                          selectedPackageId === service.id
                            ? 'bg-brand text-white'
                            : 'border border-borderWarm bg-white'
                        "
                      >
                        <Check v-if="selectedPackageId === service.id" class="w-3 h-3" />
                      </span>
                    </div>

                    <p v-if="service.summary" class="text-xs text-[#6B7280] mt-1.5 mb-0 line-clamp-2 leading-relaxed">
                      {{ service.summary }}
                    </p>

                    <div
                      v-if="service.serviceSteps && service.serviceSteps.length > 0"
                      class="mt-2 flex flex-wrap gap-1"
                    >
                      <span
                        v-for="(stepText, idx) in service.serviceSteps.slice(0, 4)"
                        :key="idx"
                        class="text-[10px] px-1.5 py-0.5 rounded bg-[#FAF9F6] text-[#6B7280] border border-borderWarm/70"
                      >
                        {{ stepText }}
                      </span>
                    </div>
                  </div>

                  <div class="pt-2.5 border-t border-borderWarm/70 flex items-center justify-between gap-2">
                    <span class="inline-flex items-center gap-1 text-xs text-[#6B7280] tabular-nums">
                      <Clock class="w-3.5 h-3.5 text-brand" />
                      约 {{ pricing.durationMinutes }} 分钟
                    </span>
                    <span class="text-base font-bold text-brand tabular-nums">
                      ¥{{ formatPrice(pricing.price) }}
                    </span>
                  </div>
                </button>
              </div>
            </div>

            <!-- Optional Addons (Multi Select) -->
            <div v-if="matchedAddons.length > 0" class="pt-4 border-t border-borderWarm">
              <div class="flex items-center justify-between mb-2.5">
                <span class="text-xs font-semibold text-[#374151]">可选精致加项护理（可多选）</span>
                <span class="text-[11px] text-[#9CA3AF] tabular-nums">
                  已选 {{ selectedAddonIds.length }} 项
                </span>
              </div>

              <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <button
                  v-for="{ service, pricing } in matchedAddons"
                  :key="service.id"
                  type="button"
                  class="text-left rounded-xl border p-3.5 transition-all cursor-pointer flex items-center justify-between gap-3 focus:outline-none"
                  :class="
                    selectedAddonIds.includes(service.id)
                      ? 'border-brand bg-brand-surface/35'
                      : 'border-borderWarm bg-[#FAF9F6]/50 hover:border-brand/40'
                  "
                  @click="toggleAddon(service.id)"
                >
                  <div class="flex items-start gap-2.5 min-w-0">
                    <span
                      class="w-4 h-4 rounded flex items-center justify-center shrink-0 mt-0.5 border transition-colors"
                      :class="
                        selectedAddonIds.includes(service.id)
                          ? 'bg-brand border-brand text-white'
                          : 'bg-white border-[#D1D5DB]'
                      "
                    >
                      <Check v-if="selectedAddonIds.includes(service.id)" class="w-3 h-3" />
                    </span>
                    <div class="min-w-0">
                      <div class="text-sm font-semibold text-[#1F2937] truncate">{{ service.name }}</div>
                      <div class="text-[11px] text-[#6B7280] mt-0.5 tabular-nums">
                        +{{ pricing.durationMinutes }} 分钟
                        <span v-if="service.summary" class="ml-1 text-[#9CA3AF]">· {{ service.summary }}</span>
                      </div>
                    </div>
                  </div>
                  <span class="text-sm font-bold text-[#1F2937] shrink-0 tabular-nums">
                    +¥{{ formatPrice(pricing.price) }}
                  </span>
                </button>
              </div>
            </div>
          </div>
        </section>

        <!-- STEP 3: Select Date, Groomer & 30-Min Time Slot -->
        <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
          <div class="flex flex-wrap items-center justify-between gap-2 mb-4">
            <div class="flex items-center gap-2.5">
              <span
                class="w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center shrink-0"
                :class="quoteData ? 'bg-brand text-white' : 'bg-[#F3F4F6] text-[#9CA3AF]'"
              >
                3
              </span>
              <div>
                <h2 class="text-base font-bold text-[#1F2937] m-0">选择预约日期、洗护师与时段</h2>
                <p class="text-xs text-[#6B7280] m-0 mt-0.5">
                  支持预约今日（提前≥30分钟）至未来 14 天内可排班时段
                </p>
              </div>
            </div>

            <n-button
              v-if="quoteData"
              size="tiny"
              quaternary
              :loading="slotsLoading"
              @click="fetchAvailableSlots"
            >
              <template #icon>
                <RefreshCw class="w-3.5 h-3.5" />
              </template>
              刷新时段
            </n-button>
          </div>

          <div
            v-if="!quoteData"
            class="rounded-2xl bg-[#FAF9F6] border border-dashed border-borderWarm py-8 text-center text-sm text-[#9CA3AF]"
          >
            {{ quoteLoading ? '正在计算总耗时与所需时段数...' : '请先选择主洗护套餐，系统将为您加载实时可用洗护师与时段' }}
          </div>

          <div v-else class="space-y-5">
            <!-- 14-Day Horizontal Scrollable Date Strip -->
            <div>
              <div class="flex items-center gap-1.5 text-xs font-semibold text-[#374151] mb-2">
                <Calendar class="w-3.5 h-3.5 text-brand" />
                <span>选择日期（未来 14 天）</span>
              </div>
              <div class="w-full overflow-x-auto pb-1.5">
                <div class="flex items-center gap-2 w-max">
                  <button
                    v-for="chip in dateChips"
                    :key="chip.date"
                    type="button"
                    class="w-[74px] py-2 px-2 rounded-xl border text-center transition-all cursor-pointer shrink-0 focus:outline-none"
                    :class="
                      selectedDate === chip.date
                        ? 'bg-brand border-brand text-white shadow-sm'
                        : 'bg-[#FAF9F6] border-borderWarm text-[#374151] hover:border-brand/50 hover:bg-white'
                    "
                    @click="selectDateChip(chip.date)"
                  >
                    <div
                      class="text-[11px] font-medium"
                      :class="selectedDate === chip.date ? 'text-white/90' : 'text-[#6B7280]'"
                    >
                      {{ chip.dayLabel }}
                    </div>
                    <div class="text-sm font-bold mt-0.5 tabular-nums">
                      {{ chip.mmdd }}
                    </div>
                  </button>
                </div>
              </div>
            </div>

            <!-- Groomer Selector -->
            <div>
              <div class="flex items-center justify-between mb-2.5">
                <span class="text-xs font-semibold text-[#374151]">选择擅长该物种的当值洗护师</span>
                <span v-if="availableSlotsData" class="text-[11px] text-[#9CA3AF] tabular-nums">
                  当日在岗 {{ availableSlotsData.groomers.length }} 位
                </span>
              </div>

              <div v-if="slotsLoading && !availableSlotsData" class="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <n-skeleton v-for="i in 2" :key="i" height="78px" :sharp="false" class="rounded-xl" />
              </div>

              <n-empty
                v-else-if="!availableSlotsData || availableSlotsData.groomers.length === 0"
                description="当日暂无擅长该物种的在岗洗护师排班，请切换其他日期查看"
                class="py-6"
              />

              <div v-else class="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <button
                  v-for="groomer in availableSlotsData.groomers"
                  :key="groomer.groomerId"
                  type="button"
                  class="text-left rounded-xl border p-3.5 transition-all cursor-pointer flex items-center justify-between gap-3 focus:outline-none"
                  :class="
                    selectedGroomerId === groomer.groomerId
                      ? 'border-brand bg-brand-surface/35 ring-2 ring-brand/20'
                      : 'border-borderWarm bg-white hover:border-brand/50'
                  "
                  @click="selectGroomerCard(groomer.groomerId)"
                >
                  <div class="flex items-center gap-3 min-w-0">
                    <n-avatar
                      round
                      :size="42"
                      :src="groomer.avatarUrl || undefined"
                      class="bg-brand-surface text-brand font-bold shrink-0"
                    >
                      {{ groomer.nickname.slice(0, 1) }}
                    </n-avatar>
                    <div class="min-w-0">
                      <div class="flex items-center gap-1.5">
                        <span class="text-sm font-bold text-[#1F2937] truncate">{{ groomer.nickname }}</span>
                        <span class="text-[11px] px-1.5 py-0.5 rounded-full bg-[#FAF9F6] text-[#6B7280] border border-borderWarm truncate max-w-[90px]">
                          {{ groomer.title }}
                        </span>
                      </div>
                      <div class="flex items-center gap-2.5 mt-1 text-xs text-[#6B7280] tabular-nums">
                        <span class="inline-flex items-center gap-0.5 text-[#D97706] font-semibold">
                          <Star class="w-3 h-3 fill-[#F4A261] text-[#F4A261]" />
                          {{ Number(groomer.avgRating || 5).toFixed(1) }}
                        </span>
                        <span>余 {{ groomer.remainingOrders }} 单</span>
                        <span class="text-brand font-medium">
                          {{ countAvailableSlots(groomer) }} 个可约
                        </span>
                      </div>
                    </div>
                  </div>
                  <span
                    class="w-5 h-5 rounded-full flex items-center justify-center shrink-0"
                    :class="
                      selectedGroomerId === groomer.groomerId
                        ? 'bg-brand text-white'
                        : 'border border-borderWarm bg-white'
                    "
                  >
                    <Check v-if="selectedGroomerId === groomer.groomerId" class="w-3 h-3" />
                  </span>
                </button>
              </div>
            </div>

            <!-- 30-Min Time Slot Grid -->
            <div v-if="selectedGroomer" class="pt-4 border-t border-borderWarm">
              <SlotPickerGrid
                v-model="selectedStartTime"
                :slots="selectedGroomer.slots"
                :required-slots="availableSlotsData?.requiredSlots ?? quoteData.requiredSlots"
                :loading="slotsLoading"
              />
            </div>
          </div>
        </section>

        <!-- STEP 4: Safety Alert Confirmation & Remark -->
        <section class="bg-white rounded-2xl border border-borderWarm shadow-soft p-5 sm:p-6">
          <div class="flex items-center gap-2.5 mb-4">
            <span
              class="w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center shrink-0"
              :class="selectedStartTime ? 'bg-brand text-white' : 'bg-[#F3F4F6] text-[#9CA3AF]'"
            >
              4
            </span>
            <div>
              <h2 class="text-base font-bold text-[#1F2937] m-0">确认健康禁忌与洗护备注</h2>
              <p class="text-xs text-[#6B7280] m-0 mt-0.5">
                提交后将为您锁定时间槽 15 分钟，完成模拟支付即刻签发到店核销码
              </p>
            </div>
          </div>

          <div v-if="selectedPet" class="space-y-4">
            <!-- Alert Tags Snapshot Highlight -->
            <div
              class="rounded-2xl border p-4"
              :class="
                selectedPet.alertTags && selectedPet.alertTags.length > 0
                  ? 'bg-[#FEF1EE]/55 border-[#F8C8BC]'
                  : 'bg-brand-surface/40 border-brand/25'
              "
            >
              <div class="flex flex-wrap items-center justify-between gap-2 mb-2">
                <div class="flex items-center gap-1.5 text-sm font-semibold text-[#1F2937]">
                  <ShieldAlert
                    v-if="selectedPet.alertTags && selectedPet.alertTags.length > 0"
                    class="w-4 h-4 text-[#E76F51]"
                  />
                  <ShieldCheck v-else class="w-4 h-4 text-brand" />
                  <span>「{{ selectedPet.name }}」洗护禁忌标签确认</span>
                </div>
                <button
                  type="button"
                  class="text-xs font-medium text-brand hover:underline bg-transparent border-0 p-0 cursor-pointer"
                  @click="router.push(`/pets/${selectedPet.id}`)"
                >
                  去档案补充/编辑标签
                </button>
              </div>

              <template v-if="selectedPet.alertTags && selectedPet.alertTags.length > 0">
                <PetAlertBadges :tags="selectedPet.alertTags" />
                <p class="text-xs text-[#6B7280] mt-2.5 mb-0">
                  以上禁忌标签将随本预约单生成不可篡改快照，洗护师在健康初检时必须逐项确认后方可开始洗护。
                </p>
              </template>
              <p v-else class="text-xs text-[#4B5563] m-0">
                该爱宠目前无已知洗护禁忌。若近期有皮肤泛红、耳道异味、刚接种疫苗或易应激情况，请务必在下方备注告知洗护师。
              </p>
            </div>

            <!-- Owner Remark -->
            <div>
              <label class="block text-xs font-semibold text-[#374151] mb-1.5">
                给洗护师的特别备注（选填，最多 500 字）
              </label>
              <n-input
                v-model:value="ownerRemark"
                type="textarea"
                :autosize="{ minRows: 2, maxRows: 4 }"
                placeholder="例如：希望保留尾巴毛发长度、怕吹风机请用低档、需要门店提前 15 分钟通知接回等"
                maxlength="500"
                show-count
              />
            </div>
          </div>
          <div v-else class="text-xs text-[#9CA3AF]">请先完成爱宠与服务选择。</div>
        </section>
      </div>

      <!-- Right 4 Columns: Sticky Summary & CTA Card -->
      <aside class="lg:col-span-4 min-w-0 lg:sticky lg:top-20">
        <div class="bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden">
          <div class="px-5 py-4 bg-gradient-to-r from-brand-surface/70 to-white border-b border-borderWarm">
            <h3 class="text-base font-bold text-[#1F2937] m-0 flex items-center gap-2">
              <CheckCircle2 class="w-4 h-4 text-brand" />
              <span>预约费用与禁忌摘要</span>
            </h3>
          </div>

          <div class="p-5 space-y-4">
            <!-- Pet Summary -->
            <div class="flex items-start justify-between gap-2 text-sm">
              <span class="text-[#6B7280] shrink-0">预约爱宠</span>
              <div v-if="selectedPet" class="text-right min-w-0">
                <div class="font-semibold text-[#1F2937] truncate">
                  {{ selectedPet.name }}
                  <span class="text-xs font-normal text-[#6B7280]">({{ selectedPet.breed }})</span>
                </div>
                <div class="text-[11px] text-[#9CA3AF]">
                  {{ getEnumLabel(PET_SIZE_SHORT_LABELS, selectedPet.sizeLevel) }} ·
                  {{ getEnumLabel(COAT_TYPE_LABELS, selectedPet.coatType) }}
                </div>
              </div>
              <span v-else class="text-[#9CA3AF] text-xs">未选择</span>
            </div>

            <!-- Alert Tags Compact Preview -->
            <div
              v-if="selectedPet && selectedPet.alertTags && selectedPet.alertTags.length > 0"
              class="rounded-xl bg-[#FEF1EE]/50 border border-[#F8C8BC]/70 p-2.5 space-y-1.5"
            >
              <div class="text-[11px] font-semibold text-[#C94B2F] flex items-center gap-1">
                <ShieldAlert class="w-3.5 h-3.5" />
                <span>随单快照禁忌（{{ selectedPet.alertTags.length }} 项）</span>
              </div>
              <PetAlertBadges :tags="selectedPet.alertTags" size="small" />
            </div>

            <!-- Schedule & Groomer Summary -->
            <div class="space-y-2 pt-3 border-t border-borderWarm text-sm">
              <div class="flex items-center justify-between gap-2">
                <span class="text-[#6B7280] inline-flex items-center gap-1">
                  <User class="w-3.5 h-3.5" />
                  洗护师
                </span>
                <span class="font-medium text-[#1F2937]">
                  {{ selectedGroomer ? `${selectedGroomer.nickname} · ${selectedGroomer.title}` : '待选择' }}
                </span>
              </div>
              <div class="flex items-center justify-between gap-2">
                <span class="text-[#6B7280] inline-flex items-center gap-1">
                  <Calendar class="w-3.5 h-3.5" />
                  预约时间
                </span>
                <span class="font-semibold text-[#1F2937] tabular-nums">
                  <template v-if="selectedSlot">
                    {{ selectedDate }} {{ selectedSlot.startTime }}–{{ selectedSlot.endTime }}
                  </template>
                  <template v-else>待选择时段</template>
                </span>
              </div>
            </div>

            <!-- Quote Items Breakdown -->
            <div class="pt-3 border-t border-borderWarm">
              <div class="text-xs font-semibold text-[#374151] mb-2">费用明细</div>

              <div v-if="quoteLoading" class="space-y-2">
                <n-skeleton text :repeat="2" />
              </div>

              <div v-else-if="!quoteData" class="text-xs text-[#9CA3AF] py-2">
                选择主洗护套餐后显示实时明细报价
              </div>

              <div v-else class="space-y-2">
                <div
                  v-for="item in quoteData.items"
                  :key="item.serviceId"
                  class="flex items-start justify-between gap-2 text-xs"
                >
                  <div class="min-w-0">
                    <div class="text-[#1F2937] font-medium truncate">{{ item.serviceName }}</div>
                    <div class="text-[11px] text-[#9CA3AF] tabular-nums">
                      {{ item.itemType === 'PACKAGE' ? '主套餐' : '加项' }} · 约 {{ item.durationMinutes }} 分钟
                    </div>
                  </div>
                  <span class="font-semibold text-[#1F2937] shrink-0 tabular-nums">
                    ¥{{ formatPrice(item.unitPrice) }}
                  </span>
                </div>

                <!-- Duration & Slot Summary -->
                <div class="mt-3 rounded-xl bg-[#FAF9F6] border border-borderWarm px-3 py-2 flex items-center justify-between text-xs text-[#4B5563]">
                  <span>预计总耗时 / 占用时段</span>
                  <span class="font-semibold text-[#1F2937] tabular-nums">
                    {{ quoteData.totalDurationMinutes }} 分钟（{{ quoteData.requiredSlots }} 槽 /
                    {{ quoteData.occupiedMinutes }} 分）
                  </span>
                </div>
              </div>
            </div>

            <!-- Total Amount -->
            <div class="pt-3 border-t border-borderWarm flex items-baseline justify-between">
              <span class="text-sm font-semibold text-[#1F2937]">应付总额</span>
              <div class="text-2xl font-bold text-brand tabular-nums">
                <span class="text-sm font-semibold mr-0.5">¥</span>{{ formatPrice(quoteData?.totalAmount) }}
              </div>
            </div>

            <!-- Submit Button -->
            <n-button
              type="primary"
              size="large"
              block
              :disabled="!canSubmit"
              :loading="submitting"
              @click="handleSubmitAppointment"
            >
              提交预约并去支付
            </n-button>

            <p class="text-[11px] text-[#9CA3AF] text-center m-0 leading-relaxed">
              距开场 ≥ 2 小时可自助改期（限 2 次）或取消全额退款
            </p>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>
