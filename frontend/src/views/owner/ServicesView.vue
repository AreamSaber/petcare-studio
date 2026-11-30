<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useMessage } from 'naive-ui'
import {
  ArrowRight,
  Clock,
  ListChecks,
  RotateCcw,
  Scissors,
  Search,
  Sparkles
} from 'lucide-vue-next'
import { listPublicServicesApi } from '@/api/public'
import { useAuthStore } from '@/stores/auth'
import { useBookingStore } from '@/stores/booking'
import {
  APPLICABLE_SPECIES_LABELS,
  SERVICE_ITEM_TYPE_LABELS,
  SERVICE_ITEM_TYPE_TAG_TYPES,
  type ApplicableSpecies,
  type ServiceItemType,
  getEnumLabel,
  getEnumTagType
} from '@/types/enums'
import type { PublicService, ServiceCategory } from '@/types/models'

const router = useRouter()
const message = useMessage()
const authStore = useAuthStore()
const bookingStore = useBookingStore()

const loading = ref(true)
const categories = ref<ServiceCategory[]>([])
const services = ref<PublicService[]>([])
const failedCovers = ref<Record<number, boolean>>({})

const selectedCategoryId = ref<number | null>(null)
const selectedSpecies = ref<ApplicableSpecies>('ALL')
const selectedItemType = ref<'' | ServiceItemType>('')
const keyword = ref('')

let searchTimer: ReturnType<typeof setTimeout> | null = null

const speciesOptions: { label: string; value: ApplicableSpecies }[] = [
  { label: '全部物种', value: 'ALL' },
  { label: '狗狗专享 / 通用', value: 'DOG' },
  { label: '猫咪专享 / 通用', value: 'CAT' }
]

const itemTypeOptions: { label: string; value: '' | ServiceItemType }[] = [
  { label: '全部类型', value: '' },
  { label: '主套餐', value: 'PACKAGE' },
  { label: '加项护理', value: 'ADDON' }
]

const cardGradients = [
  'from-[#EBF7F5] via-[#DCF2EE] to-[#F5FCFA]',
  'from-[#FEF4EC] via-[#FDE6D4] to-[#FFFBF7]',
  'from-[#EEF6FB] via-[#DFEFFA] to-[#F7FBFE]'
]

const hasActiveFilters = computed<boolean>(
  () =>
    selectedCategoryId.value !== null ||
    selectedSpecies.value !== 'ALL' ||
    selectedItemType.value !== '' ||
    keyword.value.trim().length > 0
)

function formatPrice(val: number | null | undefined): string {
  if (val === null || val === undefined) return '-'
  const num = Number(val)
  if (Number.isNaN(num)) return '-'
  return Number.isInteger(num) ? String(num) : num.toFixed(2)
}

function formatDurationRange(minDur: number | null, maxDur: number | null): string {
  if (minDur === null && maxDur === null) return '视规格定'
  if (minDur !== null && maxDur !== null && minDur !== maxDur) {
    return `${minDur}–${maxDur} 分钟`
  }
  return `${minDur ?? maxDur} 分钟`
}

async function fetchServices(): Promise<void> {
  loading.value = true
  try {
    const res = await listPublicServicesApi({
      categoryId: selectedCategoryId.value ?? undefined,
      species: selectedSpecies.value !== 'ALL' ? selectedSpecies.value : undefined,
      itemType: selectedItemType.value || undefined,
      keyword: keyword.value.trim() || undefined
    })
    categories.value = res.categories || []
    services.value = res.services || []
  } catch {
    services.value = []
  } finally {
    loading.value = false
  }
}

function selectCategory(catId: number | null): void {
  if (selectedCategoryId.value === catId) return
  selectedCategoryId.value = catId
  fetchServices()
}

function selectSpecies(sp: ApplicableSpecies): void {
  if (selectedSpecies.value === sp) return
  selectedSpecies.value = sp
  fetchServices()
}

function selectItemType(itemType: '' | ServiceItemType): void {
  if (selectedItemType.value === itemType) return
  selectedItemType.value = itemType
  fetchServices()
}

function handleKeywordInput(): void {
  if (searchTimer) {
    clearTimeout(searchTimer)
  }
  searchTimer = setTimeout(() => {
    fetchServices()
  }, 320)
}

function handleSearchNow(): void {
  if (searchTimer) {
    clearTimeout(searchTimer)
    searchTimer = null
  }
  fetchServices()
}

function resetFilters(): void {
  selectedCategoryId.value = null
  selectedSpecies.value = 'ALL'
  selectedItemType.value = ''
  keyword.value = ''
  fetchServices()
}

function guardOwnerBookingEntry(): boolean {
  if (authStore.isLoggedIn && !authStore.isOwner) {
    message.info('当前为洗护师/管理员账号，如需体验预约请切换宠物主账号')
    return false
  }
  return true
}

function handleGoBooking(): void {
  if (!guardOwnerBookingEntry()) return
  router.push('/booking')
}

function handleQuickBook(service: PublicService): void {
  if (service.itemType === 'PACKAGE') {
    if (!guardOwnerBookingEntry()) return
    bookingStore.setInitialSelection({ packageServiceId: service.id })
    router.push('/booking')
  } else {
    router.push(`/services/${service.id}`)
  }
}

onMounted(() => {
  fetchServices()
})

onBeforeUnmount(() => {
  if (searchTimer) {
    clearTimeout(searchTimer)
  }
})
</script>

<template>
  <div class="space-y-6">
    <!-- Page Header -->
    <div class="flex flex-col sm:flex-row sm:items-end justify-between gap-3">
      <div>
        <h1 class="text-2xl font-bold text-[#1F2937] m-0">洗护服务目录</h1>
        <p class="text-sm text-[#6B7280] m-0 mt-1">
          支持基础主套餐与单项加购组合下单，点击服务可查看完整步骤与三维阶梯价
        </p>
      </div>
      <div class="shrink-0">
        <n-button type="primary" icon-placement="right" @click="handleGoBooking">
          <span>直接前往预约</span>
          <template #icon>
            <ArrowRight class="w-4 h-4" />
          </template>
        </n-button>
      </div>
    </div>

    <!-- Filters Card -->
    <div class="bg-white rounded-2xl border border-borderWarm shadow-soft p-4 sm:p-5 space-y-4">
      <!-- Category Pill Tabs -->
      <div class="flex flex-wrap items-center gap-2">
        <span class="text-xs font-semibold text-[#6B7280] mr-1">服务分类</span>
        <button
          type="button"
          class="px-3.5 py-1.5 rounded-full text-xs sm:text-[13px] font-medium border transition-all cursor-pointer"
          :class="
            selectedCategoryId === null
              ? 'bg-brand text-white border-brand shadow-sm'
              : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/40 hover:text-brand'
          "
          @click="selectCategory(null)"
        >
          全部
        </button>
        <button
          v-for="cat in categories"
          :key="cat.id"
          type="button"
          class="px-3.5 py-1.5 rounded-full text-xs sm:text-[13px] font-medium border transition-all cursor-pointer"
          :class="
            selectedCategoryId === cat.id
              ? 'bg-brand text-white border-brand shadow-sm'
              : 'bg-[#FAF9F6] text-[#4B5563] border-borderWarm hover:border-brand/40 hover:text-brand'
          "
          @click="selectCategory(cat.id)"
        >
          {{ cat.name }}
        </button>
      </div>

      <!-- Species + ItemType + Keyword Search Row -->
      <div class="pt-3 border-t border-borderWarm flex flex-col lg:flex-row lg:items-center justify-between gap-3.5">
        <div class="flex flex-wrap items-center gap-3">
          <!-- Species Filter -->
          <div class="flex flex-wrap items-center gap-1.5">
            <span class="text-xs font-semibold text-[#6B7280] mr-0.5">适用物种</span>
            <button
              v-for="opt in speciesOptions"
              :key="opt.value"
              type="button"
              class="px-3 py-1 rounded-lg text-xs font-medium border transition-all cursor-pointer"
              :class="
                selectedSpecies === opt.value
                  ? 'bg-brand-surface text-brand border-brand/40 font-semibold'
                  : 'bg-white text-[#4B5563] border-borderWarm hover:border-brand/30'
              "
              @click="selectSpecies(opt.value)"
            >
              {{ opt.label }}
            </button>
          </div>

          <span class="hidden sm:inline text-[#E5E0D8]">|</span>

          <!-- Item Type Toggle -->
          <div class="flex flex-wrap items-center gap-1.5">
            <span class="text-xs font-semibold text-[#6B7280] mr-0.5">服务类型</span>
            <button
              v-for="opt in itemTypeOptions"
              :key="opt.value || 'ALL_TYPE'"
              type="button"
              class="px-3 py-1 rounded-lg text-xs font-medium border transition-all cursor-pointer"
              :class="
                selectedItemType === opt.value
                  ? 'bg-apricot-surface text-[#C26525] border-[#F6D3B3] font-semibold'
                  : 'bg-white text-[#4B5563] border-borderWarm hover:border-apricot/50'
              "
              @click="selectItemType(opt.value)"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>

        <!-- Keyword Search -->
        <div class="flex items-center gap-2 w-full lg:w-72">
          <n-input
            v-model:value="keyword"
            placeholder="搜索套餐名称或关键词..."
            clearable
            size="small"
            @input="handleKeywordInput"
            @clear="handleSearchNow"
            @keyup.enter="handleSearchNow"
          >
            <template #prefix>
              <Search class="w-3.5 h-3.5 text-[#9CA3AF]" />
            </template>
          </n-input>
          <n-button
            v-if="hasActiveFilters"
            quaternary
            size="small"
            @click="resetFilters"
          >
            <template #icon>
              <RotateCcw class="w-3.5 h-3.5" />
            </template>
            重置
          </n-button>
        </div>
      </div>
    </div>

    <!-- Results Count Strip -->
    <div class="flex items-center justify-between text-xs text-[#6B7280]">
      <span class="tabular-nums">
        共找到 <strong class="text-[#1F2937] font-semibold">{{ services.length }}</strong> 项上架洗护服务
      </span>
      <span class="hidden sm:inline text-[#9CA3AF]">价格与时长随宠物体型与毛长阶梯匹配</span>
    </div>

    <!-- Loading Grid -->
    <div v-if="loading" class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
      <n-skeleton
        v-for="i in 6"
        :key="`svc-load-${i}`"
        height="340px"
        :sharp="false"
        class="rounded-2xl"
      />
    </div>

    <!-- Empty State -->
    <div
      v-else-if="services.length === 0"
      class="bg-white rounded-2xl border border-borderWarm shadow-soft py-14 px-4 text-center"
    >
      <n-empty description="没有找到符合当前筛选条件的洗护服务">
        <template #extra>
          <n-button v-if="hasActiveFilters" type="primary" secondary @click="resetFilters">
            清除筛选查看全部服务
          </n-button>
        </template>
      </n-empty>
    </div>

    <!-- Service Cards Grid -->
    <div v-else class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
      <article
        v-for="(service, idx) in services"
        :key="service.id"
        class="group bg-white rounded-2xl border border-borderWarm shadow-soft overflow-hidden flex flex-col hover:border-brand/45 transition-all"
      >
        <!-- Cover Visual -->
        <div
          class="relative aspect-[16/10] w-full overflow-hidden cursor-pointer bg-gradient-to-br"
          :class="cardGradients[idx % cardGradients.length]"
          @click="router.push(`/services/${service.id}`)"
        >
          <img
            v-if="service.coverUrl && !failedCovers[service.id]"
            :src="service.coverUrl"
            :alt="service.name"
            class="w-full h-full object-cover group-hover:scale-[1.03] transition-transform duration-300"
            @error="failedCovers = { ...failedCovers, [service.id]: true }"
          />
          <div
            v-else
            class="w-full h-full flex flex-col items-center justify-center gap-2 px-4"
          >
            <div class="w-14 h-14 rounded-2xl bg-white/85 shadow-sm flex items-center justify-center">
              <Sparkles v-if="service.itemType === 'PACKAGE'" class="w-7 h-7 text-brand" />
              <Scissors v-else class="w-7 h-7 text-[#E08543]" />
            </div>
            <span class="text-xs font-medium text-[#4B5563]">{{ service.categoryName }}</span>
          </div>

          <!-- Top-left tags -->
          <div class="absolute top-3 left-3 flex flex-wrap items-center gap-1.5">
            <n-tag
              :type="getEnumTagType(SERVICE_ITEM_TYPE_TAG_TYPES, service.itemType)"
              size="small"
              round
              :bordered="false"
            >
              {{ getEnumLabel(SERVICE_ITEM_TYPE_LABELS, service.itemType) }}
            </n-tag>
            <span class="px-2.5 py-0.5 rounded-full text-[11px] font-medium bg-white/90 text-[#374151] shadow-sm">
              {{ getEnumLabel(APPLICABLE_SPECIES_LABELS, service.applicableSpecies) }}
            </span>
          </div>

          <!-- Top-right featured tag -->
          <div v-if="service.isFeatured === 1" class="absolute top-3 right-3">
            <span
              class="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-[#F4A261] text-white shadow-sm"
            >
              人气精选
            </span>
          </div>
        </div>

        <!-- Body -->
        <div class="p-5 flex-1 flex flex-col justify-between gap-4">
          <div class="space-y-2.5">
            <div class="text-xs font-medium text-brand">
              {{ service.categoryName }}
            </div>
            <h2
              class="text-base font-bold text-[#1F2937] m-0 cursor-pointer group-hover:text-brand transition-colors line-clamp-1"
              @click="router.push(`/services/${service.id}`)"
            >
              {{ service.name }}
            </h2>
            <p class="text-xs sm:text-sm text-[#6B7280] leading-relaxed m-0 line-clamp-2 min-h-[42px]">
              {{ service.summary || '温和低敏洗护配方，专业洗护师全程细致照料。' }}
            </p>

            <!-- Steps Preview -->
            <div
              v-if="service.serviceSteps && service.serviceSteps.length > 0"
              class="pt-1 flex flex-wrap items-start content-start gap-1.5 min-h-[54px]"
            >
              <ListChecks class="w-3.5 h-3.5 text-brand shrink-0" />
              <span
                v-for="(step, sIdx) in service.serviceSteps.slice(0, 3)"
                :key="`${service.id}-step-${sIdx}`"
                class="px-2 py-0.5 rounded-md bg-[#FAF9F6] border border-borderWarm text-[11px] text-[#4B5563]"
              >
                {{ step }}
              </span>
              <span
                v-if="service.serviceSteps.length > 3"
                class="text-[11px] text-[#9CA3AF] tabular-nums"
              >
                +{{ service.serviceSteps.length - 3 }} 步
              </span>
            </div>
          </div>

          <!-- Footer Price + Actions -->
          <div class="pt-3.5 border-t border-borderWarm">
            <div class="flex items-baseline justify-between gap-2 mb-3.5">
              <div class="flex items-baseline gap-1 text-[#E76F51] tabular-nums">
                <span class="text-xs font-semibold">¥</span>
                <span class="text-xl font-extrabold">{{ formatPrice(service.minPrice) }}</span>
                <span
                  v-if="service.maxPrice !== null && service.minPrice !== service.maxPrice"
                  class="text-xs text-[#9CA3AF] font-normal"
                >
                  – ¥{{ formatPrice(service.maxPrice) }}
                </span>
                <span v-else class="text-xs text-[#9CA3AF] font-normal">起</span>
              </div>
              <div class="inline-flex items-center gap-1 text-xs text-[#6B7280] tabular-nums">
                <Clock class="w-3.5 h-3.5 text-[#9CA3AF]" />
                <span>{{ formatDurationRange(service.minDuration, service.maxDuration) }}</span>
              </div>
            </div>

            <div
              class="grid gap-2.5"
              :class="service.itemType === 'PACKAGE' ? 'grid-cols-2' : 'grid-cols-1'"
            >
              <n-button
                secondary
                size="small"
                block
                @click="router.push(`/services/${service.id}`)"
              >
                查看阶梯价与详情
              </n-button>
              <n-button
                v-if="service.itemType === 'PACKAGE'"
                type="primary"
                size="small"
                block
                @click="handleQuickBook(service)"
              >
                快速预约
              </n-button>
            </div>
          </div>
        </div>
      </article>
    </div>
  </div>
</template>
